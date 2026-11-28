# Sürüm Notları

Biçim: [Keep a Changelog](https://keepachangelog.com). Sürüm numarası her güncellemede artırılır (0.2.x).

## 0.2.6
- Düzeltme: ilk açılışta duraktan geçen hat listesi boş kalabiliyordu (durak-hat indeksi, yükleme bitmeden diske boş yazılıyordu). İndeks artık yalnızca yüklendikten sonra kaydedilir; boş veya eski dosya otomatik yeniden oluşturulur.
- Dayanıklılık (bağımsız kod incelemesine göre): bozuk, kısmi veya hata sayfası yanıtları artık önbelleğe yazılmıyor; bozuk önbellek dosyası tespit edilince silinip bir kez yeniden çekiliyor.
- Eşzamanlılık: yerel (C++) durak/segment verisi okuma-yazma kilidiyle korunuyor; `City`/`Extra` önbellekleri eşzamanlı haritaya, `Shapes` verisi tek anlık görüntüye taşındı; sınır dışı ikili veri çökme yerine boş çizgi döndürüyor.
- Hava durumu ve hava kalitesi önbelleği konuma göre tutuluyor (konum değişince eski bölgenin verisi gösterilmiyor).
- Trafik geometrisi, bölümlerden biri indirilemezse eksik haliyle kaydedilmiyor; güncelleme ve duyuru işleri iptal edildiğinde duruyor (iptal artık yutulmuyor).
- Küçük: tek User-Agent, kopya `.rename` sonuçları denetleniyor, ölü kod ve kesik açıklama temizlendi.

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
