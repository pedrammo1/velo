<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Modern Apple Liquid Glass Android Download Manager with Multi-Segment Acceleration, Safari-inspired AdBlock Browser, and Modular yt-dlp Extensions.
</p>

## Highlights (v1.1.0)
- **Liquid Glass UI**: Built in Jetpack Compose with real-time frosted glass blur (`Haze`), floating capsule tab bar, specular borders, tactile spring press animations, OLED Dark & Light themes, and live throughput sparklines.
- **IDM-Grade Kotlin Download Engine**:
  - Up to **16 parallel HTTP Range segments** per download with thread-safe positional `FileChannel` writes.
  - Persistent **Pause / Resume** across app restarts via Room.
  - **Refresh Expired Link** to resume interrupted downloads with a new URL/cookie/referer.
  - Queue concurrency control, Wi-Fi Only mode, global token-bucket speed limiter, and WorkManager scheduling.
- **Safari-Style Liquid Glass Browser + AdBlock Shield + Media Sniffer**:
  - Multi-tab browsing with animated **Safari Tab Grid**, Private Tabs, Desktop Mode, Find on Page, persistent Favorites & History, and scroll-collapsing Liquid Glass bars.
  - Real-time ad & tracker blocking with an interactive **Privacy Report**, plus pulsing **Media Sniffer / yt-dlp** quick-download pill.
- **Modular Extensions**:
  - **yt-dlp + FFmpeg** optional module with in-app one-tap **Stable / Nightly** auto-update and live size/speed/ETA progress parsing.

## Cloud Build
Every push and release tag automatically compiles unit tests and produces signed `arm64-v8a`, `armeabi-v7a`, and `universal` release APKs via GitHub Actions.
