package dev.velo.downloader

import android.app.Application
import dev.velo.downloader.data.db.BrowserDao
import dev.velo.downloader.data.db.VeloDatabase
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.VeloPreferences
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.data.repo.DownloadRepository
import dev.velo.downloader.engine.DohDnsResolver
import dev.velo.downloader.engine.DownloadEngineCoordinator
import dev.velo.downloader.engine.OriginHostTag
import dev.velo.downloader.extensions.ExtensionRegistry
import dev.velo.downloader.service.ScheduledDownloadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.util.concurrent.TimeUnit

class VeloApp : Application() {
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
            .addNetworkInterceptor { chain ->
                val req = chain.request()
                val originHost = req.tag(OriginHostTag::class.java)?.originHost
                val sanitized = if (
                    originHost != null &&
                    !originHost.equals(req.url.host, ignoreCase = true) &&
                    req.header("Cookie") != null
                ) {
                    req.newBuilder().removeHeader("Cookie").build()
                } else {
                    req
                }
                chain.proceed(sanitized)
            }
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

        val db = VeloDatabase.getInstance(this)
        val prefs = VeloPreferences(this)
        browserDao = db.browserDao()
        repository = DownloadRepository(db.downloadDao(), prefs)
        appScope.launch {
            repository.settingsFlow.collect { latest ->
                activeProxySettings = latest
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
}
