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

Canlı konum yanıtındaki `guzergahkodu` alanı (`142B_G_D0`) aracın yönünü ve güzergâhını belirtir; sefer saatlerindeki `SGUZERAH` ile aynı koddur. `_D0` ana güzergâhtır. Ek güzergâh işareti `GUZERGAH_ISARETI` alanından alınır, ayraç ve boşluklar atılır.

Canlı konum servisi saatte 100 istekle sınırlıdır. Uygulama 94 istekte durur ve sayacı kalıcı tutar. `GetBozukSatih_json`, `AracAnaVeri/AracOzellik.asmx` ve `ibb/ibb360.asmx` servisleri kullanılmaz. `GetBozukSatih_json` kayıtları sürücü sicil numarası içerir.

`GetKazaLokasyon_json` sunucu hatası döndürdüğü için kullanılmaz.

## Diğer servisler

| Kaynak | Adres | Kullanım |
|---|---|---|
| İBB trafik | `https://tkmservices.ibb.gov.tr/web/api/TrafficData` | `v1/TrafficIndex_Sc1_Cont`: genel, Anadolu ve Avrupa yakası yoğunluğu. `v4/SegmentData`: yol segmenti hızları. `v3/Segments/0` ile `9`: segment geometrisi |
| Metro İstanbul | `https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2` | `GetLines`, `GetStations`, `GetDirectionById`, `GetTimeTable` (POST), `GetServiceStatuses`, `GetAnnouncements/tr`: hatlar, istasyonlar, tarife, arıza ve duyurular |
| İSPARK | `https://api.ibb.gov.tr/ispark/Park` | `Park`: otopark listesi, kapasite ve boş yer. `ParkDetay?id=`: ücret tarifesi ve adres |
| Hava kalitesi | `https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler` | İstasyon ölçümleri |
| AFAD | `https://servisnet.afad.gov.tr/apigateway/deprem/apiv2/event/filter` | Son depremler |
| Open-Meteo | `https://api.open-meteo.com/v1/forecast` | Hava durumu; konum üç ondalık basamağa yuvarlanır |
| OpenFreeMap | `https://tiles.openfreemap.org/styles` | `positron` ve `dark` harita stilleri |
| dolulukorani.com | `https://www.dolulukorani.com/api/v1/provinces/istanbul` | İstanbul baraj doluluk oranı ve baraj bazında doluluk. Lisans CC BY 4.0, atıf: "Kaynak: dolulukorani.com (resmi kurum verilerinden derlenmiştir)" |
| Eczane Adresi | `https://eczaneadresi.com/api/public/v1/duty-pharmacies` | İstanbul nöbetçi eczaneleri (`?city=istanbul&limit=200`). Kaynak: e-Devlet / TİTCK. Lisans CC BY 4.0, zorunlu atıf: "Veri: Eczane Adresi" |
| Photon | `https://photon.komoot.io/api/` | Yer arama. Yalnızca yazılan metin ve İstanbul sınır kutusu gönderilir. Veri OpenStreetMap katkıcılarına aittir (ODbL) |
| GitHub | `https://api.github.com/repos/mmetem55/vardi-mi/releases/latest` | Uygulama güncellemesi: sürüm bilgisi, APK ve `SHA256SUMS` adresleri. Yalnızca kullanıcı denetimi başlattığında çağrılır |
| İBB Açık Veri Portalı | `https://data.ibb.gov.tr/api/3/action/package_show?id=` | CKAN: veri seti `metadata_modified` değeri ve kaynak adresleri |

Veri paketlerinin kaynak veri setleri `iett-hat-guzergahlari`, `public-transport-gtfs-data` ve `minibus-hatlari-verisi` adlarıyla yayımlanır. Metro İstanbul canlı tren konumu yayımlamaz. `GetTimeTable` bir istekte yaklaşık bir saatlik kalkış verir. Günün tarifesi saat saat sorulur, cihazda bir gün saklanır ve bağlantı yokken son kopya gösterilir. TCDD için herkese açık bir API veya duyuru akışı yoktur. Marmaray ve Halkalı – Bahçeşehir hatları `public-transport-gtfs-data` içindeki TCDD kayıtlarından alınır; canlı verisi yoktur.

## İstek kuralları
- Her servis önbelleklenir; süreler `Net` ve `Repo` içinde tanımlıdır.
- İstekler `VardiMi/<sürüm> (open-source Android; github.com/mmetem55/vardi-mi)` User-Agent bilgisiyle gönderilir.
- 429, 5xx ve bağlantı zaman aşımında okuma istekleri artan beklemeyle yeniden denenir. Canlı konum isteği kotaya sayıldığı için en fazla bir kez yinelenir.
- Canlı konum alınamazsa neden gösterilir ve planlı saatlere dönülür.
- Sefer saatleri sırasıyla servisten, cihazdaki kopyadan ve `assets/plans.zip` dosyasından okunur.
- Diğer hatalarda önbellekteki son veri gösterilir.
- Yer araması ve yol tarifi, cihazda kopyası bulunan verileri ağı beklemeden kullanır.
- `DurakDetay_GYY` boş veri kümesi döndürürse hat bir hafta boyunca yeniden sorulmaz.
- `YDK` gibi uzunluğu sıfır olan tahsis kayıtları hat listesine alınmaz.

## Lisans ve atıf
- İBB verileri: İBB Açık Veri Lisansı. Atıf: "Veri kaynağı: İstanbul Büyükşehir Belediyesi Açık Veri Portalı, data.ibb.gov.tr".
- Harita ve yer arama: OpenStreetMap katkıcıları, ODbL; OpenFreeMap; Photon.
- Baraj doluluk: dolulukorani.com, CC BY 4.0. Ham verinin sahibi ölçümü yayımlayan su idareleridir.
- Hava durumu: Open-Meteo, CC BY 4.0.
- Nöbetçi eczaneler: Eczane Adresi (`https://eczaneadresi.com/api-docs`), CC BY 4.0. Zorunlu atıf: "Veri: Eczane Adresi". Ham veriyi e-Devlet / TİTCK yayımlar.

## Trafik yoğunluk indeksi
`v1/TrafficIndex_Sc1_Cont` yanıtında `TI` şehir geneli, `TI_Av` Avrupa yakası, `TI_An` Anadolu yakasıdır.

## Trafik duyuruları
`https://tkmservices.ibb.gov.tr/web/api/IntensityMap/v1/CurrentAnnouncement` yürürlükteki duyuruları verir. `Metin` ve `MetinIng` duyuru metni, `xKoordinat` ve `yKoordinat` konum, `GirisTarihi` ve `BitisTarihi` geçerlilik süresidir. Olay türü metinden belirlenir.

## Şehir harita katmanları (`OpenCity.kt`)
- **İBB Açık Veri katmanları:** `https://data.ibb.gov.tr/api/3/action/package_search` ve `datastore_search` (anahtarsız, İBB Açık Veri Lisansı). İstanbulkart dolum noktaları, İBB Wi-Fi noktaları, elektrikli araç şarj istasyonları ve taksi durakları (bellekte 7 gün önbelleklenir).
- **Nöbetçi eczaneler:** `https://eczaneadresi.com/api/public/v1/duty-pharmacies?city=istanbul&limit=200` (anahtarsız, CORS açık, CC BY 4.0; ham kaynak: e-Devlet / TİTCK). Yanıttaki `status` alanı `ok`, `pending` (günün resmî listesi henüz yayımlanmadı) veya `official_empty` olarak `pharmacyStatus` akışında izlenir. Bellekte 5 dakika önbelleklenir ve ekranda `"Veri: Eczane Adresi"` atfıyla gösterilir.
- Tüm katmanlar `PoiSet` olarak haritada açılabilir ve her satırdan doğrudan `"Nasıl giderim?"` rota planlayıcısına bağlanır.

## Trafik indeksi geçmişi
`https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/28/H` saatlik trafik yoğunluk indeksi geçmişini döndürür (`City.trafficHistory()`).
