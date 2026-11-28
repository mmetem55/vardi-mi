# Veri Paketleri

İlk açılışta beklememek için bazı veriler APK içinde taşınır ve çevrimiçi kaynaklarla güncellenir.

## Gömülü paketler
Dizin: `app/src/main/assets`.

| Dosya | İçerik | Üretim |
|---|---|---|
| `seed.zip` | Hat listesi, durak listesi, güzergah dosyaları, durak-hat dizini | `tools/capture_seed.sh` |
| `shapes.bin` | İETT güzergah geometrisi | `tools/build_shapes.py` |
| `segments.bin` | İBB trafik yol segmentleri | cihazdaki `files/segments.bin` kopyası |
| `transit.json` | Minibüs, dolmuş ve deniz ulaşımı tarifeleri | `tools/build_transit.py` |

## Çalışma zamanı kopyaları
Paketlerin güncel kopyaları `filesDir` altında tutulur ve gömülü kopyanın yerine kullanılır: `shapes.bin`, `transit.json`, `segments.bin`. `static/` ve `routes/` klasörleri `seed.zip` ile açılır.

## Güncelleme
`Updater`, Wi-Fi veya sınırsız ağda ve veri tasarrufu kapalıyken çalışır; haftada bir `UpdateJob` ile ya da Ayarlar'dan elle başlatılır. Düşük öncelikli tek iş parçacığında yürür. Kısmen inen paket çalışan kopyanın yerine geçmez.

- **Hat ve durak listesi:** Yeniden indirilir; içerik değişmediyse işlenmez. Yeni veya özellikleri değişen hatların güzergahı yeniden alınır.
- **Güzergah dosyaları:** 30 günden eski olanlar, çalışma başına en çok 200 hat.
- **Güzergah geometrisi:** İBB CKAN `metadata_modified` değeri değişirse GeoJSON akıtılarak cihazda sadeleştirilir, Douglas-Peucker 3 m.
- **Minibüs ve deniz tarifeleri:** GTFS CSV dosyaları indirilip `transit.json` biçimine çevrilir.
- **Trafik yolları:** 60 günde bir veya elle. Bölümlerden biri indirilemezse mevcut dosya korunur.
- İlk çalışmada gömülü kopya güncel sayılır; bu nedenle ilk açılışta indirme yapılmaz.

## Kaynaklar
Servis ve uç nokta listesi [API.md](API.md) belgesindedir. Ana veri setleri `data.ibb.gov.tr` üzerindeki `iett-hat-guzergahlari`, `public-transport-gtfs-data` ve `minibus-hatlari-verisi` kayıtlarıdır.

## Sınırlar
- GTFS tarifeleri İBB'nin son yayınına bağlıdır; takvim kayıtları eski olabilir ve uygulamada uyarı gösterilir.
- Metro İstanbul canlı tren konumu yayımlamaz; yalnızca tarife kullanılır.
- Baraj doluluk veri seti güncel olmadığından kullanılmaz.
