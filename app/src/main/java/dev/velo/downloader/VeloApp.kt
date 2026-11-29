package dev.velo.downloader

import android.app.Application
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import androidx.webkit.ProfileStore
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import dev.velo.downloader.data.db.BrowserDao
import dev.velo.downloader.data.db.VeloDatabase
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.VeloPreferences
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.data.repo.DownloadRepository
import dev.velo.downloader.engine.DohDnsResolver
import dev.velo.downloader.engine.DownloadEngineCoordinator
import dev.velo.downloader.engine.OriginSecurityTag
import dev.velo.downloader.extensions.ExtensionRegistry
import dev.velo.downloader.service.ScheduledDownloadWorker
import dev.velo.downloader.ui.browser.PRIVATE_WEBVIEW_PROFILE
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

class VeloApp : Application(), SingletonImageLoader.Factory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var activeProxySettings = VeloSettings()

    lateinit var okHttpClient: OkHttpClient
        private set
    lateinit var repository: DownloadRepository
        private set
    lateinit var extensions: ExtensionRegistry
        private set
    lateinit var coordinator: DownloadEngineCoordinator
        private set
    lateinit var browserDao: BrowserDao
        private set

    override fun onCreate() {
        super.onCreate()

        val db = VeloDatabase.getInstance(this)
        val prefs = VeloPreferences(this)
        browserDao = db.browserDao()
        repository = DownloadRepository(db.downloadDao(), prefs)

        // Hydrate proxy & DoH preferences synchronously before any background network activity starts
        activeProxySettings = runCatching {
            runBlocking(Dispatchers.IO) { prefs.settingsFlow.first() }
        }.getOrDefault(VeloSettings())

        // Clean up any leftover private WebView profile if the previous process was killed
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)) {
                val store = ProfileStore.getInstance()
                store.getProfile(PRIVATE_WEBVIEW_PROFILE)?.cookieManager?.removeAllCookies(null)
                store.deleteProfile(PRIVATE_WEBVIEW_PROFILE)
            }
        }

        val dynamicProxySelector = object : ProxySelector() {
            override fun select(uri: URI?): List<Proxy> {
                val settings = activeProxySettings
                val host = settings.proxyHost.trim()
                if (!settings.proxyEnabled || host.isEmpty() || settings.proxyPort !in 1..65535) {
                    return listOf(Proxy.NO_PROXY)
                }
                val type = if (settings.proxyType == ProxyType.SOCKS) {
                    Proxy.Type.SOCKS
                } else {
                    Proxy.Type.HTTP
                }
                return listOf(Proxy(type, InetSocketAddress.createUnresolved(host, settings.proxyPort)))
            }

            override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
                // Intentionally no-op: failure propagates cleanly to caller
            }
        }

        okHttpClient = OkHttpClient.Builder()
            .dns(
                DohDnsResolver(
                    providerSelector = { activeProxySettings.dnsProvider },
                    strictDohSelector = { activeProxySettings.strictDoh },
                    proxySelector = dynamicProxySelector
                )
            )
            .proxySelector(dynamicProxySelector)
            .addNetworkInterceptor(createRedirectSecurityInterceptor())
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()

        // Force HTTP/1.1 on multi-segment transfers so segments use genuinely independent TCP sockets
        val downloadOkHttpClient = okHttpClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .build()

        applyWebViewProxy(activeProxySettings)
        appScope.launch {
            repository.settingsFlow.collect { latest ->
                val proxyChanged = latest.proxyEnabled != activeProxySettings.proxyEnabled ||
                    latest.proxyType != activeProxySettings.proxyType ||
                    latest.proxyHost != activeProxySettings.proxyHost ||
                    latest.proxyPort != activeProxySettings.proxyPort
                activeProxySettings = latest
                if (proxyChanged) {
                    applyWebViewProxy(latest)
                }
            }
        }

        extensions = ExtensionRegistry(this, repository, okHttpClient)
        coordinator = DownloadEngineCoordinator(
            context = this,
            repository = repository,
            extensions = extensions,
            okHttpClient = okHttpClient,
            downloadOkHttpClient = downloadOkHttpClient
        )

        ScheduledDownloadWorker.schedulePeriodicExtensionUpdates(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { okHttpClient }))
            }
            .build()
    }

    private fun applyWebViewProxy(settings: VeloSettings) {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE)) return
        Handler(Looper.getMainLooper()).post {
            runCatching {
                val executor = ContextCompat.getMainExecutor(this)
                val controller = ProxyController.getInstance()
                val host = settings.proxyHost.trim()
                if (settings.proxyEnabled && host.isNotEmpty() && settings.proxyPort in 1..65535) {
                    val scheme = if (settings.proxyType == ProxyType.SOCKS) "socks5" else "http"
                    val config = ProxyConfig.Builder()
                        .addProxyRule("$scheme://$host:${settings.proxyPort}")
                        .build()
                    controller.setProxyOverride(config, executor) {}
                } else {
                    controller.clearProxyOverride(executor) {}
                }
            }
        }
    }

    companion object {
        fun createRedirectSecurityInterceptor(): Interceptor = Interceptor { chain ->
            val req = chain.request()
            val tag = req.tag(OriginSecurityTag::class.java)
            val sanitized = if (tag != null && shouldStripSensitiveHeaders(tag, req.url)) {
                req.newBuilder()
                    .removeHeader("Cookie")
                    .removeHeader("Authorization")
                    .build()
            } else {
                req
            }
            chain.proceed(sanitized)
        }

        fun shouldStripSensitiveHeaders(tag: OriginSecurityTag, targetUrl: okhttp3.HttpUrl): Boolean {
            val hostChanged = !tag.originHost.equals(targetUrl.host, ignoreCase = true)
            val portChanged = tag.originPort != targetUrl.port
            val protocolDowngrade = tag.originScheme.equals("https", ignoreCase = true) && !targetUrl.isHttps
            return hostChanged || portChanged || protocolDowngrade
        }
    }
}
