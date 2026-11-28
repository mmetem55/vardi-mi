# Changelog

English summary of CHANGELOG.md. The Turkish file is authoritative.

## 0.2.7
- In-app update: Settings checks for a new version and downloads the APK for the device from GitHub releases. The SHA256SUMS checksum, package name, version number and signing certificate are verified before the Android install screen opens. Releases without a checksum file are not installed.
- Added the `REQUEST_INSTALL_PACKAGES` permission; installing needs the "install unknown apps" permission.

## 0.2.6
- Fix: on first launch the line list on a stop page could stay empty. The stop-line index is saved only after loading finishes, and an empty or stale file is rebuilt.
- Corrupt, partial or error-page service responses are no longer cached; an unreadable cache file is deleted and downloaded again.
- Access to native stop and segment data is protected by a read-write lock; caches use concurrent structures and route data uses a single snapshot.
- Weather and air quality caches are kept per location.
- Incompletely downloaded traffic geometry is not saved; update and announcement jobs stop when cancelled.
- Single User-Agent definition, checked file moves, dead code and comment fixes.

## 0.2.5
- Traffic layer: only the visible area is drawn, with a margin. Fade-in animation on open.
- Metrobus stops: old and unused stops removed; the opposite-direction stop is chosen only from metrobus stops.
- Rail line page shows the next trip, frequency and first and last departure.
- Home: scrollable shortcut strip for all transport types and a city summary (weather, air quality, earthquake, nearby car parks).
