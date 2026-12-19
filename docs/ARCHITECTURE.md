# Mimari

Uygulama tek modüllü bir Android projesidir (`app`). Sunucu yoktur; veriler İBB ve İETT servislerinden doğrudan alınır ve cihazda önbelleğe yazılır.

## Paketler
Kök paket `com.mmetem55.vardimi`.

| Paket | Sorumluluk |
|---|---|
| kök | `MainActivity`, `VardiApp`, `Native` JNI köprüsü |
| `data` | Servis istemcileri ve depolar: `Repo`, `Traffic`, `Shapes`, `Transit`, `Extra`, `City`, `OpenCity`, `UsageTracker`, `SpecialDays`, `Updater`, `Seed` |
| `system` | `Lang`, `CrashLog`, `Notifier` ve `AnnouncementJob`, `Backup`, `UpdateJob` |
| `ui` | `App`: gezinme ve sekmeler |
| `ui.screens` | Ekranlar |
| `ui.components` | Ortak bileşenler: satır, düğme, segment, `ListPage` |
| `ui.map` | MapLibre katmanları, `MapScreen`, `MiniMap`, konum |
| `ui.theme` | Material 3 teması ve palet üretimi |

`system/UpdateService` elle veri güncellemesini ön plan hizmetinde, `system/Integrity` paket denetimini yürütür. `system/AppUpdate` uygulama güncellemesini yürütür: son sürümü GitHub API'sinden okur, APK'yı indirir, `SHA256SUMS` özetini, paket adını, sürüm numarasını ve imza sertifikasını doğrular, ardından `PackageInstaller` oturumunu başlatır. Android son onayı kullanıcıdan ister; `REQUEST_INSTALL_PACKAGES` izni ve bilinmeyen kaynaklardan kurulum izni gerekir.

`Native` sınıfı JNI adlarına bağlıdır. Paketi değişirse `app/src/main/rust/src/lib.rs` içindeki `Java_...` adları da değiştirilmelidir.

## Veri akışı
1. **İlk açılış:** `Seed`, gömülü `seed.zip` içindeki hat, durak ve güzergah dosyalarını uygulama verisine açar. Ağ gerekmez.
2. **Çalışma:** `Repo` verileri bellekte tutar, ekranlar `StateFlow` ile izler. Statik veri haftada bir, değiştiyse yenilenir.
3. **Canlı konum:** Yalnızca ekran açılırken veya yenileme istendiğinde sorgulanır. `RateLimiter` saatte 94 istekte durur ve sayacı kalıcı tutar.
4. **Tahmini varış:** Aracın güzergahtaki konumu ve İBB trafik hızlarından `Native.etaTraffic` hesaplar.
5. **Güncelleme:** `Updater`, Wi-Fi ve veri tasarrufu kapalıyken düşük öncelikle çalışır ve değişen veri paketlerini yeniden üretir, bkz. [DATA.md](DATA.md).

## Önbellek ve ağ
- `DiskCache` dosya tabanlıdır ve geçerlilik süresi uygular. Yanıtlar önbelleğe yazılmadan önce biçim denetiminden geçer.
- `Net`, mobil veride süreleri üç katına çıkarır ve büyük indirmeleri Wi-Fi'ye bırakır.
- Büyük paketler APK içinde gömülüdür; cihazdaki güncel kopya `filesDir` altında bunun yerine kullanılır.

## Harita
MapLibre Native 11.5, OpenFreeMap vektör karoları, İstanbul ile sınırlı kamera. Katmanlar `MapKit.install` içinde kurulur: trafik, güzergah, duraklar, araçlar. Araç hareketi iki konum örneği arasında yumuşatılır; hız ve yön konum farkından türetilir.

## Yerel kod
`cpp` dizini durak ızgara dizinini, yakın durak ve görünüm sorgularını, trafik segment ızgarasını ve `etaTraffic` işlevini içerir. Durum `std::shared_mutex` ile korunur: sorgular paylaşımlı, başlatma işlevleri tek başına çalışır. 16 KB sayfa hizası için `-Wl,-z,max-page-size=16384` ile bağlanır.

## Arayüz
Material 3, Android 12 ve üzerinde dinamik renk, bunun dışında 20 palet; saf siyah koyu tema seçeneği. Marka logosu kullanılmaz.

## Uygulama güncellemesi (gece indirme)
`AppUpdateJob` her 2 saatte bir çalışır; yalnızca 01:00–06:00 arasında, günde bir kez, ölçümsüz ağda ve pil düşük değilken yeni sürümü indirir. APK, SHA256SUMS ile doğrulanır, paket adı, sürüm ve imza sertifikası denetlenir ve uygulama deposunda (`files/update`) saklanır. Ana sayfada afiş gösterilir; bildirimler açıksa bildirim gönderilir ve bildirime dokunmak kurulumu başlatır. Kurulum her zaman sistem onayı gerektirir.

## Güzergah planlayıcı
`app/src/main/rust/src/router.rs`, RAPTOR algoritmasını kullanır. Ağ, `data/Planner.kt` içinde otobüs ve metrobüs güzergahlarından, raylı sistem istasyonlarından ve GTFS tabanlı minibüs ile vapur hatlarından kurulur. Zaman çizelgesi bulunmayan hatlarda bekleme süresi tahmini sıklığın yarısı olarak alınır. Duraklar arası yürüyüş aktarmaları en fazla 350 m ile sınırlıdır. Her tur bir biniş sayar; yolculuk süresi ve aktarma sayısına göre en iyi seçenekler tutulur. Farklı seçenekler için en iyi yolculuğun hatları ve araç türleri sırayla yasaklanarak yeniden hesaplanır. Alternatifler arasında karşılaştırılan yöntemler: doğrudan hat taraması, durak grafı üzerinde Dijkstra ve zaman genişletilmiş graf; RAPTOR, aktarma sayısını doğal olarak verdiği ve tam çizelge gerektirmediği için seçildi.

## Yön ve güzergâh süzme
`data/Variants.kt`, canlı araçları yön ve güzergâh koduna göre ayırır, ek güzergâhın duraklarını yol geometrisinden seçer ve araç okunu yol doğrultusuna çevirir.

## Ortak bileşenler
`ui/components/Direction.kt` içindeki `DirectionSwitch` tüm hat türlerinde yön seçimini sağlar. `TimetableCard` otobüs ve raylı sistem tarifelerini aynı düzende gösterir. Durak sayfasındaki kalkış listesi `Repo.departureBoard` ile planlı tarifeden üretilir.

## Güncelleme hizmeti
`system/UpdateService` veritabanı ve veri paketi işlerini ayrı yürütür; iki iş aynı anda çalışabilir. Hizmet ön planda kaldığı için uygulamadan çıkıldığında iş sürer.

## Güzergâh çizimi
`data/RouteGeometry.kt`, yol tarifinin her bölümü için çizgi üretir. Otobüs, metrobüs, minibüs ve vapur bölümleri hattın geometrisinden kesilir. Raylı sistem ve yürüme bölümleri `data/WayGraph.kt` ile ray ve yol ağında hesaplanır. Uygun bağlantı bulunamazsa noktalar düz çizgiyle birleştirilir.
