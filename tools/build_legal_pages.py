#!/usr/bin/env python3
"""Generates site/privacy and site/terms (Turkish and English) from the legal texts in the app's string resources.

usage: python3 tools/build_legal_pages.py
"""
import html, os, re
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIL = "mete.menderes34@gmail.com"
src = (ROOT / "site/index.html").read_text(encoding="utf8")
TOKENS = re.search(r":root\{.*?\n\}\n@media \(prefers-color-scheme:dark\).*?\n:root\[data-theme=\"dark\"\]\{.*?\}\n", src, re.S).group(0)

WEB = {
 "tr": ("Web sitesi", "Bu web sitesi çerez kullanmaz ve izleme aracı içermez. Dil, tema ve vurgu rengi tercihleri yalnızca tarayıcınızın yerel depolamasında tutulur. Sayfa; sürüm bilgisi için GitHub’a ve İstanbul’un genel hava durumu için Open-Meteo’ya bağlanır. Bu isteklerde IP adresiniz ilgili hizmete ulaşır, konumunuz gönderilmez."),
 "en": ("Website", "This website uses no cookies and contains no tracking. Language, theme and accent colour choices are kept only in your browser’s local storage. The page contacts GitHub for release information and Open-Meteo for the general Istanbul weather. These requests reveal your IP address to the respective service; your location is not sent."),
}
UI = {"tr": ("Ana sayfa", "English", "Gizlilik", "Kullanım Koşulları"), "en": ("Home", "Türkçe", "Privacy", "Terms")}

def load(values, key):
    s = (ROOT / f"app/src/main/res/{values}/strings.xml").read_text(encoding="utf8")
    t = re.search(rf'<string name="{key}">(.*?)</string>', s, re.S).group(1)
    return html.unescape(t).replace("\\n", "\n")

def body(text, web=None):
    out, first = [], True
    for line in text.split("\n"):
        line = line.strip()
        if not line: continue
        e = html.escape(line.lstrip("# ").strip(), quote=False)
        e = e.replace(MAIL, f'<a href="mailto:{MAIL}">{MAIL}</a>')
        if line.startswith("#"):
            out.append(f"<h1>{e}</h1>" if first else f"<h2>{e}</h2>"); first = False
        else: out.append(f"<p>{e}</p>")
    if web: out.insert(len(out) - 2, f"<h2>{web[0]}</h2>\n<p>{web[1]}</p>")  # before the contact section
    return "\n".join(out)

PAGE = '''<!doctype html>
<html lang="{lang}">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<title>{title} | Vardı mı?</title>
<meta name="description" content="{desc}">
<link rel="canonical" href="https://vardimi.site{path}">
<link rel="alternate" hreflang="tr" href="https://vardimi.site{tr}">
<link rel="alternate" hreflang="en" href="https://vardimi.site{en}">
<link rel="icon" href="/favicon.ico" sizes="48x48">
<link rel="icon" href="/assets/img/icon.svg" type="image/svg+xml">
<link rel="apple-touch-icon" href="/assets/img/apple-touch-icon.png">
<meta name="theme-color" content="#f5f6f3" media="(prefers-color-scheme: light)">
<meta name="theme-color" content="#0e1311" media="(prefers-color-scheme: dark)">
<script>try{{var t=localStorage.getItem("vm-theme");if(t)document.documentElement.setAttribute("data-theme",t);var h=parseInt(localStorage.getItem("vm-hue"),10);if(h)document.documentElement.style.setProperty("--h",h)}}catch(e){{}}</script>
<style>
@font-face{{font-family:"Outfit";font-style:normal;font-weight:600 800;font-display:swap;src:url(/assets/fonts/outfit-latin.woff2) format("woff2");unicode-range:U+0000-00FF,U+0131,U+0152-0153,U+02BB-02BC,U+02C6,U+02DA,U+02DC,U+2000-206F,U+20AC}}
@font-face{{font-family:"Outfit";font-style:normal;font-weight:600 800;font-display:swap;src:url(/assets/fonts/outfit-latin-ext.woff2) format("woff2");unicode-range:U+0100-02BA,U+02BD-02C5,U+02C7-02CC,U+02CE-02D7,U+02DD-02FF,U+1E00-1E9F}}
{tokens}*,*::before,*::after{{box-sizing:border-box}}
body{{margin:0;background:var(--bg);color:var(--ink);font:17px/1.65 var(--font-b);padding-top:env(safe-area-inset-top,0px)}}
a{{color:var(--accent)}}
.wrap{{max-width:760px;margin-inline:auto;padding-left:var(--gut);padding-right:var(--gut-r)}}
header{{border-bottom:1px solid var(--line)}}
header .wrap{{display:flex;align-items:center;justify-content:space-between;min-height:60px;gap:12px;flex-wrap:wrap}}
.brand{{display:flex;align-items:center;gap:10px;text-decoration:none;color:var(--ink);font:800 21px/1 var(--font-d);letter-spacing:-.03em}}
.brand img{{width:34px;height:34px;border-radius:9px}}
nav{{display:flex;gap:16px;font-weight:600;font-size:15px;flex-wrap:wrap}}
nav a{{color:var(--muted);text-decoration:none}}nav a:hover{{color:var(--ink)}}
main{{padding-block:clamp(28px,5vw,56px)}}
h1{{font:800 clamp(30px,5vw,44px)/1.1 var(--font-d);letter-spacing:-.025em;margin:0 0 8px;text-wrap:balance}}
h2{{font:700 22px/1.2 var(--font-d);margin:32px 0 8px}}
p{{margin:0 0 12px}}
footer{{border-top:1px solid var(--line);padding-block:24px calc(24px + env(safe-area-inset-bottom,0px));color:var(--muted);font-size:14px}}
</style>
</head>
<body>
<header><div class="wrap"><a class="brand" href="/"><img src="/assets/img/icon-192.png" alt="" width="34" height="34">Vardı mı?</a><nav><a href="/">{home}</a><a href="{p_self}">{l_priv}</a><a href="{t_self}">{l_terms}</a><a href="{other}" hreflang="{olang}">{olabel}</a></nav></div></header>
<main><div class="wrap">
{body}
</div></main>
<footer><div class="wrap">GNU GPL-3.0-or-later · <a href="https://github.com/mmetem55/vardi-mi" rel="noopener">GitHub</a> · <a href="mailto:{mail}">{mail}</a></div></footer>
</body>
</html>
'''
PATHS = {("privacy", "tr"): "/privacy/", ("privacy", "en"): "/privacy/en/", ("terms", "tr"): "/terms/", ("terms", "en"): "/terms/en/"}
for kind, key in (("privacy", "privacy_text"), ("terms", "terms_text")):
    for lang, values in (("tr", "values"), ("en", "values-en")):
        ol = "en" if lang == "tr" else "tr"; home, olabel, l_priv, l_terms = UI[lang]
        title = {"privacy": {"tr": "Gizlilik Politikası", "en": "Privacy Policy"}, "terms": {"tr": "Kullanım Koşulları", "en": "Terms of Use"}}[kind][lang]
        text = load(values, key)
        page = PAGE.format(lang=lang, title=title, desc=f"{title} - Vardı mı?", path=PATHS[(kind, lang)], tr=PATHS[(kind, "tr")], en=PATHS[(kind, "en")], tokens=TOKENS, home=home,
                           p_self=PATHS[("privacy", lang)], t_self=PATHS[("terms", lang)], l_priv=l_priv, l_terms=l_terms, other=PATHS[(kind, ol)], olang=ol, olabel=olabel,
                           body=body(text, WEB[lang] if kind == "privacy" else None), mail=MAIL)
        d = ROOT / "site" / PATHS[(kind, lang)].strip("/"); d.mkdir(parents=True, exist_ok=True); (d / "index.html").write_text(page, encoding="utf8")
print("ok")
