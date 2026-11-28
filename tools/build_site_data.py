#!/usr/bin/env python3
"""Writes the data files used by the website (site/assets/data) from the app's bundled data.

usage: python3 tools/build_site_data.py
"""
import collections, json, zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app/src/main/assets"
OUT = ROOT / "site/assets/data"
OUT.mkdir(parents=True, exist_ok=True)

z = zipfile.ZipFile(ASSETS / "seed.zip")
hat = json.loads(z.read("static/hat.json").decode("utf8"))
durak = json.loads(z.read("static/durak.json").decode("utf8"))
transit = json.loads((ASSETS / "transit.json").read_text(encoding="utf8"))

rows = sorted(([h["SHATKODU"], h["SHATADI"].strip(), round(h["HAT_UZUNLUGU"], 1), round(h["SEFER_SURESI"]), h["TARIFE"]] for h in hat),
              key=lambda r: (int("".join(c for c in r[0] if c.isdigit()) or 10**6), r[0]))
(OUT / "hats.json").write_text(json.dumps(rows, ensure_ascii=False, separators=(",", ":")), encoding="utf8")

modes = collections.Counter(r["m"] for r in transit["routes"])
stats = {"hat": len(hat), "durak": len(durak), "deniz": modes.get("f", 0), "minibus": sum(v for k, v in modes.items() if k != "f")}
(OUT / "stats.json").write_text(json.dumps(stats), encoding="utf8")
print(stats, len(rows), "lines")
