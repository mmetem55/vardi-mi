# Changelog

English summary of CHANGELOG.md. The Turkish file is authoritative.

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
- **Harita: durak baloncuğu ilk kare coerceIn çökmesi düzeltildi**
- **CI: release başlığı yalnızca sürüm numarası olarak ayarlandı**

## 0.3.0

### New & Security
- **İETT resilience layer:** Added a circuit breaker, real SOAP `faultstring` logging, and `iett.istanbul` fallbacks for planned departures and live line status (`GetLineStatus`).
- **Data Sources menu:** Added a live API endpoint tester and detailed log viewer under Settings → Performance.
- **Security hardening:** Added `network_security_config.xml` (HTTPS-only, system CAs), `AppUpdate.kt` hardening (Android Keystore HMAC, official repo pinning, safe filename checks), and Zip Slip protection in `Seed.kt`.
- **Android compatibility:** Lowered `minSdk` to 24 (Android 7.0+) and fixed the Android 8.1 back-button crash (`List.removeLast`).
- **On-duty pharmacies:** Switched to the live TeknikZeka API.
- **Journey planner & toolchain:** Added direct line scanning, mode diversity/exclusion filters, AGP `8.13.2`, Kotlin `2.2.21`, and MapLibre `13.5.5` (OpenGL).

## 0.2.9

### New
- Direction selection: The line page and the map show only the vehicles running in the selected direction. Vehicle arrows indicate the heading. Bus, rail, ferry and minibus lines share one direction card.
- Extra routes: The vehicles, stops and path of the selected route are shown.
- Timetables: Rail lines and stations list all departures of the day. Origin stops show scheduled departures and the time remaining.
- Rail: Added B1 Marmaray and B2 Halkalı – Bahçeşehir. Times are based on the timetable in İBB open data.
- Announcements: Added a Metro İstanbul tab and live fault notices. Announcements are shown as cards.
- City data: Added İSPARK tariffs.
- Traffic events: Accidents, broken-down vehicles, road works and other traffic notices are shown on the map with an icon for each type. The data is from the İBB Transportation Management Center.
- Metrobus: Added a map with the route and stops.
- Place search: Streets, neighbourhoods, schools, health facilities, businesses and other named places in İstanbul are searched on the device. Recent, nearby and popular places and categories are listed. Home search also finds places. The data is from OpenStreetMap contributors under the ODbL licence.
- Places on the map: Shops, schools, health facilities, sights and other places are shown with category icons. The layer can be turned off in the Layers menu.
- Journey planner: A route from the current location to a searched or long-pressed place is created with one tap.
- Route drawing: On the map, bus, metrobus, minibus and ferry legs follow the line's route, rail legs follow the tracks and walking legs follow the streets. Walking is dotted and each vehicle type has its own colour.
- Trip history: Recent journeys and places are listed. Records are kept only on the device.

### Data updates
- The database and the data packages can be updated at the same time.
- Updates continue after leaving the app. Progress is shown in a notification and in Settings.
- Timetables of all lines are bundled with the app.

### Fixes and improvements
- Requests are retried on temporary server errors. When live positions are unavailable, the reason is stated and scheduled departures are shown.
- Announcements are shown from the last received copy.
- The top of the map was reduced to two rows. Extra routes are chosen from the menu in the line box.
- Map filters and the traffic tile on the home page were redesigned. Traffic density is shown separately for the European and Asian sides.
- Minibus stops and piers have their own icons.
- The traffic layer fades in. The traffic icon no longer appears to load continuously while panning.
- Map panels and expandable sections open with a smooth transition.
- Journey results are kept when returning from the map or a line page.
- The place index, place search and journey preparation are faster. The place index uses less memory.
- Extra trips identical to the main route were removed. Other extra routes are named by origin and destination.
- The reserve fleet entry without stops is no longer counted as a line.
- The route line is kept when the map of the same line is reopened.
- A map opened from the bottom menu no longer shows the previous page's line and filters.
- Fixed a route count of zero and missing routes after an interrupted first setup.

### Legal texts
- Trip history was added to the Privacy Policy.

## 0.2.8

### New
- Route planner: "How to go?" was rewritten in C++. Bus, metrobus, rail, minibus and ferry are evaluated in one network with transfers. The best route and alternatives using different lines and vehicle types are listed. Each option expands step by step and is shown on the map.
- Place search: Well-known places, bus stops, rail stations, İSPARK car parks, garages, ferry piers, minibus stops and Photon (OpenStreetMap) are searched. The nearest stop is shown for each place.
- Map layers: Bus stops, rail, İSPARK car parks, İETT garages, metrobus stops, ferry piers, minibus stops, air quality stations and recent earthquakes were added.
- Location button: Three modes: free, follow and compass. Following shows a speed readout, heading and an accuracy ring.
- City data: Istanbul reservoir levels were added. The card shows the API source and licence attribution; the About screen states the source (dolulukorani.com, CC BY 4.0).
- App update: On Wi-Fi between 01:00 and 06:00 a new release is downloaded and verified. A banner is shown on the home screen and, if notifications are on, a notification is sent. Tapping it starts the installation. It can be turned off in Settings.

### Data updates
- The database and the data packs update separately, each with its own button. In automatic updates the database is updated first, then the data packs.
- The database update uses the data pack system: resumable download, verification and a progress indicator.
- Database files are verified with size and SHA-256 records. A damaged file is deleted and downloaded again.
- Interrupted downloads resume. A damaged pack is replaced with the bundled copy.
- Manual updates run in a foreground service. An unfinished background job is rescheduled.
- Clearing the database no longer deletes lists and routes.

### Fixes and improvements
- Back returns to the previous page instead of the home screen.
- The live map button on the metrobus page shows route 34G (Beylikdüzü – Söğütlüçeşme).
- Opening the map from another page resets location tracking, line, filters and place markers, then applies the requested view.
- The mini map on the line page no longer shows a white frame when returning.
- The city card on the home screen shows a placeholder while loading.
- The traffic layer is drawn within a zoom-dependent limit; recent areas are cached.
- Page transitions and card entrance and press animations were added.

### Legal texts
- The Privacy Policy and Terms of Use were rewritten under KVKK and Turkish law and moved to a sectioned card layout.
- A contact address was added.

## 0.2.7
- In-app update: Settings checks for a new version and downloads the APK for the device from GitHub releases. The SHA256SUMS checksum, package name, version number and signing certificate are verified before the Android install screen opens. Releases without a checksum file are not installed.
- Added the `REQUEST_INSTALL_PACKAGES` permission; installing needs the "install unknown apps" permission.

## 0.2.6
- Fix: on first launch the line list on a stop page could stay empty. The stop-line index is saved only after loading finishes, and an empty or stale file is rebuilt.
- Corrupt, partial or error-page service responses are no longer cached; an unreadable cache file is deleted and downloaded again.
- Access to native stop and segment data is protected by a read-write lock; caches use concurrent structures and route data uses a single snapshot.
- Weather and air quality caches are kept per location.
- Incompletely downloaded traffic geometry is not saved; update and announcement jobs stop when cancelled.
- Single User-Agent definition, checked file moves, dead code and comment fixes.

## 0.2.5
- Traffic layer: only the visible area is drawn, with a margin. Fade-in animation on open.
- Metrobus stops: old and unused stops removed; the opposite-direction stop is chosen only from metrobus stops.
- Rail line page shows the next trip, frequency and first and last departure.
- Home: scrollable shortcut strip for all transport types and a city summary (weather, air quality, earthquake, nearby car parks).
