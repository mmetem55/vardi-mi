# Katkı Rehberi

Katkılarınız için teşekkür ederiz. Aşağıdaki kurallar değişikliklerin hızlı incelenmesi içindir.

## Başlamadan önce

- Hata ve öneriler için önce mevcut kayıtlara bakın; yeni kayıtta sürüm, cihaz ve adımları yazın.
- Büyük değişiklikleri (yeni ekran, veri kaynağı, bağımlılık) önce bir kayıt açarak tartışın.

## Geliştirme

1. Depoyu çatallayın, `main` dalından yeni bir dal açın.
2. `./gradlew assembleDebug` ile derleyin; emülatörde veya cihazda ilgili ekranı deneyin.
3. Değişikliği küçük ve tek amaçlı tutun.

## Kod kuralları

- Dil: Kotlin; arayüz Jetpack Compose, Material 3. Yerel kod yalnızca `app/src/main/cpp` altındadır.
- Paket yapısı [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) dosyasındaki gibidir; yeni dosyayı ilgili pakete koyun.
- Yorumlar İngilizce, kısa ve tek satırdır (en fazla iki satır). Büyük dosyalarda `// ---- bölüm ----` ayırıcıları kullanın.
- Kullanıcıya görünen her metin `res/values` (Türkçe) ve `res/values-en` içinde olmalıdır; koda sabit metin yazmayın.
- Yeni genel servis çağrılarında önbellek ve istek sınırına uyun; canlı konum servisi saatte 100 istekle sınırlıdır.
- Kişisel veri toplamayın, üçüncü taraf izleme veya reklam kitaplığı eklemeyin.

## Veri

- Gömülü veri paketleri `tools/` altındaki betiklerle üretilir; elle düzenlemeyin ([docs/DATA.md](docs/DATA.md)).
- Yeni bir açık veri kaynağı eklerken lisansını ve güncelleme sıklığını `docs/API.md` dosyasına yazın.

## Çekme isteği

- Başlık kısa ve açıklayıcı olsun (örnek: `Raylı sistem: yön seçici`).
- Neyin neden değiştiğini ve nasıl denendiğini yazın.
- Sürüm numarasını yalnızca bakımcı artırır ([docs/MAINTENANCE.md](docs/MAINTENANCE.md)).

Katkılar GPL-3.0-or-later lisansı altında kabul edilir.
