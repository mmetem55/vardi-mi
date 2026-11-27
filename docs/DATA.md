# Veri Paketleri

Uygulama ilk açılışta beklememek için bazı verileri APK içinde taşır ve çevrimiçi kaynaklarla günceller.

## Gömülü paketler (`app/src/main/assets`)

| Dosya | İçerik | Üretim |
|---|---|---|
| `seed.zip` | Hat listesi, durak listesi, güzergah dosyaları, durak-hat dizini | `tools/capture_seed.sh` |
| `shapes.bin` | İETT güzergah geometrisi (yol üzerinde çizgiler) | `tools/build_shapes.py` |
| `segments.bin` | İBB trafik yol segmentleri | cihazdaki `files/segments.bin` kopyası |
| `transit.json` | Minibüs, dolmuş ve deniz ulaşımı tarifeleri | `tools/build_transit.py` |

## Çalışma zamanı kopyaları

Paketin güncel kopyası `filesDir` altında tutulur ve gömülü kopyanın yerine kullanılır: `shapes.bin`, `transit.json`, `segments.bin`; `static/` ve `routes/` klasörleri `seed.zip` ile açılır.

## Güncelleme (`Updater`)

- Çalışma koşulu: Wi-Fi veya sınırsız ağ ve veri tasarrufu kapalı. Haftada bir (`UpdateJob`) veya Ayarlar'dan elle.
- Düşük öncelikli tek iş parçacığında çalışır; kısmen inen paket çalışan kopyanın yerine geçmez.
- **Hat/durak listesi:** yeniden indirilir; durak içeriği değişmediyse işlenmez. Yeni veya özellikleri (ad, uzunluk, süre) değişen hatların güzergahı yeniden alınır.
- **Güzergah dosyaları:** 30 günden eski olanlar, çalışma başına en çok 200 hat.
- **Güzergah geometrisi** (`shapes.bin`): İBB CKAN `metadata_modified` değişirse GeoJSON akıtılarak cihazda sadeleştirilir (Douglas-Peucker, 3 m).
- **Minibüs/deniz tarifeleri:** GTFS CSV dosyaları indirilip cihazda `transit.json` biçimine çevrilir.
- **Trafik yolları:** 60 günde bir veya elle.
- İlk çalışmada gömülü kopya taze sayılır; bu yüzden ilk açılışta indirme yapılmaz.

## Kaynaklar

[API.md](API.md) dosyasında hizmet ve uç nokta listesi vardır. Başlıca veri setleri (data.ibb.gov.tr): `iett-hat-guzergahlari`, `public-transport-gtfs-data`, `minibus-hatlari-verisi`.

## Bilinen sınırlar

- GTFS tarifeleri İBB'nin son yayınına bağlıdır (takvim kayıtları eski olabilir); uygulamada uyarı gösterilir.
- Metro İstanbul canlı tren konumu yayımlamaz; yalnızca tarife kullanılır.
- Baraj doluluk veri seti güncel olmadığı için kullanılmaz.
