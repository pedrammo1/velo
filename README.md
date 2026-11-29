<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Material 3 Android Download Manager with Multi-Segment Range Acceleration, Built-in Ad-Filtering Browser, and yt-dlp Support.
</p>

## Highlights (v3.1.0)
- **Material 3 Expressive UI**: 7 accent color palettes, Material You dynamic color (Android 12+), AMOLED black theme, hero circular progress indicator with 1-tap Slow Lane bandwidth toggle, and live per-connection lane telemetry.
- **Hardened Multi-Segment HTTP Engine**:
  - Up to **16 parallel HTTP/1.1 Range segments** with dynamic tail work-stealing, strict HTTP `206` & `Content-Range` validation, automatic single-stream fallback when servers return `200`, `If-Range` / `ETag` / `Last-Modified` resume checks, `429`/`503` `Retry-After` (seconds & HTTP-date) backoff, and write-before-count safety with `StatFs` storage pre-checks.
  - Priority queue (`Urgent` boost), optional SHA-256 / MD5 checksum auto-verification, automatic `ConnectivityManager` network/Wi-Fi resume, Android 14/15 `dataSync` timeout handling, and WorkManager foreground scheduling.
- **Networking & Privacy**:
  - Configurable **DNS-over-HTTPS (DoH)** (`A` + `AAAA` records, TTL caching, proxy-aware bootstrap, optional Strict no-fallback mode) plus HTTP & SOCKS5 proxy support.
  - **Storage & Files**: Internal storage vs. SD Card selector, strict SAF/MediaStore export (no silent fallback on folder write errors), and FileProvider open/share/checksum tools.
- **Built-in Browser & Media Tools**:
  - Multi-tab WebView browser with `androidx.webkit` `ProfileStore` private tabs (isolated cookies & profile deletion on close on supported WebView versions), gesture-required sanitized `intent://` handling, algorithmic dark pages, and DuckDuckGo default search.
  - Ad-filtering engine supporting hosts syntax, exception rules (`@@||`), `$third-party` / `$domain=` scoping, and per-selector CSS element hiding.
- **yt-dlp + FFmpeg & Signed Self-Updater**:
  - Integrated `youtubedl-android` (`library` + `ffmpeg`) with live progress parsing and SHA-256 digest-verified GitHub Release APK updates.

## Build Requirements
- Android Studio / AGP `8.9.2`, JDK `17`, Android SDK Platform `35`, Gradle `8.11.1` (note: Gradle wrapper JAR is omitted from git; CI installs Gradle via `gradle/actions/setup-gradle`).
- Run `gradle testDebugUnitTest` for JVM unit tests and `gradle assembleRelease` for release APKs.

## Known Limitations
- **DoH Scope**: OkHttp DoH applies to Velo's download engine, probes, and API calls; Android WebView uses the system DNS / OS Private DNS resolver.
- **Private Tab Profile Support**: Isolated WebView cookie stores require Android WebView with `MULTI_PROFILE` support (`androidx.webkit`); on unsupported WebViews, third-party cookies and HTTP cache are still disabled.

## License & Third-Party Notices
- Velo is licensed under **GNU GPL-3.0** (see [LICENSE](LICENSE)).
- Bundled third-party components include `youtubedl-android` (GPL-3.0), `yt-dlp`, `FFmpeg`, and filter subscriptions from AdGuard / Peter Lowe's list.
