# Sürüm Notları

## 0.3.1

### İyileştirmeler ve Düzeltmeler
- **Durak ekranı:** Yerel indeks boş olduğunda duraktan geçen hatlar `iett.istanbul` üzerinden canlı JSON (`GetRouteByStation?debug=1`) ile dolduruluyor.
- **Duyurular:** SOAP (`Duyurular.asmx`) birincil kaynak olarak korundu; kesinti halinde otomatik `iett.istanbul` yedeğine geçiliyor. HTML karakter çözümlemesi (`&#252;`, `&#246;`, `&#226;`), boşluk/bağlaç düzeltmesi, duyuru numarası (`#ID`) ve tıklanınca tam metni açan detay penceresi eklendi.
- **Güncelleme akışı:** "Bilinmeyen uygulama yükleme izni" ayarlarından geri dönüldüğünde durumun takılması giderildi (`ON_RESUME` otomatik kontrol + ana sayfa bandında **Yükle** butonu).
- **Veri Kaynakları ekranı:** 26 canlı uç nokta test edilebilir hale getirildi (`GetRouteByStation`, `GetStationInfo` ETA testi, sayfalı duyuru POST, Metro istasyonları ve anlık TKM trafik endeksi dahil).
- **Araçlar:** `tools/build_plans.py`, 2026 İBB GTFS paketindeki kesiksiz `stop_times.zip` dosyasını ve hibrit Türkçe karakter onarımını kullanacak şekilde güncellendi.
- **Sürümleme:** `release.yml` artık mevcut küratörlü `CHANGELOG.md` bölümünü korur ve `CHANGELOG.en.md` dosyasını da birlikte günceller.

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
