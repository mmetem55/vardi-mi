# Web sitesi (vardimi.site)

`site/` klasörü, GitHub Pages'te `vardimi.site` adresinde yayınlanan statik tanıtım ve indirme sitesidir. Derleme adımı yoktur: HTML, CSS ve JavaScript elle yazılmıştır, yazı tipi (Outfit) ve QR kütüphanesi (qrcode-generator, MIT) depoya gömülüdür, dış istek yalnızca GitHub API'sine yapılır.

## Nasıl çalışır
- İndirme düğmesi `https://api.github.com/repos/mmetem55/vardi-mi/releases/latest` yanıtını okur; son sürümün APK'larını, boyutlarını ve SHA-256 özetlerini gösterir. Android'de işlemci mimarisine (arm64-v8a, armeabi-v7a, x86_64) göre doğru dosyayı seçer, bulamazsa universal'a düşer. Telefonda değilse QR kodu gösterir, iPhone'da yalnızca Android olduğunu söyler.
- API'ye ulaşılamazsa düğme `releases/latest` sayfasına gider. Yeni sürüm yayımlandığında siteyi güncellemeniz gerekmez.
- Türkçe/English, açık/koyu tema (sistemi izler, düğmeyle değişir); tercihler tarayıcıda saklanır.
- Sertifika SHA-256 parmak izi `index.html` içinde sabittir. Anahtar değişirse güncelleyin (`apksigner verify --print-certs`).

## Yayın (bir kez)
1. GitHub deposu > **Settings > Pages > Source: GitHub Actions**.
2. `main` dalına push edin. `.github/workflows/site.yml`, `site/` değiştiğinde siteyi yayınlar.
3. **Settings > Pages > Custom domain:** `vardimi.site` yazın (`site/CNAME` dosyası zaten bunu içerir). DNS doğrulanınca **Enforce HTTPS** kutusunu işaretleyin.

## GoDaddy DNS ayarı
GoDaddy > Alan adlarım > `vardimi.site` > **DNS** bölümünde:

| Tür | Ad | Değer |
|---|---|---|
| A | @ | 185.199.108.153 |
| A | @ | 185.199.109.153 |
| A | @ | 185.199.110.153 |
| A | @ | 185.199.111.153 |
| AAAA | @ | 2606:50c0:8000::153 |
| AAAA | @ | 2606:50c0:8001::153 |
| AAAA | @ | 2606:50c0:8002::153 |
| AAAA | @ | 2606:50c0:8003::153 |
| CNAME | www | mmetem55.github.io |

- Önce `@` için GoDaddy'nin varsayılan "Parked" A kaydını ve varsa "Forwarding/WebsiteBuilder" kaydını silin; aksi halde çakışır.
- Yayılma dakikalar ile bir iki saat sürebilir. Kontrol: `dig vardimi.site +short` dört GitHub IP'sini dönmelidir.
- HTTPS sertifikasını GitHub otomatik üretir (ilk seferde birkaç dakika).

## Yerelde deneme
```bash
cd site && python3 -m http.server 8090   # http://127.0.0.1:8090
```

## Bakım
- Ekran görüntüleri `site/assets/img/*.webp` (540x1200). Yeni sürümde değiştirmek isterseniz aynı boyutta WebP koyun.
- Paylaşım görseli `site/assets/img/og.png` (1200x630).
- `vardimi.com` farklı bir okul servisi uygulamasıdır; ilgisiz olduğu SSS'te belirtilmiştir.
