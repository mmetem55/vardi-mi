#!/usr/bin/env python3
"""İstanbul yer dizinini OpenStreetMap'ten üretir: app/src/main/assets/places_osm.bin

Gerekli: pip install osmium
Kullanım: python3 tools/build_place_index.py [çalışma klasörü]
Geofabrik'in Türkiye dosyası (yaklaşık 650 MB) klasörde yoksa indirilir.
Veri ODbL lisanslıdır (© OpenStreetMap katkıcıları).
"""
import collections, gzip, math, os, struct, sys, tempfile, urllib.request

import osmium

SOURCE = "https://download.geofabrik.de/europe/turkey-latest.osm.pbf"
BOX = (27.9, 40.7, 30.0, 41.7)  # west, south, east, north: a cheap first cut before the district borders
KEYS = ["name", "amenity", "shop", "tourism", "leisure", "historic", "office", "healthcare", "craft", "place",
        "natural", "man_made", "aeroway", "building", "highway", "public_transport", "landuse"]

# The order is the order of the string array "place_types" in res/values*.
TYPES = ["area", "street", "food", "shop", "school", "health", "worship", "public", "finance", "fuel", "parking",
         "hotel", "culture", "sight", "park", "sport", "nature", "building", "transport", "business", "other"]


def kind_of(t):
    a, shop, tourism, leisure = t["amenity"], t["shop"], t["tourism"], t["leisure"]
    if t["place"]:
        return "area"
    if t["aeroway"] or t["public_transport"] or a in ("bus_station", "ferry_terminal", "taxi"):
        return "transport"
    if a in ("restaurant", "cafe", "fast_food", "bar", "pub", "ice_cream", "food_court", "nightclub", "biergarten", "hookah_lounge"):
        return "food"
    if a in ("school", "university", "college", "kindergarten", "driving_school", "language_school", "music_school", "prep_school", "childcare", "research_institute"):
        return "school"
    if a in ("hospital", "clinic", "pharmacy", "doctors", "dentist", "veterinary", "nursing_home") or t["healthcare"]:
        return "health"
    if a == "place_of_worship":
        return "worship"
    if a in ("townhall", "police", "post_office", "courthouse", "fire_station", "community_centre", "social_facility", "social_centre", "embassy", "prison") or t["office"] == "government":
        return "public"
    if a in ("bank", "atm", "bureau_de_change", "money_transfer", "payment_centre"):
        return "finance"
    if a in ("fuel", "charging_station", "car_wash"):
        return "fuel"
    if a == "parking":
        return "parking"
    if tourism in ("hotel", "hostel", "guest_house", "apartment", "motel"):
        return "hotel"
    if a in ("theatre", "cinema", "library", "arts_centre", "events_venue", "conference_centre", "exhibition_centre", "planetarium") or tourism in ("museum", "gallery"):
        return "culture"
    if t["historic"] or tourism:
        return "sight"
    if leisure in ("park", "garden", "playground"):
        return "park"
    if leisure:
        return "sport"
    if t["natural"]:
        return "nature"
    if shop or a == "marketplace":
        return "shop"
    if t["highway"]:
        return "street"
    if t["office"] or t["craft"]:
        return "business"
    if t["building"] or t["man_made"] or t["landuse"]:
        return "building"
    return "other"


def fetch(work):
    path = os.path.join(work, "turkey.osm.pbf")
    if not os.path.exists(path):
        req = urllib.request.Request(SOURCE, headers={"User-Agent": "transit-client"})
        with urllib.request.urlopen(req, timeout=120) as r, open(path + ".tmp", "wb") as f:
            while chunk := r.read(1 << 20):
                f.write(chunk)
        os.replace(path + ".tmp", path)
    return path


def in_box(lon, lat):
    return BOX[0] <= lon <= BOX[2] and BOX[1] <= lat <= BOX[3]


def segments(area):
    out = []
    for outer in area.outer_rings():
        for ring in [outer, *area.inner_rings(outer)]:
            pts = [(n.lon, n.lat) for n in ring]
            out += [(x1, y1, x2, y2) for (x1, y1), (x2, y2) in zip(pts, pts[1:])]
    return out


def bounded(name, segs):
    xs = [s[0] for s in segs]
    ys = [s[1] for s in segs]
    return name, (min(xs), min(ys), max(xs), max(ys)), segs


def districts(path):
    """Borders of the İstanbul districts."""
    province, found = None, []
    for o in osmium.FileProcessor(path).with_areas(osmium.filter.TagFilter(("boundary", "administrative"))):
        if not o.is_area() or o.tags.get("boundary") != "administrative":
            continue
        level = o.tags.get("admin_level")
        if level == "4" and o.tags.get("ISO3166-2") == "TR-34":
            province = bounded("İstanbul", segments(o))
        elif level == "6" and o.tags.get("name"):
            segs = segments(o)
            if segs and in_box(segs[0][0], segs[0][1]):
                found.append(bounded(o.tags["name"], segs))
    if province is None:
        sys.exit("İstanbul sınırı bulunamadı")

    def inside_province(d):
        # a few points of the district: one on the shared border could fall on either side
        pts = d[2][:: max(1, len(d[2]) // 9)]
        cx = sum(p[0] for p in pts) / len(pts)
        cy = sum(p[1] for p in pts) / len(pts)
        return district_of(cy, cx, [province]) != ""

    return [d for d in found if inside_province(d)]


def places(path):
    """Every named object around İstanbul as (name, lat, lon, kind)."""
    rows = []
    fp = osmium.FileProcessor(path).with_areas(osmium.filter.KeyFilter("name")).with_filter(osmium.filter.KeyFilter("name"))
    for o in fp:
        tags = {k: o.tags.get(k, "") for k in KEYS}
        label = " ".join(tags["name"].split())
        if len(label) < 2 or not any(tags[k] for k in KEYS[1:]):
            continue
        if tags["amenity"] in ("toilets", "drinking_water", "bench", "waste_basket", "waste_disposal", "post_box", "recycling", "vending_machine", "telephone"):
            continue
        # stops and platforms come from İETT itself
        if tags["highway"] in ("bus_stop", "platform") or tags["public_transport"] in ("platform", "stop_position", "stop_area"):
            continue
        if o.is_node():
            pts = [(o.location.lon, o.location.lat)] if o.location.valid() else []
        elif o.is_way():
            pts = [(n.lon, n.lat) for n in o.nodes if n.location.valid()]
        elif o.is_area() and not o.from_way():  # closed ways were already taken as ways
            pts = [(n.lon, n.lat) for ring in o.outer_rings() for n in ring]
        else:
            continue
        if not pts:
            continue
        # a street is placed on one of its own points, an outline on its middle
        if tags["highway"]:
            lon, lat = pts[len(pts) // 2]
        else:
            lon = sum(p[0] for p in pts) / len(pts)
            lat = sum(p[1] for p in pts) / len(pts)
        if in_box(lon, lat):
            rows.append((label, lat, lon, kind_of(tags)))
    return rows


def district_of(lat, lon, ds):
    for name, (w, s, e, n), segs in ds:
        if not (w <= lon <= e and s <= lat <= n):
            continue
        inside = False
        for x1, y1, x2, y2 in segs:
            if (y1 > lat) != (y2 > lat) and lon < x1 + (lat - y1) / (y2 - y1) * (x2 - x1):
                inside = not inside
        if inside:
            return name
    return ""


def metres(a, b, c, d):
    return math.hypot((b - d) * 83_700, (a - c) * 111_000)


def tr_lower(s):
    return s.replace("İ", "i").replace("I", "ı").lower()


def main():
    work = sys.argv[1] if len(sys.argv) > 1 else os.path.join(tempfile.gettempdir(), "vardi-places")
    os.makedirs(work, exist_ok=True)
    path = fetch(work)
    ds = districts(path)
    print(len(ds), "ilçe")
    rows = places(path)
    print(len(rows), "adlı nesne")
    # neighbourhood centres, to tell apart places that share a name
    hoods = collections.defaultdict(list)
    for label, lat, lon, kind in rows:
        if kind == "area":
            hoods[(int(lat * 50), int(lon * 50))].append((label, lat, lon))

    def hood_of(lat, lon):
        best, dist = "", 1500.0
        ky, kx = int(lat * 50), int(lon * 50)
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                for label, a, o in hoods.get((ky + dy, kx + dx), ()):
                    m = metres(lat, lon, a, o)
                    if m < dist:
                        best, dist = label, m
        return best

    # one entry per name and type within reach of each other; a street arrives as many separate ways
    seen = collections.defaultdict(list)
    kept = []
    for label, lat, lon, kind in rows:
        key = (tr_lower(label), kind)
        reach = 900 if kind == "street" else 120
        if any(metres(lat, lon, a, o) < reach for a, o in seen[key]):
            if kind == "street":
                seen[key].append((lat, lon))
            continue
        seen[key].append((lat, lon))
        kept.append((label, lat, lon, kind))

    areas = {}
    lines = []
    for label, lat, lon, kind in kept:
        district = district_of(lat, lon, ds)
        if not district:
            continue
        hood = "" if kind == "area" else hood_of(lat, lon)
        area = f"{hood}, {district}" if hood and hood != district else district
        lines.append((label, round(lat * 1e5), round(lon * 1e5), TYPES.index(kind), areas.setdefault(area, len(areas))))
    lines.sort(key=lambda r: tr_lower(r[0]))

    # one block of arrays: the app reads it without creating an object per place
    area_blob = "\n".join(areas).encode()
    names = [r[0][:120] for r in lines]
    name_blob = "".join(names).encode()
    count = len(lines)
    out = b"VPL2" + struct.pack(">ii", len(areas), count) + struct.pack(">i", len(area_blob)) + area_blob
    out += struct.pack(f">{count}i", *[r[1] for r in lines]) + struct.pack(f">{count}i", *[r[2] for r in lines])
    out += bytes(r[3] for r in lines) + struct.pack(f">{count}H", *[r[4] for r in lines])
    out += bytes(len(x.encode("utf-16-le")) // 2 for x in names) + struct.pack(">i", len(name_blob)) + name_blob
    target = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "places_osm.bin")
    with open(target, "wb") as f, gzip.GzipFile(fileobj=f, mode="wb", mtime=0, compresslevel=9) as z:
        z.write(out)
    print(len(lines), "yer,", len(areas), "bölge,", os.path.getsize(target) // 1024, "KiB")
    print(collections.Counter(TYPES[r[3]] for r in lines).most_common())


if __name__ == "__main__":
    main()
