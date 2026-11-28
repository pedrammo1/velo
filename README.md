<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Modern Material 3 (Material You) Android Download Manager with Multi-Segment Acceleration, FOSS-Grade AdGuard Browser, and Modular yt-dlp Extensions.
</p>

## Highlights (v2.0.0)
- **Material 3 Expressive UI**: Dynamic Color (Material You on Android 12+), AMOLED Pure Black option, `LargeTopAppBar`, collapsing FABs, tactile spring press animations, and smooth transitions across Queue, Files, Browser, Modules, and Settings.
- **IDM-Grade Kotlin Download Engine**:
  - Up to **16 parallel HTTP Range segments** per download with thread-safe positional `FileChannel` writes.
  - **Batch Multi-URL Downloader** to paste & queue dozens of links at once.
  - Persistent **Pause / Resume** across restarts, **Refresh Expired Link**, completion notifications, concurrency limits, Wi-Fi Only mode, token-bucket speed limiter, and WorkManager scheduling.
  - **HTTP & SOCKS5 Proxy** support applied live to OkHttp multi-segment downloads, probes, and `yt-dlp`.
- **Storage, File Manager & Integrity Verification**:
  - **Internal Storage vs. SD Card** volume selector plus custom folder picking via SAF (`OpenDocumentTree`).
  - Dedicated **Files** tab with Search, Sort, List/Grid toggle, multi-select Share & Delete, Rename, reliable `FileProvider` Open / Open With (including APK installs), and **SHA-256 / MD5 Checksum Verifier**.
- **FOSS-Grade Browser + AdGuard Multi-Filter Shield + Media Sniffer**:
  - Clean, zero-overlap Chrome/FOSS Browser layout with animated Tab Grid, Private Tabs (isolated cookies/cache), Fullscreen HTML5 Video player, Fullscreen Reading Mode, Desktop Site toggle, algorithmic Dark Web Pages, selectable Search Engines (Google, DuckDuckGo, Brave, Startpage, Bing), and long-press Link/Image download menu.
  - **AdGuard Shield** with auto-updating filter subscriptions (**AdGuard DNS**, **AdGuard Mobile**, **AdGuard Privacy**, **AdGuard Annoyances**, **Peter Lowe's List**), per-site whitelist, exception rules (`@@||`), and **CSS cosmetic ad-hiding**.
- **Modular Extensions**:
  - **yt-dlp + FFmpeg** optional module with in-app one-tap **Stable / Nightly** auto-update and live size/speed/ETA progress parsing.

## Cloud Build
Every push and release tag automatically runs unit tests and builds signed `arm64-v8a`, `armeabi-v7a`, and `universal` release APKs via GitHub Actions.
