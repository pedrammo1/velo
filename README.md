<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Material 3 Android Download Manager with Multi-Segment Range Acceleration, Built-in Ad-Filtering Browser, and yt-dlp + FFmpeg Support.
</p>

## Download & Installation
Download the signed release APK matching your Android device from [**GitHub Releases**](https://github.com/pedrammo1/velo/releases/latest):

| Variant | Target Devices | Size |
|---|---|---|
| `Velo-v*-arm64-v8a-release.apk` **(Recommended)** | Modern 64-bit Android phones (Android 8+) | ~54.5 MB |
| `Velo-v*-armeabi-v7a-release.apk` | Older 32-bit ARM devices | ~48.1 MB |
| `Velo-v*-universal-release.apk` | All supported ARM ABIs combined | ~193 MB |

- You can also track releases with [Obtainium](https://github.com/ImranR98/Obtainium) using `https://github.com/pedrammo1/velo`.
- In-app updates (Settings → **Check for Updates**) verify both **SHA-256 digests** and **matching APK signing certificates** before installation.

## Highlights (v3.2.0)
- **Material 3 Expressive UI**: 7 accent color palettes, Material You dynamic color (Android 12+), AMOLED black theme, hero circular progress indicator with 1-tap Slow Lane bandwidth toggle, and live per-connection lane telemetry.
- **Hardened Multi-Segment HTTP/1.1 Engine**:
  - Up to **16 parallel HTTP/1.1 Range segments** with dynamic tail work-stealing, strict HTTP `206` & full `start-end/total` `Content-Range` validation, automatic single-stream fallback on `200`, `If-Range` / `ETag` / `Last-Modified` resume validation, atomic `@Transaction` segment updates, `429`/`503` `Retry-After` backoff, and write-before-count safety with `NonCancellable` progress flushing.
  - Priority queue (`Urgent` boost), optional SHA-256 / MD5 checksum auto-verification, automatic `ConnectivityManager` Wi-Fi resume, Android 14/15 `dataSync` `onTimeout` handling, `START_STICKY` foreground service, and WorkManager foreground scheduling.
- **Privacy & Networking**:
  - **Standards-Compliant RFC 8484 DoH** (`okhttp-dnsoverhttps`) for Cloudflare, AdGuard, Google, and Quad9 with hardcoded bootstrap IPs, IPv4+IPv6, proxy routing, and optional **Strict DoH (No System Fallback)**.
  - **HTTP & SOCKS5 Proxy** applied consistently across OkHttp transfers, Coil image loading, and Android WebView (`ProxyController`), plus HTTPS→HTTP redirect credential/cookie downgrade protection and opt-in-strict Clipboard checking.
  - **Storage & Files**: Internal storage vs. SD Card selector, fail-closed SAF/MediaStore export, `StatFs` free-space pre-checks, and UTF-8 byte-safe filename sanitization.
- **Built-in Browser, Ad-Blocker & Stream Tools**:
  - Multi-tab WebView browser with `androidx.webkit` `ProfileStore` private tabs (isolated cookies wiped after `WebView.destroy()` and at startup), `MIXED_CONTENT_NEVER_ALLOW`, gesture-required sanitized `intent://` handling, active/inactive tab `onPause()` lifecycle power savings, and DuckDuckGo default search.
  - Ad-filtering engine with streaming parser, exception rules (`@@||`), eTLD+1 `$third-party` and `$domain=` scoping, and per-selector CSS element hiding.
  - Integrated `youtubedl-android` (`yt-dlp` stable/nightly updater + `FFmpeg`) automatically handling both supported media sites and sniffed `.m3u8`/`.mpd` streams with `Referer`/`User-Agent`/`Cookie` passthrough.

## Build Requirements & Contributing
- Android Studio / AGP `8.9.2`, JDK `17`, Android SDK Platform `35`, Gradle `8.11.1` (note: Gradle wrapper JAR is omitted from git; CI installs Gradle via `gradle/actions/setup-gradle`).
- Run `gradle testDebugUnitTest` for JVM unit tests and `gradle assembleRelease` for release APKs (tagged `v*` builds fail if release keystore secrets are missing).
- See [CHANGELOG.md](CHANGELOG.md) for full release history.

## Privacy & Known Limitations
- **Zero telemetry or analytics**: Velo collects no usage data. Download credentials/cookies are held only as needed in local app storage and cleared upon download completion; `android:allowBackup="false"` prevents cloud/ADB backups.
- **DoH Scope**: OkHttp DoH applies to Velo's download engine, probes, thumbnails, and API calls; Android WebView uses the device OS Private DNS / system DNS resolver.
- **Private Tab Profile Support**: Isolated WebView cookie stores require Android WebView with `MULTI_PROFILE` support (`androidx.webkit`); on older WebViews, third-party cookies, HTTP cache, and WebStorage are cleared when exiting private mode.

## License & Third-Party Notices
- Velo is licensed under **GNU GPL-3.0** (see [LICENSE](LICENSE)).
- Bundled third-party components include `youtubedl-android` (GPL-3.0), `yt-dlp`, `FFmpeg`, `OkHttp`, `okhttp-dnsoverhttps`, and filter subscriptions from AdGuard / Peter Lowe's list.
