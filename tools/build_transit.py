#!/usr/bin/env python3
"""Builds app/src/main/assets/transit.json (minibus, shared taxi and ferry timetables).
Sources: İBB open-data "Public Transport GTFS Data" (agencies 37, 19, 6, 20, 48, 33 and 4 (TCDD: Marmaray)) and "Minibus Lines Data" (line numbers).
Usage: python3 tools/build_transit.py <dir with gtfs_*.csv and mb_lines.geojson> [out.json]
The GTFS CSVs are Windows-1254 encoded. The reader is data/Transit.kt; the on-device builder is data/Updater.kt.
"""
import csv, collections, json, re, sys, os
from shapely.geometry import LineString

SRC = sys.argv[1]; OUT = sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/transit.json"
rd = lambda n: list(csv.DictReader(open(os.path.join(SRC, f"gtfs_{n}.csv"), encoding="cp1254", newline="")))
mins = lambda t: int(t[:2]) * 60 + int(t[3:5])
fold = lambda s: re.sub(r"[^A-Z0-9]", "", s.upper().translate(str.maketrans("İŞÇĞÜÖı", "ISCGUOI")))

AG = {"37": ("b", "Minibüs"), "19": ("b", "Taksi Dolmuş"), "6": ("f", "Şehir Hatları"), "20": ("f", "İDO"), "48": ("f", "Turyol"), "33": ("f", "Dentur Avrasya"), "4": ("r", "TCDD")}
RAIL = {"Marmaray": "B1", "Marmaray1": "B1", "Marmaray2": "B2"}
routes = [r for r in rd("routes") if r["agency_id"] in AG]; rid = {r["route_id"] for r in routes}
trips = [t for t in rd("trips") if t["route_id"] in rid]; tid = {t["trip_id"] for t in trips}
cal = {}
for c in rd("calendar"):
    cal[c["service_id"]] = sum(1 << i for i, d in enumerate(["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]) if c[d] == "1")
st = collections.defaultdict(list)
for s in rd("stop_times"):
    if s["trip_id"] in tid: st[s["trip_id"]].append((int(s["stop_sequence"]), s["stop_id"], mins(s["arrival_time"])))
fr = collections.defaultdict(list)
for f in rd("frequencies"):
    if f["trip_id"] in tid: fr[f["trip_id"]].append([mins(f["start_time"]), mins(f["end_time"]), max(1, round(int(f["headway_secs"]) / 60))])
stops = {s["stop_id"]: s for s in rd("stops")}
shapes = collections.defaultdict(list)
need = {t["shape_id"] for t in trips if t["shape_id"]}
for p in rd("shapes"):
    if p["shape_id"] in need: shapes[p["shape_id"]].append((int(p["shape_pt_sequence"]), float(p["shape_pt_lat"]), float(p["shape_pt_lon"])))

nos = {}
for g in json.load(open(os.path.join(SRC, "mb_lines.geojson")))["features"]:
    nos[fold(g["properties"]["HAT_ADI"])] = g["properties"]["HATNO"]; nos.setdefault(fold(g["properties"]["GUZERGAH"]), g["properties"]["HATNO"])

def poly(pts):
    out = []; la = lo = 0
    for y, x in pts:
        ia, io = round(y * 1e5), round(x * 1e5)
        for v in (ia - la, io - lo):
            v = ~(v << 1) if v < 0 else v << 1
            while v >= 0x20: out.append(chr((0x20 | (v & 0x1F)) + 63)); v >>= 5
            out.append(chr(v + 63))
        la, lo = ia, io
    return "".join(out)

used = set(); outr = []
for r in routes:
    dirs = collections.defaultdict(list)
    for t in trips:
        if t["route_id"] == r["route_id"] and t["trip_id"] in st: dirs[t["direction_id"]].append(t)
    od = []
    for d, ts in sorted(dirs.items()):
        seqs = collections.Counter(tuple(x[1] for x in sorted(st[t["trip_id"]])) for t in ts)
        for best, cnt in seqs.most_common(3):
            if cnt < max(1, seqs.most_common(1)[0][1] * 0.15): continue
            rep = next(t for t in ts if tuple(x[1] for x in sorted(st[t["trip_id"]])) == best)
            rows = sorted(st[rep["trip_id"]]); t0 = rows[0][2]
            svc = collections.defaultdict(list)
            for t in ts:
                if tuple(x[1] for x in sorted(st[t["trip_id"]])) != best: continue
                m = cal.get(t["service_id"], 0)
                if not m: continue
                w = fr.get(t["trip_id"]) or [[sorted(st[t["trip_id"]])[0][2], sorted(st[t["trip_id"]])[0][2], 0]]
                svc[m] += w
            if not svc: continue
            used.update(best)
            pts = sorted(shapes.get(rep["shape_id"], []))
            line = poly([(c[1], c[0]) for c in LineString([(p[2], p[1]) for p in pts]).simplify(0.00004).coords]) if len(pts) > 1 else ""
            od.append({"h": rep["trip_headsign"], "s": list(best), "o": [x[2] - t0 for x in rows], "sv": [[m, w] for m, w in svc.items()], "p": line})
    if od:
        outr.append({"id": r["route_id"], "m": AG[r["agency_id"]][0], "a": AG[r["agency_id"]][1], "n": RAIL.get(r["route_short_name"], r["route_short_name"]), "g": r["route_long_name"], "no": nos.get(fold(r["route_short_name"])) or nos.get(fold(r["route_long_name"])) or "", "d": od})
doc = {"v": 1, "stops": {i: [stops[i]["stop_name"], round(float(stops[i]["stop_lat"]), 5), round(float(stops[i]["stop_lon"]), 5)] for i in used if i in stops}, "routes": outr}
json.dump(doc, open(OUT, "w", encoding="utf-8"), ensure_ascii=False, separators=(",", ":"))
print(len(outr), "routes", len(doc["stops"]), "stops", os.path.getsize(OUT), "bytes")
