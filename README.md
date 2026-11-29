<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Modern Material 3 (Material You) Android Download Manager with Multi-Segment Acceleration, FOSS-Grade AdGuard Browser, and Modular yt-dlp Extensions.
</p>

## Highlights (v3.0.0)
- **Authentic Material 3 Expressive UI + 7 Curated Color Palettes**: Choose from 7 crafted Accent Color Palettes (Cobalt, Forest, Crimson, Sunset, Amethyst, Teal, Gold), Dynamic Color (Material You on Android 12+), AMOLED Pure Black mode, Hero Circular Progress ring with 1-tap Slow Lane speed toggle, and swipeable main tabs.
- **Dynamic Work-Stealing Kotlin Engine (Ketch + MDM Architecture)**:
  - Up to **16 parallel HTTP Range segments** with **dynamic tail work-stealing** (fast threads automatically split and take over trailing chunks from slower threads) + **live per-connection lanes** visualization inside each download card.
  - **Server RTT Latency Badge**, **429/503 `Retry-After` backoff**, and **ETag / Last-Modified resume validation** so changed remote files restart safely instead of corrupting resumes.
  - **Priority Queue (`Urgent` Boost)**, **Slow Lane** 1-tap bandwidth throttle, optional **Expected SHA-256 / MD5 Checksum** auto-verification on completion, **CPU Partial WakeLock**, and direct **tap-to-open** completion notifications.
  - **Encrypted DNS-over-HTTPS (DoH)** (Cloudflare, AdGuard, Google, Quad9) plus **HTTP & SOCKS5 Proxy** support applied live to OkHttp and probes.
- **Storage, File Manager & Integrity Verification**:
  - **Internal Storage vs. SD Card** volume selector plus custom folder picking via SAF (`OpenDocumentTree`).
  - Dedicated **Files** tab with Search, Sort, List/Grid toggle, multi-select Share & Delete, Rename, reliable `FileProvider` Open / Open With (including APK installs), and **SHA-256 / MD5 Checksum Verifier**.
- **FOSS-Grade Browser + AdGuard Multi-Filter Shield + Media Sniffer**:
  - Clean, zero-overlap Chrome/FOSS Browser layout with animated Tab Grid, Private Tabs (isolated cookies/cache), Fullscreen HTML5 Video player, Fullscreen Reading Mode, Desktop Site toggle, algorithmic Dark Web Pages, DuckDuckGo default Search Engine, and long-press Link/Image download menu.
  - **AdGuard Shield** with auto-updating filter subscriptions (**AdGuard DNS**, **AdGuard Mobile**, **AdGuard Privacy**, **AdGuard Annoyances**, **Peter Lowe's List**), per-site whitelist, exception rules (`@@||`), and **CSS cosmetic ad-hiding**.
- **Modular Extensions & In-App Updater**:
  - **yt-dlp + FFmpeg** bundled runtime with in-app one-tap **Stable / Nightly** auto-update and live size/speed/ETA progress parsing.
  - **In-App Update Checker** against GitHub Releases with APK download and direct Android installer launch.

## Cloud Build
Every push and release tag automatically runs unit tests and builds signed `arm64-v8a`, `armeabi-v7a`, and `universal` release APKs via GitHub Actions.
