# Katkı Rehberi

Vardı mı? projesine katkı vermeye hoş geldiniz. Bu belge geliştirme ortamı, sürüm yönetimi, testler ve çekme isteği (PR) sürecini özetler.

## Gereksinimler
- **JDK 21**
- **Android SDK 36** ve **NDK 26.2.11394342**
- **Rust** (`stable` + `cargo-ndk`)
- **Python 3.12+** (yasal sayfalar ve veri betikleri için)

## Tek Kaynaktan Sürüm Yönetimi
Sürüm bilgileri yalnızca kök dizindeki **`version.properties`** dosyasında tutulur:
```properties
versionName=0.3.0
versionCode=13
```
`app/build.gradle.kts` ve `.github/workflows/release.yml` sürümü bu dosyadan okur.

## Testler ve Doğrulama
PR açmadan önce aşağıdaki kontrolleri çalıştırmanız önerilir (`.github/workflows/ci.yml` bunları otomatik doğrular):

```bash
# 1. Rust çekirdeği birim testleri (router.rs vb.)
cargo test --manifest-path app/src/main/rust/Cargo.toml

# 2. Yasal sayfaları strings.xml üzerinden yeniden üret
python3 tools/build_legal_pages.py

# 3. Android XML kaynak doğrulaması
python3 -c 'import xml.etree.ElementTree as ET; [ET.parse(p) for p in ["app/src/main/res/values/strings.xml","app/src/main/res/values-en/strings.xml","app/src/main/res/xml/backup_rules.xml","app/src/main/res/xml/data_extraction_rules.xml"]]'
```

## Çeviri Kuralları
- Kullanıcıya görünen her yeni metin hem `app/src/main/res/values/strings.xml` (TR) hem de `app/src/main/res/values-en/strings.xml` (EN) dosyasına birlikte eklenmelidir.
- Kotlin arayüz dosyalarında doğrudan Türkçe metin sabitlenmemelidir.

## Yedekleme Tutarlılığı
Yeni bir `SharedPreferences` dosyası kullanıcı verisi içeriyorsa aynı anda şu üç yerde birlikte tanımlanmalıdır:
1. `app/src/main/java/com/mmetem55/vardimi/system/Backup.kt` (`VardiBackupAgent`)
2. `app/src/main/res/xml/backup_rules.xml` (Android 6–11)
3. `app/src/main/res/xml/data_extraction_rules.xml` (Android 12+)

## Commit Kuralları
- `Feat:` — yeni özellik
- `Fix:` — hata düzeltmesi
- `Perf:` — performans iyileştirmesi
- `Docs:` — belge, lisans veya yasal metin güncellemesi
- `CI:` — iş akışı ve otomasyon değişiklikleri
- `Test:` — test ekleme veya güncelleme

## Güvenlik ve Reproducible Release
- Gizli anahtar ve parolalar (`keystore.properties`, `*.jks`) kesinlikle depoya eklenmez.
- Release derlemelerinde `isDebuggable = false`, `isJniDebuggable = false`, `useLegacyPackaging = false` (16 KB sayfa hizalaması) ve `dependenciesInfo.includeInApk = false` etkindir.
- Uygulama içi güncelleme (`AppUpdate.kt`), resmî Android `PackageInstaller` oturum API'sini `USER_ACTION_REQUIRED` ile kullanır.
