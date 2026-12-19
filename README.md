# Vardı mı?

**Türkçe** · [English](README.en.md)

İstanbul toplu ulaşımı için açık kaynaklı, sunucusuz Android uygulaması. İBB ve İETT'nin kamuya açık verilerini doğrudan kullanır; hesap, reklam ve izleme içermez.

> Resmî bir İETT, İBB veya Metro İstanbul uygulaması değildir; bu kuruluşlarla bağlantısı yoktur.

## Kurulum
İmzalı APK dosyaları [Releases](https://github.com/mmetem55/vardi-mi/releases) sayfasında ve [vardimi.site](https://vardimi.site) adresindedir. Gereksinim: Android 7.0 veya üzeri.

## Özellikler
- **Otobüs:** hat ve durak arama, canlı araç konumu, trafiğe göre tahmini varış ve rötar, sefer saatleri, ek güzergahlar.
- **Harita:** MapLibre ile OpenFreeMap ve OpenStreetMap verisi, İBB trafik katmanı, gerçek yol geometrisiyle güzergah çizimi.
- **Metrobüs, raylı sistem, minibüs ve dolmuş, deniz ulaşımı:** hatlar, duraklar, sefer saatleri, yol tarifi.
- **Şehir verileri ve katmanlar:** İSPARK doluluk, İETT garajları, hava durumu, hava kalitesi, baraj dolulukları, son depremler, trafik indeksi geçmişi ve İBB Açık Veri harita katmanları (İstanbulkart dolum, İBB Wi-Fi, elektrikli araç şarj istasyonları, taksi durakları) ve nöbetçi eczaneler (TeknikZeka API).
- **Kullanıcı:** favoriler, bildirimler (duyuru, özet, güncelleme), yerel aylık/yıllık özetler (Wrapped), resmi ve özel gün temaları, Android yedeği, tema, Türkçe ve English dil seçeneği, veri tasarrufu.

## Derleme
Gereksinimler: JDK 21, Android SDK 36, NDK 26.2, Rust (stable + `cargo-ndk`).

```bash
./gradlew assembleDebug      # hata ayıklama sürümü
./gradlew assembleRelease    # imzalı sürüm, keystore.properties gerekir
```

İmza için `keystore.properties.example` dosyası `keystore.properties` adıyla kopyalanır. Anahtar ve parolalar depoya eklenmez.

## Proje yapısı
| Yol | İçerik |
|---|---|
| `app/src/main/java/.../data` | İBB ve İETT servisleri, önbellek, kota, veri paketleri |
| `app/src/main/java/.../system` | Bildirim, yedekleme, dil, hata kaydı, arka plan işleri |
| `app/src/main/java/.../ui` | Arayüz: `screens`, `components`, `map`, `theme` |
| `app/src/main/rust` | Rust JNI çekirdeği (`libvardi.so`): coğrafi ızgara, A*, RAPTOR, GeoJSON, canlı veri ayrıştırma |
| `app/src/main/assets` | Gömülü veri paketleri |
| `tools/` | Veri paketlerini üreten betikler |
| `site/` | vardimi.site web sitesi |
| `docs/` | Mimari, veri, bakım, API ve site belgeleri |

## Belgeler
[Mimari](docs/ARCHITECTURE.md) · [Veri paketleri](docs/DATA.md) · [Bakım](docs/MAINTENANCE.md) · [Veri kaynakları](docs/API.md) · [Web sitesi](docs/SITE.md) · [Katkı](CONTRIBUTING.md) · [Güvenlik](SECURITY.md) · [Sürüm notları](CHANGELOG.md)

## İletişim
mete.menderes34@gmail.com

## Lisans
GNU GPL-3.0-or-later, bkz. [LICENSE](LICENSE). Veri kaynaklarının kendi lisansları geçerlidir: İBB Açık Veri Lisansı, OpenStreetMap ODbL, Open-Meteo CC BY 4.0, dolulukorani.com CC BY 4.0, TeknikZeka API (api.teknikzeka.net/eczane/; atıf: "Veri: TeknikZeka API", sağlayıcı koşulları geçerlidir).
