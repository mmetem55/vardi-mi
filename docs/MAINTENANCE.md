# Bakım

## Sürüm

- Her güncellemede `app/build.gradle.kts` içinde `versionName` bir artırılır (0.2.3 → 0.2.4) ve `versionCode` bir yükseltilir (kod hiçbir zaman düşmez).
- `CHANGELOG.md` dosyasına kısa bir madde eklenir.

## Derleme ve imza

```bash
./gradlew assembleRelease
```

Çıktılar `app/build/outputs/apk/release`. Dağıtım için `universal` (tüm ABI) ve `arm64-v8a` dosyaları kullanılır. İmza v1+v2+v3 olmalıdır; `apksigner verify -v --min-sdk-version 21` ile doğrulanır. Sayfa hizası için `zipalign -c -P 16 4` denir.

- `vardimi.jks` ve `keystore.properties` depoya eklenmez. Anahtarı yedekleyin; kaybolursa mevcut kurulumlar güncellenemez.
- Anahtar bilgisi için `keystore.properties.example` dosyasına bakın.

## Veri paketlerini yenileme

Uygulama paketleri kendi güncellese de gömülü kopyalar zamanla eskir; her sürümde şunları yenileyin:

1. `tools/capture_seed.sh` (emülatörde ilk indirme bitince) → `seed.zip`.
2. `tools/build_shapes.py` → `shapes.bin`; `tools/build_transit.py` → `transit.json` (komutlar dosya başlarında).
3. Gömülü tarih damgalarını `data/Updater.kt` içindeki `BUNDLED` tablosunda güncelleyin.

## Kontrol listesi

- Temiz kurulumda ilk açılış: hat araması birkaç saniyede çalışmalı.
- Ana ekranlar: harita, hat, durak, favoriler, ayarlar; Türkçe ve İngilizce.
- Konum izni verilmeden ve verilerek; bildirim izni.
- Release APK'da çökme olmaması (R8 sonrası) ve imza doğrulaması.

## Sık sorunlar

- JDK 25 ile Gradle çalışmaz; JDK 21 kullanın.
- Servis yanıt vermezse önbellekteki son veri gösterilir; ayarlardan "Önbelleği temizle" son çaredir.
- `Native` paket adı değişirse JNI hatası (`UnsatisfiedLinkError`) alınır.

## Yasal

Gizlilik politikası ve kullanım koşulları `res/values*/strings.xml` içindedir (`privacy_text`, `terms_text`). İçerik değişirse `Legal.VERSION` artırılır; kullanıcıdan yeniden onay istenir.
