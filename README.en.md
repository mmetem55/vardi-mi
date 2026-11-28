# Vardı mı?

[Türkçe](README.md) · **English**

Open-source Android app for Istanbul public transport. It talks directly to the public İBB / İETT services (no backend, no account, no ads, no tracking).

> Not an official İETT, İBB or Metro İstanbul app and not affiliated with them.

## Features

- **Bus:** line and stop search, live vehicles, traffic-aware ETA and delay, timetables, extra routes.
- **Map:** MapLibre with OpenFreeMap (OpenStreetMap), İBB traffic layer, routes drawn on real road geometry.
- **Metrobus, rail, minibus/dolmuş, sea transport:** lines, stops, timetables, direct-connection planner.
- **City data:** İSPARK car parks, İETT garages, weather, air quality, recent earthquakes.
- **User:** favourites, notifications for favourite lines, Android backup, theme and language (Turkish, English), data saver.

## Build

Requirements: JDK 21, Android SDK 36, NDK 26.2, CMake 3.22.

```bash
./gradlew assembleDebug
./gradlew assembleRelease   # needs keystore.properties (see keystore.properties.example)
```

## Documentation

The detailed documents are written in Turkish.

[Architecture](docs/ARCHITECTURE.md) · [Data packs](docs/DATA.md) · [Maintenance](docs/MAINTENANCE.md) · [API sources](docs/API.md) · [Website](docs/SITE.md) (Turkish) · [Contributing](CONTRIBUTING.md) · [Security](SECURITY.md) · [Changelog](CHANGELOG.md)

## Licence

GNU GPL-3.0-or-later, see [LICENSE](LICENSE). Data sources keep their own licences.
