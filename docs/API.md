# Veri Kaynakları

Uygulama aşağıdaki kamuya açık servisleri kullanır. Hiçbirinde kimlik doğrulama yoktur. İBB servisleri İBB Açık Veri Lisansı kapsamındadır ve kaynak gösterimi gerektirir.

## İETT servisleri

Adres kökü `https://api.ibb.gov.tr/iett`. Servisler SOAP/ASMX biçimindedir, ad alanı `http://tempuri.org/`. `_json` ile biten metotlar JSON metnini bir XML elemanının içinde döndürür; `Http.soap` zarftan metni çıkarır.

| Servis | Yol | Metot | Kullanım |
|---|---|---|---|
| Hat, durak, güzergah | `/UlasimAnaVeri/HatDurakGuzergah.asmx` | `GetHat_json`, `GetDurak_json`, `GetGaraj_json` | Hat, durak ve garaj listeleri |
| Güzergah durakları | `/ibb/ibb.asmx` | `DurakDetay_GYY`, `HatServisi_GYY` | Hattın durak sırası ve durumu; parametre `hat_kodu` |
| Sefer saatleri | `/UlasimAnaVeri/PlanlananSeferSaati.asmx` | `GetPlanlananSeferSaati_json` | Planlı sefer saatleri; parametre `HatKodu` |
| Duyurular | `/UlasimDinamikVeri/Duyurular.asmx` | `GetDuyurular_json` | Hat duyuruları |
| Canlı konum | `/FiloDurum/SeferGerceklesme.asmx` | `GetHatOtoKonum_json`, `GetFiloAracKonum_json` | Bir hattın veya tüm filonun araç konumu |

Canlı konum servisi saatte 100 istekle sınırlıdır. Uygulama 94 istekte durur ve sayacı kalıcı tutar. Aynı servisteki `GetBozukSatih_json` ve `GetKazaLokasyon_json` ile `AracAnaVeri/AracOzellik.asmx` ve `ibb/ibb360.asmx` servisleri kullanılmaz.

## Diğer servisler

| Kaynak | Adres | Kullanım |
|---|---|---|
| İBB trafik | `https://tkmservices.ibb.gov.tr/web/api/TrafficData` | `v1/TrafficIndex_Sc1_Cont`: genel, Anadolu ve Avrupa yakası yoğunluğu. `v4/SegmentData`: yol segmenti hızları. `v3/Segments/0` ile `9`: segment geometrisi |
| Metro İstanbul | `https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2` | `GetLines`, `GetStations`, `GetDirectionById`, `GetTimeTable` (POST), `GetServiceStatuses`: hatlar, istasyonlar, tarife, duyurular |
| İSPARK | `https://api.ibb.gov.tr/ispark/Park` | Otopark listesi, kapasite ve boş yer |
| Hava kalitesi | `https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler` | İstasyon ölçümleri |
| AFAD | `https://servisnet.afad.gov.tr/apigateway/deprem/apiv2/event/filter` | Son depremler |
| Open-Meteo | `https://api.open-meteo.com/v1/forecast` | Hava durumu; konum üç ondalık basamağa yuvarlanır |
| OpenFreeMap | `https://tiles.openfreemap.org/styles` | `positron` ve `dark` harita stilleri |
| dolulukorani.com | `https://www.dolulukorani.com/api/v1/provinces/istanbul` | İstanbul baraj doluluk oranı ve baraj bazında doluluk. Lisans CC BY 4.0, atıf: "Kaynak: dolulukorani.com (resmi kurum verilerinden derlenmiştir)" |
| Photon | `https://photon.komoot.io/api/` | Yer arama. Yalnızca yazılan metin ve İstanbul sınır kutusu gönderilir. Veri OpenStreetMap katkıcılarına aittir (ODbL) |
| GitHub | `https://api.github.com/repos/mmetem55/vardi-mi/releases/latest` | Uygulama güncellemesi: sürüm bilgisi, APK ve `SHA256SUMS` adresleri. Yalnızca kullanıcı denetimi başlattığında çağrılır |
| İBB Açık Veri Portalı | `https://data.ibb.gov.tr/api/3/action/package_show?id=` | CKAN: veri seti `metadata_modified` değeri ve kaynak adresleri |

Veri paketlerinin kaynak veri setleri `iett-hat-guzergahlari`, `public-transport-gtfs-data` ve `minibus-hatlari-verisi` adlarıyla yayımlanır. Metro İstanbul canlı tren konumu yayımlamaz.

## İstek kuralları
- Her servis önbelleklenir; süreler `Net` ve `Repo` içinde tanımlıdır.
- İstekler `VardiMi/<sürüm> (open-source Android; github.com/mmetem55/vardi-mi)` User-Agent bilgisiyle gönderilir.
- Servis hataları kullanıcıya iletilmez; önbellekteki son veri gösterilir.

## Lisans ve atıf
- İBB verileri: İBB Açık Veri Lisansı. Atıf: "Veri kaynağı: İstanbul Büyükşehir Belediyesi Açık Veri Portalı, data.ibb.gov.tr".
- Harita ve yer arama: OpenStreetMap katkıcıları, ODbL; OpenFreeMap; Photon.
- Baraj doluluk: dolulukorani.com, CC BY 4.0. Ham verinin sahibi ölçümü yayımlayan su idareleridir.
- Hava durumu: Open-Meteo, CC BY 4.0.
