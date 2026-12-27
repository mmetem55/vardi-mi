#!/usr/bin/env python3
"""Writes the web app's data (site/app/data) from the app's bundled data.

usage: python3 tools/build_web_app_data.py
"""
import json, re, zipfile
from pathlib import Path
from urllib.parse import quote_plus, unquote_plus

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"
OUT = ROOT / "site/app/data"
(OUT / "saat").mkdir(parents=True, exist_ok=True)

def dump(path, value):
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

seed = zipfile.ZipFile(ASSETS / "seed.zip")
stops = {}
for s in json.loads(seed.read("static/durak.json")):
    m = re.match(r"POINT \(([\d.]+) ([\d.]+)\)", s.get("KOORDINAT") or "")
    if m:
        stops[str(s["SDURAKKODU"])] = [s["SDURAKADI"].strip(), round(float(m[2]), 5), round(float(m[1]), 5),
                                       s.get("ILCEADI") or "", s.get("SYON") or ""]
routes = {}
for name in seed.namelist():
    if not (name.startswith("routes/") and name.endswith(".txt")):
        continue
    code, dirs = unquote_plus(name[7:-4]), {}
    for line in seed.read(name).decode("utf-8").splitlines():
        p = line.split("\t")
        if len(p) < 6:
            continue
        dirs.setdefault(p[0], []).append(p[1])
        stops.setdefault(p[1], [p[2], round(float(p[3]), 5), round(float(p[4]), 5), p[5], ""])
    routes[code] = dirs
lines = [[h["SHATKODU"], h["SHATADI"].strip(), round(h["HAT_UZUNLUGU"], 1), round(h["SEFER_SURESI"]), h["TARIFE"]]
         for h in json.loads(seed.read("static/hat.json"))]
lines.sort(key=lambda r: (int("".join(c for c in r[0] if c.isdigit()) or 10**6), r[0]))
dump(OUT / "bus.json", {"lines": lines, "stops": stops, "routes": routes})

plans = zipfile.ZipFile(ASSETS / "plans.zip")
date = "%04d-%02d-%02d" % plans.infolist()[0].date_time[:3]
for name in plans.namelist():
    days = {}
    for r in json.loads(plans.read(name)):
        variant = not r.get("SGUZERAH", "").endswith("_D0")
        times = days.setdefault(r["SGUNTIPI"], {}).setdefault(r["SYON"], {})
        times[r["DT"]] = times.get(r["DT"], True) and variant
    packed = {d: {y: [t + ("*" if v else "") for t, v in sorted(ts.items())] for y, ts in ys.items()}
              for d, ys in days.items()}
    dump(OUT / "saat" / (quote_plus(unquote_plus(name[:-5])).replace("%", "_") + ".json"), packed)

transit = json.loads((ASSETS / "transit.json").read_text(encoding="utf-8"))
for route in transit["routes"]:
    for d in route["d"]:
        d.pop("p", None)
dump(OUT / "transit.json", transit)
dump(OUT / "meta.json", {"tarife": date})
print(len(lines), "lines,", len(stops), "stops,", len(plans.namelist()), "timetables, dated", date)
