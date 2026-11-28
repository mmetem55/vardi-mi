# Katkı Rehberi

## Kayıtlar
- Hata ve öneriler için önce mevcut kayıtlar incelenir. Yeni kayıtta sürüm, cihaz ve yeniden üretme adımları belirtilir.
- Yeni ekran, veri kaynağı veya bağımlılık gibi büyük değişiklikler önce bir kayıtta tartışılır.

## Geliştirme
1. Depo çatallanır ve `main` dalından yeni bir dal açılır.
2. `./gradlew assembleDebug` ile derlenir; ilgili ekran emülatörde veya cihazda denenir.
3. Değişiklik küçük ve tek amaçlı tutulur.

## Kod kuralları
- Dil Kotlin; arayüz Jetpack Compose ve Material 3. Yerel kod yalnızca `app/src/main/cpp` altındadır.
- Paket yapısı [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) belgesindeki gibidir; yeni dosya ilgili pakete eklenir.
- Yorumlar İngilizce, kısa ve en fazla iki satırdır. Büyük dosyalarda `// ---- bölüm ----` ayırıcısı kullanılır.
- Kullanıcıya görünen her metin `res/values` ve `res/values-en` içinde tanımlanır; koda sabit metin yazılmaz.
- Yeni servis çağrıları önbelleğe ve istek sınırlarına uyar. Canlı konum servisi saatte 100 istekle sınırlıdır.
- Kişisel veri toplanmaz; üçüncü taraf izleme veya reklam kitaplığı eklenmez.

## Veri
- Gömülü veri paketleri `tools/` altındaki betiklerle üretilir ve elle düzenlenmez, bkz. [docs/DATA.md](docs/DATA.md).
- Yeni bir veri kaynağının lisansı ve güncelleme sıklığı [docs/API.md](docs/API.md) belgesine eklenir.

## Çekme isteği
- Başlık kısa ve açıklayıcıdır, örneğin `Raylı sistem: yön seçici`.
- Açıklamada değişikliğin nedeni ve nasıl denendiği yazılır.
- Sürüm numarasını yalnızca bakımcı artırır, bkz. [docs/MAINTENANCE.md](docs/MAINTENANCE.md).

Katkılar GPL-3.0-or-later lisansı altında kabul edilir.
