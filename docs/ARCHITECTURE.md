# Mimari

Uygulama tek modüllü bir Android projesidir (`app`). Sunucu yoktur; tüm veri cihazdan İBB/İETT servislerine doğrudan istek atılarak alınır ve önbelleğe yazılır.

## Paketler (`com.mmetem55.vardimi`)

| Paket | Sorumluluk |
|---|---|
| (kök) | `MainActivity`, `VardiApp`, `Native` (JNI köprüsü) |
| `data` | Servis istemcileri ve depolar: `Repo` (hat, durak, canlı konum, tahmini varış), `Traffic`, `Shapes`, `Transit`, `Extra`, `City`, `Updater`, `Seed` |
| `system` | `Lang` (dil), `CrashLog`, `Notifier` ve `AnnouncementJob`, `Backup` ve yedek ajanı, `UpdateJob` |
| `ui` | `App` (gezinme, sekmeler) |
| `ui.screens` | Tüm ekranlar (ana sayfa, hat, durak, minibüs/deniz, raylı sistem, ayarlar …) |
| `ui.components` | Ortak bileşenler (satır, düğme, segment, `ListPage`) |
| `ui.map` | MapLibre katmanları, `MapScreen`, `MiniMap`, konum |
| `ui.theme` | Material 3 teması, palet üretimi |

`Native` sınıfı JNI adlarına bağlıdır; paketini değiştirirseniz `cpp/vardi.cpp` içindeki `Java_...` adlarını da değiştirin.

## Veri akışı

1. **İlk açılış:** `Seed` gömülü `seed.zip` dosyasını (hat/durak listesi, güzergah dosyaları) uygulama verisine açar; ağ beklenmez.
2. **Çalışma:** `Repo` verileri bellekte tutar; ekranlar `StateFlow` ile izler. Statik veri haftada bir, değişince yenilenir.
3. **Canlı konum:** yalnızca ekran açılınca veya yenile düğmesine basılınca istek atılır; `RateLimiter` saatte 94 istekle durur ve sayacı kalıcı tutar.
4. **Tahmini varış:** aracın güzergahtaki yeri ve İBB trafik hızlarıyla `Native.etaTraffic` (C++) hesaplar.
5. **Haftalık güncelleme:** `Updater` (Wi-Fi, veri tasarrufu kapalı, düşük öncelik) değişen veri paketlerini yeniden üretir ([DATA.md](DATA.md)).

## Önbellek ve ağ

- `DiskCache`: dosya tabanlı, TTL'li; `Net` mobil veride TTL'leri üç katına çıkarır ve büyük indirmeleri Wi-Fi'ye bırakır.
- Büyük paketler (güzergah geometrisi, trafik yolları, minibüs tarifeleri) APK'da gömülüdür; cihaz kopyası `filesDir` altında üstüne yazar.

## Harita

MapLibre Native 11.5, OpenFreeMap vektör karoları, İstanbul sınırlı kamera. Katmanlar `MapKit.install` içinde kurulur: trafik, güzergah, duraklar, araçlar, "temiz harita" noktaları. Otobüs animasyonu iki örnek arası yumuşak geçiştir; hız ve yön konum farkından türetilir.

## Yerel kod (`cpp`)

Durak ızgara dizini, yakın durak ve görünüm sorguları, trafik segmentleri ızgarası ve `etaTraffic`. 16 KB sayfa hizası için `-Wl,-z,max-page-size=16384` ile bağlanır.

## Arayüz ilkeleri

Material 3, dinamik renk (Android 12+) veya 20 palet, saf siyah koyu tema seçeneği, tonal kartlar, kompakt satırlar. Marka logosu kullanılmaz; harita rozetleri temaya göre çizilir.
