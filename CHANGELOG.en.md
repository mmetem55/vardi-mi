# Changelog

English summary of CHANGELOG.md. The Turkish file is authoritative.

## 0.2.8

### New
- Route planner: "How to go?" was rewritten in C++. Bus, metrobus, rail, minibus and ferry are evaluated in one network with transfers. The best route and alternatives using different lines and vehicle types are listed. Each option expands step by step and is shown on the map.
- Place search: Well-known places, bus stops, rail stations, İSPARK car parks, garages, ferry piers, minibus stops and Photon (OpenStreetMap) are searched. The nearest stop is shown for each place.
- Map layers: Bus stops, rail, İSPARK car parks, İETT garages, metrobus stops, ferry piers, minibus stops, air quality stations and recent earthquakes were added.
- Location button: Three modes: free, follow and compass. Following shows a speed readout, heading and an accuracy ring.
- City data: Istanbul reservoir levels were added. The card shows the API source and licence attribution; the About screen states the source (dolulukorani.com, CC BY 4.0).
- App update: On Wi-Fi between 01:00 and 06:00 a new release is downloaded and verified. A banner is shown on the home screen and, if notifications are on, a notification is sent. Tapping it starts the installation. It can be turned off in Settings.

### Data updates
- The database and the data packs update separately, each with its own button. In automatic updates the database is updated first, then the data packs.
- The database update uses the data pack system: resumable download, verification and a progress indicator.
- Database files are verified with size and SHA-256 records. A damaged file is deleted and downloaded again.
- Interrupted downloads resume. A damaged pack is replaced with the bundled copy.
- Manual updates run in a foreground service. An unfinished background job is rescheduled.
- Clearing the database no longer deletes lists and routes.

### Fixes and improvements
- Back returns to the previous page instead of the home screen.
- The live map button on the metrobus page shows route 34G (Beylikdüzü – Söğütlüçeşme).
- Opening the map from another page resets location tracking, line, filters and place markers, then applies the requested view.
- The mini map on the line page no longer shows a white frame when returning.
- The city card on the home screen shows a placeholder while loading.
- The traffic layer is drawn within a zoom-dependent limit; recent areas are cached.
- Page transitions and card entrance and press animations were added.

### Legal texts
- The Privacy Policy and Terms of Use were rewritten under KVKK and Turkish law and moved to a sectioned card layout.
- A contact address was added.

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
