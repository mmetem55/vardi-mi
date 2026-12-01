# Sürüm Notları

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
