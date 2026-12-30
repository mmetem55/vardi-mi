# Sürüm Notları

## 0.3.2

- **Cloudflare Worker ile canlı İETT araçları, duyurular, hava kalitesi ve trafik geçmişini bağla**
- **Rust uzamsal indeksini JSye taşı ve haritayı hızlandır**
- **CORS engelli APIleri temizle, shapes.bin ekle ve Nasıl Giderim düzelt**
- **Harita performansını iyileştir ve ayrıntılı kaynak test logu ekle**
- **Haritayı OpenStreetMap yap, logoyu ekle ve eksik özellikleri tamamla**
- **Beta web uygulamasını mobil tasarıma uyarla ve İETT SOAP isteklerini kaldır**
- **Web uygulamasını parçalı yapı ve api.txt verileriyle yenile**
- **Ayarlarda tekrar eden kilit ekranı başlığını kaldır**
- **Web uygulaması beta sürümünü ekle ve indirme düğmesini düzelt**
- **Web sitesinde özellik anlatımını genişlet ve tasarımı yenile**
- **Web sitesine animasyon ve arayüz iyileştirmeleri ekle**
- **Web sitesini kompakt ve sade tasarımla yenile**
- **Web sitesi ekran görüntülerini güncelle**
- **Web sitesini sade ve resmi tasarımla yenile**
- **Web sitesini modern ve kompakt tasarımla yenile**
- **Yerel şifreli kasa yedeklemeden izole edildi, Android yedekleme için geçici aktarım eklendi**
- **Kilit ekranı bildirimi kaldırıldı, güvenlik/bellek iyileştirmeleri ve Rust şifreli kasa eklendi**
- **Kilit ekranı üst çubuğu tüm ekranlarla zenginleştirildi ve küçültülebilir yapıldı**
- **Kilit ekranı üst çubuğu yeniden tasarlandı ve ayarlar tek seçeneğe indirildi**
- **Android 7-17 uyumlu kilit ekranı modu ve hızlı geçiş HUD'ı eklendi**
- **Pusula konisi takip modunda ekrana kilitlendi ve animasyon döngüsü düzeltildi**
- **Android 7-9 cihazlar için Conscrypt TLS 1.3 sağlayıcısı eklendi**
- **Deprem verisi ve Veri Kaynakları ekranı api.orhanaydogdu.com.tr/deprem API'sine geçirildi**
- **Pusula animasyonu senkronize edildi ve AFAD için Android 7-9 SSL uyumlu yedek kaynak eklendi**
- **Pusula döngüsü ms.user yedeğiyle düzeltildi ve AFAD test adresi güncellendi**
- **Pusula Android 7-17 uyumlu 3 kademeli sensör yedeği ile düzeltildi**
- **Geçici özel gün önizleme kodu kaldırıldı; ücretsiz ulaşım kontrolü ve 13:00 oto bildirim güncellendi**
- **Özel gün rozet ikonları, gerçekçi traverten Anıtkabir, detaylı alet edevat ve bayram motifleri yenilendi**
- **Özel gün bildirimleri 13:00 ve rozetsiz yapıldı; Bandırma Vapuru, Anıtkabir, alet edevat ve detaylı cami motifleri eklendi**
- **Özel gün bildirimleri düz ve sade hale getirildi**
- **Özel gün bildirimleri resimsiz, 11 ayrı çok katmanlı XML vektör ikon ile yenilendi**
- **Özel gün bildirimleri temalı ikonlar, dairesel rozet ve BigPictureStyle banner ile donatıldı**
- **Özel günler için 11 XML vektör ikonu, doğru ay-yıldız geometrisi ve detaylı motifler eklendi**
- **HomeScreen tekrar eden importlar temizlendi**
- **Özel gün derleme hataları düzeltildi ve geçici bildirim deneme butonu eklendi**
- **Özel gün temaları vektör çizimler, rozet kartı ve konfetti ile yenilendi**
- **Geçici özel gün teması önizleme kartı eklendi**
- **OpenCity.kt cleanText regex kaçış karakteri düzeltildi**
- **Konumdan adres hesaplama ve City/Repo disk önbellekleme eklendi**
- **İBB Wi-Fi ve taksi adres ayrıştırması ile Wrapped İngilizce çevirileri eklendi**
- **strings.xml set_backup_sub kesme işareti kaçışı düzeltildi**
- **Tam otomatik resmi Android Auto Backup sistemine geçildi**
- **SAF JSON yedekleme, konum izni akışları ve içerik rengi düzeltmeleri**
- **Yasal metin alt boşluğu ve ilk açılış cam efekti düzeltildi**
- **Düzeltme: Alt çubuk saydam cam gölge/arka plan sorunu ve kalan 8 ekranda alt boşluk giderildi**
- **Düzeltme: Kök LocalContentColor ve SectionCard contentColor ile tüm siyah yazı sorunları giderildi**
- **Düzeltme: Cam yüzeylerde siyah yazı sorunu (contentColor) giderildi ve alt çubuk saydamlığı artırıldı**
- **Düzeltme: Direction.kt içinde eksik Color importu giderildi**
- **Arayüz: Kalan tüm satırlar, arama çubukları, harita hapları ve yön kartı cam sisteme alındı**
- **Arayüz: Yarı saydam cam efekti tüm ekranlara ve bileşenlere yayıldı**
- **Arayüz: Haze 2.2.0 cam sistemi kartlar, menü satırları ve harita butonlarına yayıldı**
- **Düzeltme: Yüzen cam alt çubuk yüksekliği (LocalNavBarHeight) tüm ekranlara ve haritaya eklendi**
- **Arayüz: Haze 2.2.0 yüzen buzlu cam alt menü ve ortak glassSurface bileşeni eklendi**
- **Arayüz ve Rust: dead_code uyarısı silindi, cam efekti anahtarı ve 6 yeni renk eklendi**
- **Düzeltme: Hat çizelge renkleri haritayla eşitlendi ve durak harita odak simgesi eklendi**
- **Arayüz: Deniz/minibüs hat renkleri, durak ve bozuk satıh simgeleri ile İSPARK metinleri yenilendi**
- **Arayüz: Rota çizgisinden ayrışan mavi/zeytin yuvarlak otobüs simgesi ve bütünleşik yön oku**
- **Düzeltme: Harita simge adları OpenFreeMap çakışmasına karşı vm- önekiyle ayrıldı**
- **Harita simgelerini ve araç yön işaretçilerini Material vektör ikonlarla yenile**
- **Arayüz: Hat duyurularına ayırıcı/rozet ve durak varışlarına animasyon/shimmer eklendi**
- **Düzeltme: Eksik FOSS arayüz kütüphaneleri app/build.gradle.kts içine eklendi**
- **Düzeltme: AGP 9 için kotlin.android eklentisi kaldırıldı**
- **Arayüz: Konfetti Compose, Compose stability, sayaç ve timeline bileşenleri eklendi**
- **Temizlik: Kalan runCatching ve R8 metadata uyarıları giderildi**
- **Temizlik ve Arayüz: Tüm derleme uyarıları çözüldü ve UI cilalandı**
- **Düzeltme: HazeMaterials.thin() remember dışına alındı**
- **Gradle: AGP 9.3.0 için wrapper 9.5.0 sürümüne yükseltildi**
- **Bağımlılıklar: AGP 9, Kotlin 2.5, Compose BOM 2026.08 ve FOSS UI kütüphaneleri**
- **Arayüz: MaterialKolor ve Haze entegrasyonu ile M3 Expressive iyileştirmeleri**
- **Arayüz: UI/UX Pro Max ve M3 Expressive tema/bileşen iyileştirmeleri**
- **Metin: Arama ipucu ve Daha fazla menü açıklamaları güncellendi**
- **Arayüz: Otobüs başlıkları, varsayılan kutucuk boyutu ve kapsül butonlar**
- **Arayüz: Arama sonuçlarını ulaşım türlerine göre ayır ve ana sayfayı iyileştir**
- **Özellik: Ana ekran aramasına tüm ulaşım hatları ve durakları eklendi**
- **ui: polish home tiles/badges, clean live vehicle header and restore route button**
- **fix: move onPoi to HomeScreen and pass guzergah to showLine**
- **feat: show bus icon, direction and refresh button for searched live vehicles**
- **fix: hide raw line status code 1 and add live door/plate search**
- **fix: use scoped async inside runBlocking in City.allAirStations**
- **fix: use DiskCache read/write and runBlocking in City.allAirStations**
- **feat: add disk caching, map vector icons, all AQI stations and filter empty accidents**
- **fix: add missing FontWeight import in SettingsScreen**
- **feat: fix İETT dates/null rows, polish city layers and add pre-release updates**
- **refactor: merge extra İETT services into Repo and clean UI cards**
- **feat: add İETT V.1.5 SOAP services and announcement TIP field**
- **ci: auto-update CHANGELOG.en.md on release**
- **Docs: CHANGELOG.md/CHANGELOG.en.md 0.3.0–0.3.1 düzenlendi ve release.yml not üretimi düzeltildi**
- **Fix: Duyuru boşluk/detay penceresi ve güncelleme izin dönüşü takılması düzeltildi**
- **Feat: Duyuru fallback'ine Detail sayfa metni, duyuru numarası ve otomatik canlı geçiş eklendi**
- **Fix: Duyurular SOAP birincil yapıldı, web yedeği ve HTML entity çözümü düzeltildi**

## 0.3.1

- **refactor: merge extra İETT services into Repo and clean UI cards**
- **feat: add İETT V.1.5 SOAP services and announcement TIP field**
- **ci: auto-update CHANGELOG.en.md on release**
- **Docs: CHANGELOG.md/CHANGELOG.en.md 0.3.0–0.3.1 düzenlendi ve release.yml not üretimi düzeltildi**
- **Fix: Duyuru boşluk/detay penceresi ve güncelleme izin dönüşü takılması düzeltildi**
- **Feat: Duyuru fallback'ine Detail sayfa metni, duyuru numarası ve otomatik canlı geçiş eklendi**
- **Fix: Duyurular SOAP birincil yapıldı, web yedeği ve HTML entity çözümü düzeltildi**
- **Release 0.3.1: StopScreen canlı hat yedeği ve sürüm artışı**
- **Feat: Report-3 uç noktaları, routesAtStopWeb yedeği ve GTFS stop_times.zip desteği**
- **Fix: Veri Kaynakları üst buton aralığı ve baraj API test URL'si düzeltildi**
- **Feat: Ayarlar altına Veri Kaynakları canlı API test ve günlük ekranı eklendi**
- **Fix: Kalıcı İETT fallback mimarisi (iett.istanbul + circuit breaker + canlı hat durumu)**
- **site: yeni ekran görüntüleri, Android 7.0+ ve ana sayfa sekmesi**
- **Fix: Android 7-14 geri tuşu çökmesi (List.removeLast) düzeltildi**
- **change minSdk 24**
- **minSdk change 24**
- **Feat: Nöbetçi eczane kaynağı TeknikZeka API olarak güncellendi ve belgeler yenilendi**
- **Fix: AppUpdate.kt joinToString satır sonu düzeltildi**
- **Fix: AppUpdate.kt regex kaçış karakteri düzeltildi**
- **Security: Güncelleme akışı, Android Keystore HMAC, HTTPS ve Zip Slip sıkılaştırması**
- **Chore: AGP 8.13.2, Kotlin 2.2.21, MapLibre 13.5.5 (OpenGL) ve Android 7+ (API 24)**
- **Feat: Doğrudan hat taraması ve mod başına zengin rota çeşitliliği**
- **Feat: Çoklu ulaşım çeşidi ve mod hariç tutma filtreleri eklendi**
- **Fix: WrappedScreen importları ve router.rs testi düzeltildi**
- **Fix: Router, MapLibre 16KB, onTimeout, yedekleme, çeviri ve tek kaynak sürüm**
- **Docs: Eczane Adresi (CC BY 4.0), İBB katmanları ve yasal sayfalar güncellendi**
- **Fix: Places.Place sub ve kind parametreleri eklendi**
- **Fix: CityLayersScreen routeTo çağrısı Places.Place tipine çevrildi**
- **Feat: Eczane Adresi v1 API, başlık buton aralığı ve Nasıl giderim bağlantısı eklendi**
- **Fix: Pazar ve kültür katmanları kaldırıldı, nöbetçi eczane canlı API'ye bağlandı**
- **Fix: CityLayersScreen trLower importu ve CompactRow subtitle parametresi düzeltildi**
- **Feat: İBB Açık Veri şehir katmanları, trafik geçmişi, CHANGELOG düzeltmesi ve belgeler güncellendi**
- **Feat: Resmi ve özel gün temaları, ücretsiz ulaşım tespiti ve temalı bildirimler eklendi**
- **UI: Ayarlar bildirim ve özet başlıkları ile açıklamaları sadeleştirildi**
- **Feat: Yerel aylık ve yıllık özet (Wrapped) sistemi, bildirimler ve menü eklendi**
- **Perf: ways.rs düz komşuluk dizisi ve router.rs düz RAPTOR matrisi**
- **Perf: GeoJSON sabit noktalı serileştirme, A* cos/exits ve Regex optimizasyonu**
- **Fix: PlanScreen.kt eksik FontWeight importu eklendi**
- **UI: Nasıl giderim filtre çubuğu ikonlu kapsül tasarımla ve tüm yararlı filtrelerle yenilendi**
- **Refactor: kullanılmayan C++ kodu kaldırıldı, dokümanlar güncellendi ve rota planlayıcıya filtreler eklendi**
- **UI: minibüs, vapur ve metrobüs durak listeleri özelleşmiş zaman çizelgesine geçirildi**
- **TransitScreens: eksik Color importu eklendi**
- **UI: Marmaray (B1/B2) ve tüm raylı sistem durak listesi İETT tarzı ray zaman çizelgesine geçirildi**
- **MapScreen: hat büyütme ve sekme geçişine belirgin fade/scale/örtü animasyonu eklendi**
- **MapScreen: frame listener imzası ve animateFloat import düzeltildi**
- **Harita: textureMode ve yükleme animasyonu ile siyah ekran/ghosting giderildi, Rust bellek sıkıştırıldı**
- **CI: veri paketleri ve veritabanı yenileme 7 günde bir çalışacak şekilde ayarlandı**
- **Rust: resident shapes.bin ve PlaceIndex UTF-8 depolama ile kopya RAM azaltıldı**
- **Rust: live parseVehicles ve SOAP çıkarıcı eklendi, places ön-katlandı, CI veri yenileme eklendi**
- **Rust: trafficGeoJson ve wayRoute (A*) çekirdeğe taşındı, JVM segment kopyaları kaldırıldı**
- **Rust: shapes, places ve stopsGeoJson motoru eklendi, bellek ve GC iyileştirildi**
- **Harita: syncStopScreen bildirim sırası düzeltildi**
- **Harita: durak baloncuğu kamera takibi ve ekran dışı gizleme düzeltildi**
- **Harita: durak baloncuğu iyileştirildi; Ayarlar'a Performans menüsü eklendi**
  - Durak baloncuğu 248 dp sabit genişliğe alındı, ilk kare hayalet (ghost) sorunu giderildi.
  - Uygulama stiline uygun hafif açılış/kapanış animasyonu eklendi.
  - Ayarlar > Hata kayıtları altına Rust çekirdeği, bellek ve canlı hız testi içeren Performans ekranı eklendi.
- **Harita: durak baloncuğu ilk kare coerceIn çökmesi düzeltildi**
- **CI: release başlığı yalnızca sürüm numarası olarak ayarlandı**

## 0.3.0

### Yenilikler ve Güvenlik
- **İETT dayanıklılık katmanı:** `api.ibb.gov.tr/iett` SOAP servisleri için devre kesici (circuit breaker), gerçek `faultstring` okuma, `iett.istanbul` sefer saatleri ve canlı hat durumu (`GetLineStatus`) yedekleri eklendi.
- **Veri Kaynakları menüsü:** Ayarlar → Performans altına canlı API test ve ayrıntılı günlük ekranı eklendi.
- **Güvenlik sıkılaştırması:** `network_security_config.xml` (yalnızca HTTPS ve sistem sertifikaları), `AppUpdate.kt` (Android Keystore HMAC, resmi repo doğrulama, güvenli dosya adı) ve `Seed.kt` Zip Slip koruması eklendi.
- **Eski Android uyumu:** `minSdk 24` (Android 7.0+) ve Android 8.1 geri tuşu çökmesi (`List.removeLast`) düzeltildi.
- **Nöbetçi eczane:** Canlı kaynak TeknikZeka API olarak güncellendi.
- **Rota planlayıcı ve altyapı:** Doğrudan hat taraması, mod çeşitliliği/hariç tutma filtreleri, AGP `8.13.2`, Kotlin `2.2.21` ve MapLibre `13.5.5` (OpenGL) güncellemeleri yapıldı.

## 0.2.9

### Yeni
- Yön seçimi: Hat sayfasında ve haritada yalnızca seçilen yöne giden araçlar gösterilir. Araç okları gidiş yönünü belirtir. Otobüs, raylı sistem, vapur ve minibüs hatlarında ortak yön kartı kullanılır.
- Ek güzergâh: Seçilen güzergâhın araçları, durakları ve yol çizgisi gösterilir.
- Sefer saatleri: Raylı hatlarda ve istasyonlarda günün tüm seferleri listelenir. Hattın başladığı duraklarda planlı kalkışlar ve kalan süre gösterilir.
- Raylı sistem: B1 Marmaray ve B2 Halkalı – Bahçeşehir hatları eklendi. Saatler İBB açık verisindeki tarifeye dayanır.
- Duyurular: Metro İstanbul sekmesi ve anlık arıza bildirimleri eklendi. Duyurular kart görünümünde gösterilir.
- Şehir verileri: İSPARK ücret tarifeleri eklendi.
- Trafik olayları: Kaza, araç arızası, yol çalışması ve diğer trafik duyuruları türüne özel simgelerle haritada gösterilir. Veri kaynağı İBB Ulaşım Yönetim Merkezi'dir.
- Metrobüs: Güzergâhı ve durakları gösteren harita eklendi.
- Yer arama: İstanbul'daki sokak, mahalle, okul, sağlık kuruluşu, işletme ve diğer adlı yerler cihazda aranır. Son gidilen, yakındaki ve popüler yerler ile kategoriler listelenir. Ana sayfa araması yerleri de bulur. Veri kaynağı OpenStreetMap katkıcılarıdır, lisansı ODbL'dir.
- Haritada yerler: Mağaza, okul, sağlık, gezilecek yer ve diğer yerler kategori simgeleriyle gösterilir. Katmanlar menüsünden kapatılabilir.
- Yol tarifi: Aranan veya haritada uzun basılan yer için konumdan güzergâh tek dokunuşla oluşturulur.
- Güzergâh çizimi: Haritadaki rota otobüs, metrobüs, minibüs ve vapurda hattın güzergâhını, raylı sistemde rayları, yürüme bölümlerinde sokakları izler. Yürüme noktalı çizgiyle, araç türleri ayrı renkle gösterilir.
- Yolculuk geçmişi: Son yolculuklar ve son gidilen yerler listelenir. Kayıtlar yalnızca cihazda tutulur.

### Veri güncelleme
- Veritabanı ve veri paketleri aynı anda güncellenebilir.
- Güncelleme uygulamadan çıkıldığında sürer. İlerleme bildirimde ve Ayarlar'da gösterilir.
- Tüm hatların sefer saatleri uygulamayla birlikte gelir.

### Düzeltme ve iyileştirme
- Geçici sunucu hatalarında istek yeniden denenir. Canlı konum alınamadığında neden belirtilir ve planlı sefer saatleri gösterilir.
- Duyurular son alınan kopyadan gösterilir.
- Haritanın üst bölümü iki satıra indirildi. Ek güzergâhlar hat kutusundaki menüden seçilir.
- Harita filtreleri ve ana sayfadaki trafik kutusu yeniden tasarlandı. Trafik yoğunluğu Avrupa ve Asya yakası için ayrı gösterilir.
- Minibüs ve vapur durakları kendi simgeleriyle gösterilir.
- Trafik katmanı geçişli olarak yüklenir. Gezinirken trafik simgesinin sürekli yükleniyor görünmesi giderildi.
- Harita panelleri ve açılır bölümler yumuşak geçişle açılır.
- Yol tarifinde haritadan veya hat sayfasından dönüldüğünde sonuçlar korunur.
- Yer dizini, yer araması ve yol tarifi hazırlığı hızlandırıldı. Yer dizininin bellek kullanımı azaltıldı.
- Ana güzergâhla aynı olan ek seferler kaldırıldı. Diğer ek güzergâhlar başlangıç ve varış adıyla gösterilir.
- Durağı bulunmayan yedek filo kaydı hat sayılmaz.
- Aynı hattın haritası yeniden açıldığında güzergâh çizgisi korunur.
- Alt menüden açılan harita önceki sayfanın hat ve filtrelerini göstermez.
- Güzergâh sayısının sıfır görünmesi ve yarıda kalan ilk kurulumda güzergâhların eksik kalması giderildi.

### Yasal metinler
- Gizlilik Politikası'na yolculuk geçmişi eklendi.

## 0.2.8

### Yeni
- Yol tarifi: "Nasıl giderim?" C++ ile yeniden yazıldı. Otobüs, metrobüs, raylı sistem, minibüs ve vapur tek ağda, aktarmalı olarak değerlendirilir. En iyi güzergâh ile farklı hat ve araç türlerinden alternatifler listelenir. Her seçenek adım adım açılır ve haritada gösterilir.
- Yer arama: Bilinen yerler, otobüs durakları, raylı sistem istasyonları, İSPARK otoparkları, garajlar, iskeleler, minibüs durakları ve Photon (OpenStreetMap) taranır. Her yer için en yakın durak gösterilir.
- Harita katmanları: Otobüs durakları, raylı sistem, İSPARK otoparkları, İETT garajları, metrobüs durakları, iskeleler, minibüs durakları, hava kalitesi istasyonları ve son depremler eklendi.
- Konum düğmesi: Serbest, takip ve pusula olmak üzere üç kip. Takipte hız göstergesi, bakış yönü ve doğruluk halkası gösterilir.
- Şehir verileri: İstanbul baraj doluluk oranları eklendi. Kartta API kaynağı ve lisans atfı yer alır; Hakkında ekranında kaynak belirtilir (dolulukorani.com, CC BY 4.0).
- Uygulama güncellemesi: Wi-Fi bağlıyken 01:00–06:00 arasında yeni sürüm indirilir ve doğrulanır. Ana sayfada afiş gösterilir; bildirimler açıksa bildirim gönderilir. Bildirime dokunmak kurulumu başlatır. Ayarlardan kapatılabilir.

### Veri güncelleme
- Veritabanı ve veri paketleri ayrı güncellenir. Her birinin kendi düğmesi vardır. Otomatik güncellemede önce veritabanı, sonra veri paketleri güncellenir.
- Veritabanı güncellemesi veri paketi sistemini kullanır: kaldığı yerden devam eden indirme, doğrulama ve ilerleme göstergesi.
- Veritabanı dosyaları boyut ve SHA-256 kayıtlarıyla doğrulanır. Hasarlı dosya silinip yeniden indirilir.
- Kesilen indirmeler kaldığı yerden sürer. Hasarlı paket gömülü kopyayla değiştirilir.
- Elle güncelleme ön plan hizmetinde çalışır. Tamamlanmayan arka plan işi yeniden planlanır.
- Veritabanı temizleme artık listeleri ve güzergâhları silmez.

### Düzeltme ve iyileştirme
- Geri tuşu bir önceki sayfaya döner; ana sayfaya atmaz.
- Metrobüs sayfasındaki canlı harita düğmesi 34G güzergâhını (Beylikdüzü – Söğütlüçeşme) gösterir.
- Haritaya başka sayfadan geçişte konum takibi, hat, filtre ve yer işaretleri sıfırlanır; istenen görünüm uygulanır.
- Hat sayfasındaki mini harita geri dönüşte beyaz kare göstermez.
- Ana sayfadaki şehir kartı yüklenirken yer tutucu gösterir.
- Trafik katmanı yakınlaştırma düzeyine göre sınırlı çizilir; son alanlar önbelleğe alınır.
- Sayfa geçişlerine ve kartlara giriş ve basma animasyonları eklendi.

### Yasal metinler
- Gizlilik Politikası ve Kullanım Koşulları KVKK ve Türk hukukuna göre yeniden yazıldı ve bölümlü kart düzenine alındı.
- İletişim adresi eklendi.

## 0.2.7
- Uygulama içi güncelleme: Ayarlar'dan yeni sürüm denetlenir, cihaza uygun APK GitHub sürümlerinden indirilir. SHA256SUMS özeti, paket adı, sürüm numarası ve imza sertifikası doğrulandıktan sonra Android kurulum ekranı açılır. Özet dosyası olmayan sürümler kurulmaz.
- `REQUEST_INSTALL_PACKAGES` izni eklendi; kurulum için "bilinmeyen uygulamaları yükleme" izni gerekir.

## 0.2.6
- Düzeltme: ilk açılışta durak sayfasındaki hat listesi boş kalabiliyordu; durak-hat dizini yalnızca yüklendikten sonra kaydedilir, boş veya eski dosya yeniden oluşturulur.
- Bozuk, eksik veya hata sayfası içeren servis yanıtları önbelleğe yazılmaz; okunamayan önbellek dosyası silinip yeniden indirilir.
- Yerel durak ve segment verisine erişim okuma-yazma kilidiyle korunur; önbellekler eşzamanlı yapılara, güzergah verisi tek anlık görüntüye taşındı.
- Hava durumu ve hava kalitesi önbelleği konuma göre tutulur.
- Eksik indirilen trafik geometrisi kaydedilmez; güncelleme ve duyuru işleri iptal edildiğinde durur.
- Tek User-Agent tanımı, dosya taşıma sonuçlarının denetimi, ölü kod ve eksik açıklama düzeltmeleri.

## 0.2.5
- Trafik katmanı: yalnızca görünen bölge (kenar payıyla) çiziliyor; uzak zoomda tüm veri olan yollar, yakında sadece o bölge. Açılışta yumuşak belirme animasyonu.
- Metrobüs durakları: eski ve kullanılmayan duraklar (Avcılar, Edirnekapı garajı) çıkarıldı; karşı yön durağı yalnızca metrobüs duraklarından seçiliyor.
- Raylı hat sayfasında sıradaki sefer, sıklık ve ilk-son sefer özeti.
- Ana sayfa: kaydırılabilir kısayol şeridi (tüm ulaşım türleri) ve şehir özeti (hava, hava kalitesi, deprem, yakın otoparklar).

## 0.2.4
- İlk açılış verisi (hat, durak, güzergah) APK içine gömüldü; ilk açılışta bekleme kalktı.
- Haftalık veri güncellemesi yalnızca değişen hatları yeniden indirir ve düşük öncelikte çalışır.
- Kaynak kodu paketlere ayrıldı; belgeler eklendi.
- Deniz ulaşımı kalkış saatleri saat tablosu olarak gösteriliyor; hava kalitesi en yakın ölçüm öncelikli.
- Minibüs menüsü tek isimde toplandı (dolmuşlar dahil).

## 0.2.3
- Şehir verileri, deniz ulaşımı, minibüs yol tarifi, raylı sistem yön seçici, favoriler ve renk menüsü.

## 0.2.2
- Veri paketlerinin otomatik güncellenmesi (güzergah çizgileri, minibüs tarifeleri, trafik yolları).

## 0.2.1
- Gizlilik politikası ve kullanım koşulları, dil seçimi, tema ve veri tasarrufu, Android yedeği, hata kaydı.

## 0.1.0
- İlk sürüm: hatlar, duraklar, canlı harita, trafik, tahmini varış, duyurular.
