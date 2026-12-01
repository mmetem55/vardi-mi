#!/usr/bin/env python3
"""Builds app/src/main/assets/places.json: well-known Istanbul places resolved once through the Photon geocoder (OpenStreetMap data, ODbL).

usage: python3 tools/build_places.py
"""
import json, time, urllib.parse, urllib.request
from pathlib import Path

QUERIES = [
 ("Ayasofya", "landmark"), ("Sultanahmet Camii", "landmark"), ("Topkapı Sarayı", "landmark"), ("Yerebatan Sarnıcı", "landmark"),
 ("Galata Kulesi", "landmark"), ("Kız Kulesi", "landmark"), ("Dolmabahçe Sarayı", "landmark"), ("Kapalıçarşı", "market"),
 ("Mısır Çarşısı", "market"), ("Süleymaniye Camii", "landmark"), ("Rumeli Hisarı", "landmark"), ("Anadolu Hisarı", "landmark"),
 ("Beylerbeyi Sarayı", "landmark"), ("Ortaköy Camii", "landmark"), ("Çamlıca Kulesi", "landmark"), ("Büyük Çamlıca Camii", "landmark"),
 ("Eyüp Sultan Camii", "landmark"), ("Pierre Loti Tepesi", "view"), ("Miniatürk", "museum"), ("İstanbul Modern", "museum"),
 ("Pera Müzesi", "museum"), ("Rahmi M. Koç Müzesi", "museum"), ("İstanbul Arkeoloji Müzeleri", "museum"),
 ("Taksim Meydanı", "square"), ("İstiklal Caddesi", "street"), ("Bağdat Caddesi", "street"), ("Eminönü Meydanı", "square"),
 ("Karaköy İskelesi", "pier"), ("Kadıköy İskelesi", "pier"), ("Üsküdar İskelesi", "pier"), ("Beşiktaş İskelesi", "pier"),
 ("Moda Sahili", "park"), ("Emirgan Korusu", "park"), ("Belgrad Ormanı", "park"), ("Gülhane Parkı", "park"), ("Yıldız Parkı", "park"),
 ("İstanbul Havalimanı", "airport"), ("Sabiha Gökçen Havalimanı", "airport"),
 ("Haydarpaşa Garı", "station"), ("Sirkeci Garı", "station"), ("Yenikapı Aktarma Merkezi", "station"),
 ("Zorlu Center", "mall"), ("İstinye Park", "mall"), ("Mall of Istanbul", "mall"), ("Cevahir AVM", "mall"), ("Kanyon", "mall"),
 ("Atatürk Olimpiyat Stadyumu", "stadium"), ("Beşiktaş Stadyumu", "stadium"), ("Ülker Stadyumu", "stadium"), ("Atatürk Kültür Merkezi", "culture"),
 ("Büyükada", "island"), ("Sultanahmet Meydanı", "square"),
]
BBOX = "28.0,40.7,29.95,41.6"
# geocoder picks a wrong object for these names; coordinates checked by hand
OVERRIDE = {"Kapalıçarşı": (41.0108, 28.9680, "Fatih"), "İstinye Park": (41.1109, 29.0075, "Sarıyer"), "Kadıköy İskelesi": (40.9919, 29.0238, "Kadıköy"), "Ülker Stadyumu": (40.9877, 29.0369, "Kadıköy")}
out = []
for q, kind in QUERIES:
    if q in OVERRIDE:
        a, o, d = OVERRIDE[q]; out.append({"n": q, "k": kind, "a": a, "o": o, "d": d}); continue
    url = "https://photon.komoot.io/api/?" + urllib.parse.urlencode({"q": q, "limit": 1, "bbox": BBOX, "lang": "default"})
    req = urllib.request.Request(url, headers={"User-Agent": "VardiMi-build/0.3 (open-source; tools/build_places.py)"})
    try:
        f = json.load(urllib.request.urlopen(req, timeout=30))["features"][0]
        x, y = f["geometry"]["coordinates"]; p = f["properties"]
        out.append({"n": q, "k": kind, "a": round(y, 5), "o": round(x, 5), "d": p.get("district") or p.get("city") or ""})
        print("ok  ", q, "->", p.get("name"), round(y, 4), round(x, 4))
    except Exception as e:
        print("FAIL", q, e)
    time.sleep(1.1)
Path(__file__).resolve().parent.parent.joinpath("app/src/main/assets/places.json").write_text(json.dumps(out, ensure_ascii=False, separators=(",", ":")), encoding="utf8")
print(len(out), "places")
