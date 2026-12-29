# Changelog

All notable releases of **Velo** are documented here.

## v3.3.1 (2026-12-29)
- **Browser link handler**: Velo now appears in the Android link chooser next to browsers; web links open in the AdBlock browser, file links open the download sheet.

## v3.3.0 (2026-12-18)
- **Beta release**: Velo is now explicitly marked as beta in the README and store metadata while it matures.
- **Distribution flavors**: Added `full`, `lite`, and `foss` product flavors. `full` bundles `yt-dlp + FFmpeg` and the in-app self-updater; `lite` drops the yt-dlp/FFmpeg bundle for a much smaller APK while keeping the multi-segment engine, DoH, proxy, AdBlock browser, and self-updater; `foss` additionally disables the self-updater and removes `REQUEST_INSTALL_PACKAGES` for F-Droid / IzzyOnDroid compliance.
- **Storefront & metadata**: README badges (including Status: Beta), Add to Obtainium, flavor download table, screenshots gallery placeholders, Fastlane metadata, and a GitHub social preview image.
- **Build**: Gradle wrapper validation in CI, per-flavor unit tests (`full`/`lite`/`foss`) and per-flavor signed release APKs; Room database (version 4) and release-signing guard unchanged.

## v3.2.0 (2026-11-29)
- **AdBlock & Filter Engine**: Fixed `AdBlockExtension.loadCachedLists()` dropping `$third-party` and `$domain=` rules; switched filter parsing to low-memory line streaming; added eTLD+1 subdomain matching so same-site CDNs aren't treated as third-party.
- **RFC 8484 DNS-over-HTTPS**: Replaced manual JSON DoH with `okhttp-dnsoverhttps` and hardcoded bootstrap IPs (fixing Quad9 JSON deprecation, parallel IPv4/IPv6 queries, proxy routing, and exact DoH host checks).
- **Stream Routing (`.m3u8` / `.mpd`)**: Routed sniffed HLS/DASH streams through `yt-dlp + FFmpeg` with browser `Referer`, `User-Agent`, `Cookie`, `--continue`, and speed-limiter alignment.
- **Engine Integrity & Redirect Security**: Added end/total validation to `Content-Range`, `NonCancellable` progress flush on Pause/Cancel, `@Transaction` atomic `replaceSegments`, `ETag`/`Last-Modified` reset on Refresh Link, resolved `finalUrl` reuse across segments, fail-closed `MediaStoreExporter`, and HTTPS→HTTP downgrade `Cookie`/`Authorization` stripping.
- **Android 14/15 Stability & Privacy**: Synchronized startup proxy hydration, applied proxy overrides to Coil and WebView (`ProxyController`), switched WebView mixed content to `NEVER_ALLOW`, cleaned stale private profiles at startup and after `WebView.destroy()`, added `WebStorage` clearing, respected `clipboardMonitorEnabled` before reading Android Clipboard, switched FGS to `START_STICKY` + notification throttling, paused active jobs cleanly on Android 15 `onTimeout`, and awaited completion in `ScheduledDownloadWorker`.
- **Fail-Closed Updater**: Required release SHA-256 digest by default, reused verified cached APKs, and checked matching signing certificates before launching APK install.

## v3.1.0 (2026-11-29)
- Enforced strict HTTP `206` / `Content-Range` checks, write-before-count byte ordering, non-retryable 4xx handling, and single-stream `200` fallback with `MockWebServer` failure-path unit tests.
- Added Android 15 `onTimeout`, `ScheduledDownloadWorker.setForeground`, `ConnectivityManager` network auto-resume, `StatFs` storage pre-checks, UTF-8 byte filename truncation, `androidx.webkit` multi-profile private tabs, sanitized `intent://` handling, `allowBackup="false"`, and release signing enforcement on CI tags.

## v3.0.0 (2026-11-29)
- Adopted Ketch & MDM architectural upgrades: dynamic tail work-stealing, live per-connection lanes, priority queue, slow lane chip, 7 M3 accent palettes, DoH resolver, CPU WakeLock, clickable completion notifications, and optional checksum verification.

## v2.2.0 – v1.0.0 (2026-11-28)
- Initial Material 3 download manager, multi-segment HTTP engine, SAF/SD card storage, file manager, built-in browser with AdGuard lists, and `yt-dlp + FFmpeg` integration.
