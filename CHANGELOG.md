# Sürüm Notları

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
