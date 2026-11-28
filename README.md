# Vardı mı?

**Türkçe** · [English](README.en.md)

İstanbul toplu ulaşımı için açık kaynaklı, sunucusuz Android uygulaması. İBB ve İETT'nin kamuya açık verilerini doğrudan kullanır; hesap, reklam veya izleme içermez.

> Resmî bir İETT, İBB veya Metro İstanbul uygulaması değildir; bu kuruluşlarla bağlantısı yoktur.

## Özellikler

- **Otobüs:** hat ve durak arama, canlı araç konumu, trafiğe göre tahmini varış ve rötar, sefer saatleri, ek güzergahlar.
- **Harita:** MapLibre ve OpenFreeMap (OpenStreetMap), İBB trafik katmanı, gerçek yol geometrisiyle güzergah çizimi.
- **Metrobüs, raylı sistem, minibüs/dolmuş, deniz ulaşımı:** hatlar, duraklar, sefer saatleri, yol tarifi.
- **Şehir verileri:** İSPARK doluluk, İETT garajları, hava durumu, hava kalitesi, son depremler.
- **Kullanıcı:** favoriler, bildirim (favori hat duyuruları), Android yedeği, tema ve dil (Türkçe, English), veri tasarrufu.

## Derleme

Gereksinimler: JDK 21, Android SDK 36, NDK 26.2, CMake 3.22.

```bash
./gradlew assembleDebug          # hata ayıklama sürümü
./gradlew assembleRelease        # imzalı sürüm (keystore.properties gerekir)
```

İmza için `keystore.properties.example` dosyasını `keystore.properties` olarak kopyalayın. Anahtar ve parolalar depoya eklenmez.

## Proje yapısı

| Yol | İçerik |
|---|---|
| `app/src/main/java/.../data` | Veri katmanı: İBB/İETT servisleri, önbellek, kota, veri paketleri |
| `app/src/main/java/.../system` | Bildirim, yedekleme, dil, hata kaydı, arka plan işleri |
| `app/src/main/java/.../ui` | Arayüz: `screens`, `components`, `map`, `theme` |
| `app/src/main/cpp` | JNI: durak ızgarası, trafik tabanlı varış hesabı |
| `app/src/main/assets` | Gömülü veri paketleri (ilk açılış verisi) |
| `tools/` | Veri paketlerini üreten betikler |
| `docs/` | Mimari, veri, bakım ve API belgeleri |

## Belgeler

[Mimari](docs/ARCHITECTURE.md) · [Veri paketleri](docs/DATA.md) · [Bakım](docs/MAINTENANCE.md) · [API kaynakları](docs/API.md) · [Web sitesi](docs/SITE.md) · [Katkı](CONTRIBUTING.md) · [Güvenlik](SECURITY.md) · [Sürüm notları](CHANGELOG.md)

## Lisans

GNU GPL-3.0-or-later. Ayrıntı için [LICENSE](LICENSE). Veri kaynaklarının kendi lisansları geçerlidir (İBB Açık Veri Lisansı, OpenStreetMap ODbL, Open-Meteo CC BY 4.0).
