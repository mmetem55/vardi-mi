# Web Sitesi

`site/` klasörü, `vardimi.site` adresinde GitHub Pages ile yayımlanan statik sitedir. Derleme adımı yoktur.

## İşleyiş
- Sürüm numarası, tarih, sürüm notları, dosya boyutları ve toplam indirme sayısı GitHub API'sinden okunur; yeni sürümde site değişmez. Android cihazda işlemci mimarisine uygun dosya seçilir, bulunamazsa `universal` kullanılır. API yanıt vermezse düğme `releases/latest` sayfasına yönlendirir.
- Hat rehberi ve sayılar `site/assets/data` altındaki dosyalardan gelir. Uygulama verisi değiştiğinde `python3 tools/build_site_data.py` ile yenilenir.
- Masaüstünde QR kodu, iOS'ta yalnızca Android desteklendiğini belirten bir not gösterilir.
- Dil tarayıcı diline göre seçilir; arama motoru botları ve başsız tarayıcılar için Türkçe kullanılır. Dil, tema (sistem, açık, koyu) ve vurgu rengi tarayıcıda saklanır.
- Sürüm notları `CHANGELOG.md` ve `CHANGELOG.en.md` dosyalarından okunur. Yeni sürümde ikisine de madde eklenir.
- Yazı tipi (Outfit) ve QR kütüphanesi (qrcode-generator, MIT) depodadır. Dış istekler yalnızca GitHub API'sine ve İstanbul hava durumu için Open-Meteo'ya yapılır.

## Yayın
`.github/workflows/site.yml`, `main` dalında `site/` değiştiğinde siteyi yayımlar. Depo ayarlarında Pages kaynağı `GitHub Actions` olmalıdır. Özel alan adı `site/CNAME` dosyasında tanımlıdır; HTTPS GitHub tarafından sağlanır.

## Alan adı kayıtları
| Tür | Ad | Değer |
|---|---|---|
| A | @ | 185.199.108.153, 185.199.109.153, 185.199.110.153, 185.199.111.153 |
| AAAA | @ | 2606:50c0:8000::153, 2606:50c0:8001::153, 2606:50c0:8002::153, 2606:50c0:8003::153 |
| CNAME | www | mmetem55.github.io |

Çakışan park veya yönlendirme kayıtları kaldırılmalıdır. Doğrulama: `dig vardimi.site +short`.

## Yerel çalıştırma
```bash
cd site && python3 -m http.server 8090
```

## Hukuki sayfalar
`site/privacy` ve `site/terms` (Türkçe ve `en/` altında İngilizce) uygulamadaki metinlerden üretilir: `python3 tools/build_legal_pages.py`. Metin `app/src/main/res/values*/strings.xml` içinde değiştirilir.

## Dosyalar
| Yol | İçerik |
|---|---|
| `site/index.html` | Sayfa, stil ve betik |
| `site/assets/img` | Ekran görüntüleri (WebP, 540x1200), simgeler, paylaşım görseli (`og.png`, 1200x630) |
| `site/assets/fonts`, `site/assets/js` | Yazı tipi ve QR kütüphanesi |
| `site/404.html`, `robots.txt`, `sitemap.xml`, `CNAME` | Hata sayfası, arama motoru dosyaları, alan adı |
