# Vardı mı?

[Türkçe](README.md) · **English**

Open-source Android app for Istanbul public transport. It uses the public İBB and İETT services directly, with no backend, account, advertising or tracking.

> Not an official İETT, İBB or Metro İstanbul application and not affiliated with them.

## Installation
Signed APK files are on the [Releases](https://github.com/mmetem55/vardi-mi/releases) page and at [vardimi.site](https://vardimi.site). Android 8.0 or later is required.

## Features
- **Bus:** line and stop search, live vehicle positions, traffic-based arrival estimates and delays, timetables, additional routes.
- **Map:** MapLibre with OpenFreeMap and OpenStreetMap data, İBB traffic layer, routes drawn on real road geometry.
- **Metrobus, rail, minibus and dolmuş, sea transport:** lines, stops, timetables, directions.
- **City data and layers:** İSPARK car parks, İETT garages, weather, air quality, dam levels, recent earthquakes, traffic index history, and İBB Open Data map layers (İstanbulkart top-up, İBB Wi-Fi, EV charging stations, taxi stands) and on-duty pharmacies (TeknikZeka API).
- **User:** favourites, notifications (line alerts, summaries, updates), local monthly/yearly summaries (Wrapped), official/special day themes, Android backup, themes, Turkish and English, data saver.

## Build
Requirements: JDK 21, Android SDK 36, NDK 26.2, Rust (stable + `cargo-ndk`).

```bash
./gradlew assembleDebug
./gradlew assembleRelease    # requires keystore.properties, see keystore.properties.example
```

## Documentation
The detailed documents are in Turkish.

[Architecture](docs/ARCHITECTURE.md) · [Data packs](docs/DATA.md) · [Maintenance](docs/MAINTENANCE.md) · [Data sources](docs/API.md) · [Website](docs/SITE.md) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Changelog](CHANGELOG.md)

## Contact
mete.menderes34@gmail.com

## Licence
GNU GPL-3.0-or-later, see [LICENSE](LICENSE). Data sources keep their own licences: İBB Open Data Licence, OpenStreetMap ODbL, Open-Meteo CC BY 4.0, dolulukorani.com CC BY 4.0, TeknikZeka API (api.teknikzeka.net/eczane/; attribution: "Veri: TeknikZeka API", provider terms apply).
