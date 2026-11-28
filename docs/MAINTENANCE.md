# Bakım

## Sürüm
- Her güncellemede `app/build.gradle.kts` içinde `versionName` artırılır, `versionCode` bir yükseltilir. `versionCode` hiçbir zaman düşürülmez.
- `CHANGELOG.md` dosyasına kısa bir madde eklenir.

## Derleme ve imza
```bash
./gradlew assembleRelease
```
Çıktılar `app/build/outputs/apk/release` altındadır. Dağıtım için ABI başına dosyalar ile `universal` dosyası kullanılır. İmza v1, v2 ve v3 şemalarını içermelidir:

```bash
apksigner sign --ks vardimi.jks --min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --out <çıktı>.apk <girdi>.apk
apksigner verify -v --min-sdk-version 21 <dosya>.apk
zipalign -c -P 16 4 <dosya>.apk
```
- `vardimi.jks` ve `keystore.properties` depoya eklenmez. Anahtar yedeklenmelidir; kaybolursa mevcut kurulumlar güncellenemez.
- Örnek yapılandırma `keystore.properties.example` dosyasındadır.
- Yayımlanan dosyaların SHA-256 özetleri `SHA256SUMS` adıyla sürüme eklenir. Uygulama içi güncelleme bu dosya olmadan kurulum yapmaz.
- APK adları `VardiMi-<sürüm>-<abi>.apk` biçimindedir; güncelleyici cihazın ABI listesine göre dosya seçer, bulamazsa `universal` kullanır.

## Veri paketlerini yenileme
Paketler uygulama içinde kendini güncellese de gömülü kopyalar zamanla eskir. Her sürümde:
1. `tools/capture_seed.sh` emülatörde ilk indirme bittikten sonra çalıştırılır; çıktı `seed.zip` olur.
2. `tools/build_shapes.py` `shapes.bin`, `tools/build_transit.py` `transit.json` üretir. Komutlar dosya başlarındadır.
3. Gömülü tarih damgaları `data/Updater.kt` içindeki `BUNDLED` tablosunda güncellenir.

## Kontrol listesi
- Temiz kurulumda hat araması birkaç saniye içinde çalışır; durak sayfasında hat listesi dolar.
- Ana ekranlar denenir: harita, hat, durak, favoriler, ayarlar; Türkçe ve İngilizce.
- Konum ve bildirim izni verilmiş ve verilmemiş durumlar denenir.
- Release APK'da çökme olmadığı ve imzanın doğrulandığı kontrol edilir.

## Bilinen durumlar
- Gradle JDK 25 ile çalışmaz; JDK 21 kullanılır.
- Servis yanıt vermezse önbellekteki son veri gösterilir. Ayarlar'daki "Önbelleği temizle" son çaredir.
- `Native` paket adı değişirse `UnsatisfiedLinkError` alınır.

## Yasal metinler
Gizlilik politikası ve kullanım koşulları `res/values*/strings.xml` içindedir: `privacy_text`, `terms_text`. İçerik değişirse `Legal.VERSION` artırılır ve kullanıcıdan yeniden onay istenir.
