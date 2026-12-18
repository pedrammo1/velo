<p align="center">
  <img src="assets/velo-icon.png" width="128" alt="Velo Icon" />
</p>

<h1 align="center">Velo</h1>
<p align="center">
  Material 3 Android Download Manager with Multi-Segment Range Acceleration, Built-in Ad-Filtering Browser, and yt-dlp + FFmpeg Support.
</p>

<p align="center">
  <a href="https://github.com/pedrammo1/velo/releases/latest"><img alt="Latest Release" src="https://img.shields.io/github/v/release/pedrammo1/velo?label=Latest%20Release" /></a>
  <a href="https://github.com/pedrammo1/velo/releases"><img alt="Total Downloads" src="https://img.shields.io/github/downloads/pedrammo1/velo/total?label=Downloads" /></a>
  <a href="LICENSE"><img alt="License: GPL-3.0" src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" /></a>
  <a href="https://github.com/pedrammo1/velo/actions/workflows/build.yml"><img alt="Build Status" src="https://img.shields.io/github/actions/workflow/status/pedrammo1/velo/build.yml?label=Build" /></a>
  <img alt="Min Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-green.svg" />
  <img alt="Status: Beta" src="https://img.shields.io/badge/Status-Beta-orange.svg" />
</p>

<p align="center">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/pedrammo1/velo"><img alt="Add to Obtainium" src="https://img.shields.io/badge/Obtainium-Add%20to%20Obtainium-5B4CAD.svg" /></a>
</p>

> **Status: Beta** — Velo is currently in beta. Feedback and bug reports are welcome via [GitHub Issues](https://github.com/pedrammo1/velo/issues).

## Screenshots

| Downloads | Dark AMOLED | Browser + AdBlock | Files & Settings |
|---|---|---|---|
| <img src="assets/screenshots/01-downloads.png" width="200" alt="Downloads screen" /> | <img src="assets/screenshots/02-dark-amoled.png" width="200" alt="Dark AMOLED theme" /> | <img src="assets/screenshots/03-browser-adblock.png" width="200" alt="Browser with AdBlock" /> | <img src="assets/screenshots/04-files-settings.png" width="200" alt="Files and settings" /> |

## Download & Installation
Download the signed release APK matching your Android device from [**GitHub Releases**](https://github.com/pedrammo1/velo/releases/latest):

### Which flavor should I pick?

| Flavor | yt-dlp + FFmpeg | In-app updater | Best for |
|---|---|---|---|
| **full** | ✅ Bundled | ✅ Yes | Most users: media-site downloads (YouTube, Instagram, `.m3u8`/`.mpd` streams) plus everything below |
| **lite** | ❌ Not bundled (~5–15 MB) | ✅ Yes | Smallest direct download: 16-segment engine, DoH, proxy, AdBlock browser and Files manager without the video pack |
| **foss** | ❌ Not bundled | ❌ No (no `REQUEST_INSTALL_PACKAGES`) | F-Droid / IzzyOnDroid installs; updates come from your app store |

### APK variants

| Variant | Target Devices | Size |
|---|---|---|
| `Velo-v*-full-arm64-v8a-release.apk` **(Recommended)** | Modern 64-bit Android phones (Android 8+) | ~54.5 MB |
| `Velo-v*-full-armeabi-v7a-release.apk` | Older 32-bit ARM devices | ~48.1 MB |
| `Velo-v*-full-universal-release.apk` | All supported ARM ABIs combined | ~193 MB |
| `Velo-v*-lite-arm64-v8a-release.apk` | Modern 64-bit phones, no yt-dlp pack | ~5–15 MB |
| `Velo-v*-foss-arm64-v8a-release.apk` | F-Droid / IzzyOnDroid style installs | ~5–15 MB |

- Track releases with [Obtainium](https://github.com/ImranR98/Obtainium): tap **Add to Obtainium** above, or add `https://github.com/pedrammo1/velo` manually.
- In-app updates (full/lite: Settings → **Check for Updates**) verify both **SHA-256 digests** and **matching APK signing certificates** before installation. The foss flavor omits the self-updater entirely.

## Highlights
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
  - Integrated `youtubedl-android` (`yt-dlp` stable/nightly updater + `FFmpeg`, **full flavor**) automatically handling both supported media sites and sniffed `.m3u8`/`.mpd` streams with `Referer`/`User-Agent`/`Cookie` passthrough.

## Build Requirements & Contributing
- Android Studio / AGP `9.5.3`, Kotlin `2.5.0`, JDK `17`, Android SDK Platform `37`, Gradle `9.9.4` via the committed Gradle Wrapper (`gradlew` / `gradlew.bat`).
- Unit tests (all flavors): `./gradlew testFullDebugUnitTest testLiteDebugUnitTest testFossDebugUnitTest`
- Release APKs: `./gradlew assembleFullRelease assembleLiteRelease assembleFossRelease` (tagged `v*` builds fail if release keystore secrets are missing; `VELO_REQUIRE_RELEASE_SIGNING=true` is enforced on release tags).
- Instrumented smoke test (full flavor): `./gradlew connectedFullDebugAndroidTest`
- See [CHANGELOG.md](CHANGELOG.md) for full release history.

## Privacy & Known Limitations
- **Zero telemetry or analytics**: Velo collects no usage data. Download credentials/cookies are held only as needed in local app storage and cleared upon download completion; `android:allowBackup="false"` prevents cloud/ADB backups.
- **DoH Scope**: OkHttp DoH applies to Velo's download engine, probes, thumbnails, and API calls; Android WebView uses the device OS Private DNS / system DNS resolver.
- **Private Tab Profile Support**: Isolated WebView cookie stores require Android WebView with `MULTI_PROFILE` support (`androidx.webkit`); on older WebViews, third-party cookies, HTTP cache, and WebStorage are cleared when exiting private mode.

## License & Third-Party Notices
- Velo is licensed under **GNU GPL-3.0** (see [LICENSE](LICENSE)).
- Bundled third-party components include `youtubedl-android` (GPL-3.0), `yt-dlp`, `FFmpeg`, `OkHttp`, `okhttp-dnsoverhttps`, and filter subscriptions from AdGuard / Peter Lowe's list.
