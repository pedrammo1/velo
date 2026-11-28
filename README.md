<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Modern Apple Liquid Glass Android Download Manager with Multi-Segment Acceleration, Built-in AdBlock Browser, and Modular yt-dlp Extensions.
</p>

## Highlights
- **Liquid Glass UI**: Built in Jetpack Compose with real-time frosted glass blur (`Haze`), floating capsule tab bar, specular borders, OLED Dark & Light themes, and live throughput sparklines.
- **IDM-Grade Kotlin Download Engine**:
  - Up to **16 parallel HTTP Range segments** per download with thread-safe positional `FileChannel` writes.
  - Persistent **Pause / Resume** across app restarts via Room.
  - **Refresh Expired Link** to resume interrupted downloads with a new URL/cookie/referer.
  - Queue concurrency control, Wi-Fi Only mode, global token-bucket speed limiter, and WorkManager scheduling.
- **Velo Browser + AdBlock Shield + Media Sniffer**:
  - Built-in WebView browser with real-time ad & tracker blocking (with updatable AdGuard/Peter Lowe filter lists) and automatic media/archive link detection.
- **Modular Extensions**:
  - **yt-dlp + FFmpeg** optional module with in-app one-tap **Stable / Nightly** auto-update.

## Cloud Build
Every push and release tag automatically compiles unit tests and produces signed `arm64-v8a`, `armeabi-v7a`, and `universal` release APKs via GitHub Actions.
