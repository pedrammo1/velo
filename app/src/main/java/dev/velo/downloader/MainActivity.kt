package dev.velo.downloader

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.service.DownloadForegroundService
import dev.velo.downloader.ui.common.Formatters
import dev.velo.downloader.ui.downloads.DownloadsViewModel
import dev.velo.downloader.ui.navigation.VeloRootScreen
import dev.velo.downloader.ui.theme.VeloTheme

class MainActivity : ComponentActivity() {
    private var incomingUrlState by mutableStateOf<String?>(null)
    private var incomingUrlFromShare by mutableStateOf(false)
    private var openCompletedDownloadId by mutableStateOf<Long?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        val app = application as VeloApp
        setContent {
            val settings by app.repository.settingsFlow.collectAsStateWithLifecycle(
                initialValue = VeloSettings()
            )
            val downloadsViewModel: DownloadsViewModel = viewModel()

            val notifLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(Unit) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val granted = ContextCompat.checkSelfPermission(
                        this@MainActivity,
                        Manifest.permission.POST_NOTIFICATIONS
                    ) == PackageManager.PERMISSION_GRANTED
                    if (!granted) {
                        notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
            }

            val clipboardEnabled by rememberUpdatedState(settings.clipboardMonitorEnabled)
            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME && clipboardEnabled) {
                        checkClipboardForUrl(downloadsViewModel)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            VeloTheme(
                themeMode = settings.themeMode,
                dynamicColor = settings.dynamicColor,
                amoledBlack = settings.amoledBlack,
                accentPalette = settings.accentPalette
            ) {
                VeloRootScreen(
                    sharedIncomingUrl = incomingUrlState,
                    sharedIncomingFromShare = incomingUrlFromShare,
                    onConsumedIncomingUrl = {
                        incomingUrlState = null
                        incomingUrlFromShare = false
                    },
                    pendingOpenDownloadId = openCompletedDownloadId,
                    onConsumedOpenDownloadId = { openCompletedDownloadId = null },
                    downloadsViewModel = downloadsViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val openId = intent.getLongExtra(DownloadForegroundService.EXTRA_OPEN_DOWNLOAD_ID, -1L)
        if (openId > 0L) {
            openCompletedDownloadId = openId
        }
        val extracted = when (intent.action) {
            Intent.ACTION_SEND -> Formatters.extractFirstHttpUrl(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_VIEW -> Formatters.extractFirstHttpUrl(intent.dataString)
            else -> null
        }
        if (!extracted.isNullOrBlank()) {
            incomingUrlFromShare = intent.action == Intent.ACTION_SEND
            incomingUrlState = extracted
        }
    }

    private fun checkClipboardForUrl(viewModel: DownloadsViewModel) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val clip = cm.primaryClip ?: return
        if (clip.itemCount <= 0) return
        val text = clip.getItemAt(0).coerceToText(this)?.toString()
        val url = Formatters.extractFirstHttpUrl(text)
        if (!url.isNullOrBlank()) {
            viewModel.onClipboardUrlDetected(url)
        }
    }
}
