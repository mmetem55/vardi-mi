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

## Bütünlük
- İndirmeler `.part` dosyasına yazılır ve kesilirse HTTP Range ile kaldığı yerden sürer. Dosya, sunucunun bildirdiği uzunluğa ve veri portalındaki boyut bilgisine uyduğunda yerine konur.
- Kurulan her paketin boyutu ve SHA-256 özeti kaydedilir. Uygulama her güncelleme çalışmasında paketleri denetler, haftada bir özeti yeniden hesaplar. Hasarlı paket silinir ve gömülü kopya kullanılır.
- Liste ve güzergah dosyaları, yenisi tam inmeden eskisinin yerine geçmez. Elle güncelleme ön plan hizmetinde çalışır, ekran kapanınca durmaz; arka plan işi tamamlanmazsa yeniden planlanır.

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

## Veritabanı ve veri paketleri
Veritabanı hat listesi, durak listesi ve durak sıralarından oluşur; veri paketleri güzergah çizgileri, minibüs tarifeleri, trafik yolları ve şehir verisidir. İkisi Ayarlar'da ayrı düğmelerle güncellenir. Haftalık otomatik güncellemede ve veri değişiminde önce veritabanı, sonra veri paketleri güncellenir. Her iki grupta da dosyalar boyut ve SHA-256 kayıtlarıyla doğrulanır; hasarlı dosya silinir ve yeniden indirilir ya da uygulamayla gelen kopya kullanılır.

## Sefer saati yedeği
`assets/plans.zip`, tüm İETT hatlarının planlı sefer saatlerini içerir ve `python3 tools/build_plans.py` ile üretilir. Üretimden sonra `Repo.BUNDLED_PLANS` değeri güncellenir. Favori ve son açılan hatların saatleri veritabanı güncellemesiyle yenilenir.

## Yol tarifi geçmişi
Seçilen yerler ve yolculuklar `trips` tercih dosyasında tutulur. Bu dosya Android yedeklemesine dahil değildir.

## Yer dizini
`assets/places_osm.bin`, İstanbul'daki adlı yerleri içerir ve `python3 tools/build_place_index.py` ile Geofabrik Türkiye dosyasından üretilir. Betik `osmium` paketini gerektirir. Arama cihazda yapılır. Çevrimiçi Photon sonuçları ek olarak kullanılır. Veri © OpenStreetMap katkıcılarına aittir ve ODbL lisanslıdır.

## Yol ağı
`assets/ways.bin`, İstanbul'daki yürünebilir yolları ve rayları içerir ve `python3 tools/build_ways.py` ile aynı Geofabrik dosyasından üretilir. Güzergâh çizimi cihazda hesaplanır; konum dışarı gönderilmez. Veri © OpenStreetMap katkıcılarına aittir ve ODbL lisanslıdır.
