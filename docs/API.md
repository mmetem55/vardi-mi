# İstanbul Toplu Ulaşım — Açık API Referansı

Bu doküman, İstanbul'daki toplu ulaşım (otobüs, metro, tramvay, otopark, bisiklet, trafik)
verilerine erişmek için kullanılabilecek **resmi, halka açık ve ücretsiz** API/web
servislerinin bir envanteridir. `istnext` (iettnext) projesinin ne kullandığı/kullanmadığı
ayrıca not edilmiştir. Sıfırdan, FOSS bir uygulama kurarken referans olması için
hazırlanmıştır.

> **Önemli not:** Aşağıdaki servislerin tamamı İBB'nin (İstanbul Büyükşehir Belediyesi)
> kendi **Açık Veri Portalı** (`data.ibb.gov.tr`) üzerinde belgelenmiş, resmi
> kamu servisleridir — "kapalı/gizli" bir API değildir. Lisans: **İBB Açık Veri Lisansı**
> (CC BY 4.0 muadili) — kaynak gösterme (attribution) şartı var, ticari kullanım
> genelde serbest ama lisans metnini projende mutlaka gözden geçir.
> Kaynak: İBB Açık Veri Portalı lisans sayfası.

---

## 0. Genel İlkeler (Mimariye Başlamadan Önce Oku)

1. **API key / token yok.** Hiçbir serviste kimlik doğrulama gerekmiyor — anonim erişim.
2. **CORS yok.** Bu servisler tarayıcıdan (web app / PWA) doğrudan `fetch()` ile
   çağrılamaz; sunucu CORS header'ı dönmüyor. Native mobil (Android/iOS) uygulama
   bu sorunu yaşamaz. Web sürümü planlıyorsan **mutlaka** bir backend proxy/BFF
   (Cloudflare Worker, basit bir Node/Express vs.) gerekir.
3. **Format tuzağı:** `*.asmx` servisler klasik ASP.NET SOAP servisleridir. `_json`
   son ekli metotlar JSON döndürür ama çoğu zaman bu JSON, bir XML `<string>`
   elemanının *içine gömülü* string olarak gelir (yani önce XML parse edip sonra
   içindeki string'i tekrar JSON.parse etmen gerekebilir). `_XML` metotları saf XML
   döner. Entegrasyon öncesi Postman/curl ile gerçek response'u mutlaka incele.
4. **Rate limit:** Resmi dokümanda **tek bir sayısal limit** var (aşağıda 1.3'te).
   Diğer servislerde yazılı bir limit yok, ama bu "sınırsız" anlamına gelmez —
   agresif/otomatik yoğun kullanım idari tepkiye yol açabilir (bkz. istnext'in
   yaşadığı "idari baskı" deneyimi). **Server tarafında cache'le, istemciden
   doğrudan ve sık çağırma.**
5. **Mimari önerisi:** Tek bir backend (senin kontrolündeki bir sunucu/worker)
   periyodik olarak (örn. 30-60 sn'de bir) bu servisleri çeker, sonucu cache'ler,
   kendi istemcilerine (web+mobil) normalize edilmiş REST/JSON olarak sunar. Bu hem
   CORS'u çözer hem upstream'e giden toplam istek sayısını binlerce kullanıcıdan
   bağımsız, sabit tutar.

---

## 1. İETT — Otobüs (✅ doğrulandı, canlı test edildi)

Resmi doküman: *"İETT Web Servisi Kullanım Dokümanı v1.4"*, İBB Açık Veri Portalı
üzerinde yayınlı. Aşağıdaki 7 servisin tamamı `api.ibb.gov.tr` altında, SOAP/ASMX.

### 1.1 Hat-Durak-Güzergah Servisi
`https://api.ibb.gov.tr/iett/UlasimAnaVeri/HatDurakGuzergah.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `GetDurak_json` | `DurakKodu` (opsiyonel, boşsa tüm duraklar) | Durak kodu, adı, koordinat, ilçe, yön bilgisi, akıllı durak durumu, fiziksel durumu, durak tipi, erişilebilirlik |
| `GetGaraj_json` | — | Tüm garajlar: ID, ad, kısa kod, koordinat |
| `GetHat_json` | `HatKodu` (opsiyonel, boşsa tüm hatlar) | Hat kodu, adı, tarife, uzunluk, sefer süresi |

*istnext karşılığı: `station-suggestions`, `line-information` endpoint'leri bu servisi
sarmalıyor (alan adları `DURAK_DURAK_KODU`, `DURAK_ADI` vb. birebir eşleşiyor).*

### 1.2 Duyurular Servisi
`https://api.ibb.gov.tr/iett/UlasimDinamikVeri/Duyurular.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `GetDuyurular_json` | — | Hat kodu, son güncelleme zamanı, duyuru metni/mesajı (anlık sefer duyuruları) |

*istnext karşılığı: `announcements` / `stop-announcements` (canlı testte boş `[]` döndü,
muhtemelen o an duyuru yoktu — endpoint çalışıyor).*

### 1.3 Sefer Gerçekleşme (Filo Durum) Servisi — ⚠️ saatte 100 istek limiti
`https://api.ibb.gov.tr/iett/FiloDurum/SeferGerceklesme.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `GetFiloAracKonum_json` | — | **Tüm filonun** canlı konumu: operatör, garaj, kapı no, zaman, boylam/enlem, hız, plaka |
| `GetHatOtoKonum_json` | hat kodu | Belirli bir hattaki araçların konumu: kapı no, koordinat, hat/güzergah kodu, yön, son konum zamanı, en yakın durak |
| `GetBozukSatih_json` | — | Şoförlerin bildirdiği bozuk yol mesajları |
| `GetKazaLokasyon_json` | tarih (`yyyy-MM-dd`) | Kaza konumları (zaman, koordinat, tip) |

> **Canlı tracking için `GetFiloAracKonum_json` kullan**, hat-hat `GetHatOtoKonum_json`
> çağırma — 100/saat limiti tüm filoyu tek çağrıda almakla çok daha mantıklı kullanılır
> (örn. 36 saniyede bir tüm filo = saatte 100 çağrı).

*istnext karşılığı: `line-vehicles` (`GetHatOtoKonum_json`'a karşılık geliyor,
`vehicleDoorCode`/`guzergah` alanları doğrudan eşleşiyor).*

### 1.4 İBB (Genel) Servisi
`https://api.ibb.gov.tr/iett/ibb/ibb.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `DurakDetay_GYY` | `hat_kodu` | Hat üzerindeki durakların sırası, kodu, adı, koordinat, tip, bölge/ilçe |
| `HatServisi_GYY` | `hat_kodu` | Hat kodu, adı, tam adı, hat durumu |

*istnext karşılığı: `route-stations` — ama istnext bu JSON servisini **kullanmıyor**,
bunun yerine iett.istanbul web sitesinin HTML'ini scrape ediyor (bkz. Bölüm 4). Senin
projende bu resmi JSON servisi doğrudan kullanman, HTML scraping'den çok daha
sağlam/kalıcı bir çözüm olur.*

### 1.5 Planlanan Sefer Saati Servisi
`https://api.ibb.gov.tr/iett/UlasimAnaVeri/PlanlananSeferSaati.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `GetPlanlananSeferSaati_json` | `HatKodu` (zorunlu) | Hat kodu/adı, güzergah kodu, yön, gün tipi (iş günü/cmt/pazar), saat |

*istnext karşılığı: `line-time-table` — bu da resmi servisi değil, web sitesinin HTML
tablosunu kullanıyor. Senin projen için bu servisi doğrudan kullan.*

### 1.6 Araç Özellik Servisi
`https://api.ibb.gov.tr/iett/AracAnaVeri/AracOzellik.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `GetAkarYakitToplamLitre_json` | yıl, ay | Aylık toplam yakıt tüketimi (litre). 2019 öncesi veri yok. |

(İstatistik/analitik amaçlı; canlı bir kullanıcı özelliği için pek gerekmez.)

### 1.7 İBB 360 Servisi
`https://api.ibb.gov.tr/iett/ibb/ibb360.asmx?wsdl`

| Metot | Parametre | Döner |
|---|---|---|
| `GetIettArsivGorev_json` | tarih (`yyyyMMdd`) | Arşivlenmiş görev kayıtları: hat, güzergah, kapı no, başlangıç/bitiş saati, görev durumu |
| `GetIettYolculukHat_Json` | tarih (`yyyy-MM-dd`) | En çok yolculuk yapılan 50 hattın yolcu sayıları |

---

## 2. Trafik Yoğunluk Endeksi (✅ doğrulandı, canlı test edildi)

`https://tkmservices.ibb.gov.tr/web/api/TrafficData/v1/TrafficIndex_Sc1_Cont`

- Metot: `GET`, parametre yok.
- Döner: `{"TI": <genel>, "TI_An": <Anadolu yakası>, "TI_Av": <Avrupa yakası>}`
  (0-100 arası yüzde, anlık trafik yoğunluğu).
- Auth yok, CORS başlığı istnext testinde gözlenmedi (yine proxy öner).

*istnext karşılığı: ana sayfadaki trafik yüzdesi birebir bu servisten geliyor.*

---

## 3. Metro İstanbul / Tramvay / Füniküler (⚠️ kısmen doğrulanmış — kullanmadan önce teyit et)

İBB Açık Veri Portalı'nda Metro İstanbul'a ait ayrı veri setleri var (ör. *"Metro
Istanbul Sefer Tarifeleri Listesi Web Servisi"*, *"Metro Istanbul Arıza Türleri
Listesi"*), her biri kendi yardım sayfasına (help page) link veriyor. Üçüncü taraf
kaynaklarda `api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/...` namespace'i altında
metotlar görülüyor (örn. `GetActivities`, hat listesi — renk kodu/RGB dahil — ve
istasyon/arıza bilgisi döndüren uçlar). **Bunları projene eklemeden önce:**

1. `data.ibb.gov.tr` üzerinde "metro istanbul" ile ara, ilgili dataset sayfasındaki
   "Web Services Help Page" linkine git — tam ve güncel metot/parametre listesi orada.
2. İstnext bu servisleri **hiç kullanmıyor** (yalnızca otobüse odaklı) — yani burada
   senin için el değmemiş, farklılaşabileceğin bir alan var (çok hatlı/intermodal bir
   uygulama yapmak istersen).

*istnext karşılığı: yok — istnext sadece İETT otobüs verisi kullanıyor, metro/tramvay/
Marmaray/vapur hiç kapsanmıyor.*

---

## 4. İSPARK — Otopark (⚠️ kısmen doğrulanmış, istnext kullanmıyor)

Açık kaynaklarda (akademik/üçüncü taraf projeler) gözlenen uçlar:

| URL | Döner |
|---|---|
| `GET https://api.ibb.gov.tr/ispark/Park` | Tüm otopark listesi: ID, ad, kapasite, boş kapasite, konum |
| `GET https://api.ibb.gov.tr/ispark/ParkDetay?id=<ParkID>` | Otopark detayı: aylık abonelik ücreti, doluluk vb. |

Doluluk yüzdesi = `(BosKapasite / Kapasitesi) * 100` şeklinde hesaplanabiliyor.
Resmi İBB Açık Veri Portalı'nda ayrıca İSPARK'a özgü belgelenmiş bir web servis
dokümanı da mevcut — eklemeden önce `data.ibb.gov.tr`'de "ispark" araması yapıp
güncel dokümanı indir.

*istnext karşılığı: yok. "Park Et Devam Et" / otopark entegrasyonu istersen boş alan.*

---

## 5. İSBike — Paylaşımlı Bisiklet (✅ resmi doküman bulundu, istnext kullanmıyor)

Resmi doküman: *"İSBike Web Servis Kullanım Dokümanı v1.0"* (İBB Açık Veri Portalı).

| URL | Metot | Döner |
|---|---|---|
| `https://api.ibb.gov.tr/ispark-bike/GetStationStatus` | `POST` (body'de istasyon no) | Tek istasyon durumu: Guid, istasyon no, son bağlantı zamanı, boş/dolu durumu |
| `https://api.ibb.gov.tr/ispark-bike/GetAllStationStatus` | `POST` (boş body) | Tüm istasyonların durumu |

*istnext karşılığı: yok. Son-kilometre/bisiklet entegrasyonu için kullanılabilir.*

---

## 6. İstnext'in Kullandığı Ama RESMİ API Olmayan Kaynaklar (⚠️ dikkat)

Canlı test sırasında şunu doğruladık: istnext'in backend'i bazı veriler için resmi
SOAP servislerini değil, **iett.istanbul'un kendi web sitesini HTML olarak
scrape ediyor**:

- Güzergah/durak sırası → `iett.istanbul/.../StationDetail?dkod=...` sayfasının HTML'i
  (oysa bunun resmi karşılığı yukarıdaki **1.4 `DurakDetay_GYY`**)
- Sefer saatleri tablosu → website'in HTML tablosu (resmi karşılığı **1.5
  `GetPlanlananSeferSaati_json`**)
- Ana sayfa duyuruları → `iett.istanbul/announcement/Detail/{id}` sayfası (resmi
  `Duyurular.asmx`'ten farklı, muhtemelen genel/kurumsal duyurular için ayrı bir
  CMS sistemi)

**Tavsiye:** Kendi projende mümkün olduğunca **resmi JSON/SOAP servislerini**
kullan (1.4 ve 1.5), HTML scraping'den kaçın — çünkü:
1. İETT web sitesini her redesign ettiğinde regex'lerin bozulur.
2. Scraping, resmi API kullanımına göre İBB nezdinde "kötü niyetli otomasyon" olarak
   algılanma riski daha yüksek (muhtemelen istnext'in yaşadığı baskının bir nedeni).
3. Resmi servis zaten aynı veriyi temiz JSON olarak veriyor — ekstra iş yok.

---

## 7. Genel İBB Açık Veri Portalı (CKAN API)

Yukarıdakilerin dışında tüm veri setlerini (demografi, çevre, belediye hizmetleri vb.)
programatik keşfetmek için portal, standart bir **CKAN** API'si sunuyor:

- `https://data.ibb.gov.tr/api/3/action/package_show?id=<dataset-id>` → bir veri
  setinin tüm kaynak (resource) URL'lerini JSON olarak döner.
- `https://data.ibb.gov.tr/api/3/action/datastore_search?resource_id=<id>&limit=5`
  → CSV/tablo tipi veri setlerini sorgulamak için.
- Auth yok, JSON döner, CORS konusunda tutarsızlık bildirilmiş (bazı uçlarda yok) —
  yine proxy öner.

Yeni bir veri ihtiyacın çıkarsa önce `data.ibb.gov.tr`'de anahtar kelimeyle ara,
dataset sayfasındaki "API" sekmesinden doğrudan URL'i al.

---

## 8. Lisans ve Atıf

Tüm `data.ibb.gov.tr` veri setleri **İstanbul Büyükşehir Belediyesi Açık Veri
Lisansı** altında (CC BY 4.0'a benzer) — kaynak gösterme şartıyla paylaşılıyor.
FOSS projende README/hakkında sayfasında şu tarz bir atıf satırı bulundurman önerilir:

```
Veri kaynağı: İstanbul Büyükşehir Belediyesi (İBB) Açık Veri Portalı — data.ibb.gov.tr
```

---

## 9. Hızlı Referans Tablosu

| Kategori | Base URL | Auth | Rate limit | Format |
|---|---|---|---|---|
| İETT – Hat/Durak/Güzergah | `api.ibb.gov.tr/iett/UlasimAnaVeri/HatDurakGuzergah.asmx` | yok | belirtilmemiş | SOAP/JSON |
| İETT – Duyurular | `api.ibb.gov.tr/iett/UlasimDinamikVeri/Duyurular.asmx` | yok | belirtilmemiş | SOAP/JSON |
| İETT – Filo/Canlı Konum | `api.ibb.gov.tr/iett/FiloDurum/SeferGerceklesme.asmx` | yok | **100/saat** | SOAP/JSON |
| İETT – ibb.asmx | `api.ibb.gov.tr/iett/ibb/ibb.asmx` | yok | belirtilmemiş | SOAP/XML |
| İETT – Sefer Saati | `api.ibb.gov.tr/iett/UlasimAnaVeri/PlanlananSeferSaati.asmx` | yok | belirtilmemiş | SOAP/JSON |
| İETT – Araç Özellik | `api.ibb.gov.tr/iett/AracAnaVeri/AracOzellik.asmx` | yok | belirtilmemiş | SOAP/JSON |
| İETT – 360/Arşiv | `api.ibb.gov.tr/iett/ibb/ibb360.asmx` | yok | belirtilmemiş | SOAP/JSON |
| Trafik İndeksi | `tkmservices.ibb.gov.tr/web/api/TrafficData/v1/TrafficIndex_Sc1_Cont` | yok | gözlenmedi | JSON |
| Metro İstanbul | `api.ibb.gov.tr/MetroIstanbul/...` (teyit et) | yok | bilinmiyor | JSON |
| İSPARK | `api.ibb.gov.tr/ispark/Park`, `/ParkDetay` | yok | bilinmiyor | JSON |
| İSBike | `api.ibb.gov.tr/ispark-bike/GetStationStatus(All)` | yok | bilinmiyor | JSON |
| Açık Veri Portalı (CKAN) | `data.ibb.gov.tr/api/3/action/...` | yok | bilinmiyor | JSON |

---

## Kaynaklar

- İETT Web Servisi Kullanım Dokümanı v1.4 — İBB Açık Veri Portalı
- İSBike Web Servis Kullanım Dokümanı v1.0 — İBB Açık Veri Portalı
- data.ibb.gov.tr dataset sayfaları (Metro İstanbul, İSPARK, HatDurakGuzergah)
- Bu depodaki canlı API testleri (2026-11-10, Termux/curl ile doğrulandı):
  `main-announcements`, `station-suggestions`, `line-vehicles`, `line-information`,
  `query-vehicle`, `location-transform`, `route-stations`, `line-time-table`,
  `tkmservices.ibb.gov.tr` trafik endeksi
- `github.com/Rednexie/iettnext` kaynak kodu (istnext'in hangi endpoint'i nasıl
  çağırdığının referansı)
