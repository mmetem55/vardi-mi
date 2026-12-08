#!/usr/bin/env python3
"""Yol tarifi çizimi için İstanbul yol ve ray ağını üretir: app/src/main/assets/ways.bin

Gerekli: pip install osmium
Kullanım: python3 tools/build_ways.py [çalışma klasörü]   (build_place_index.py ile aynı Türkiye dosyasını kullanır)
Veri ODbL lisanslıdır (© OpenStreetMap katkıcıları).

Biçim: "VWG1", blok sayısı, her blok için (katman, satır, sütun, konum, boy), ardından zlib ile sıkıştırılmış bloklar.
Katman 0 yürünebilir yollar, katman 1 raylar ve teleferikler. Koordinatlar 1e-5 derecedir.
"""
import collections, math, os, struct, sys, tempfile, urllib.request, zlib

import osmium

SOURCE = "https://download.geofabrik.de/europe/turkey-latest.osm.pbf"
WEST, SOUTH, EAST, NORTH = 27.95, 40.78, 29.96, 41.62
LAT0, LON0, DLAT, DLON = 40.0, 27.0, 0.02, 0.025
NO_FOOT = {"motorway", "motorway_link", "construction", "proposed", "raceway", "bus_guideway", "abandoned", "platform", "elevator", "corridor"}
RAIL = {"subway", "tram", "light_rail", "rail", "funicular", "monorail", "narrow_gauge"}
AERIAL = {"gondola", "cable_car", "mixed_lift", "chair_lift"}


def layer_of(tags):
    rail, aerial, road = tags.get("railway"), tags.get("aerialway"), tags.get("highway")
    if rail in RAIL:
        return None if tags.get("service") == "yard" else 1
    if aerial in AERIAL:
        return 1
    if not road or road in NO_FOOT:
        return None
    foot = tags.get("foot")
    if foot in ("no", "private"):
        return None
    if tags.get("access") in ("no", "private") and foot not in ("yes", "designated", "permissive"):
        return None
    if road in ("trunk", "trunk_link") and foot != "yes" and tags.get("sidewalk", "no") in ("no", "none"):
        return None
    return 0


def fetch(work):
    path = os.path.join(work, "turkey.osm.pbf")
    if not os.path.exists(path):
        req = urllib.request.Request(SOURCE, headers={"User-Agent": "transit-client"})
        with urllib.request.urlopen(req, timeout=120) as r, open(path + ".tmp", "wb") as f:
            while chunk := r.read(1 << 20):
                f.write(chunk)
        os.replace(path + ".tmp", path)
    return path


def simplify(pts, keep, eps=3.5):
    """Douglas-Peucker that never drops a junction: the graph is joined on equal coordinates."""
    kx = 83_700 * 1e-5
    ky = 111_000 * 1e-5
    fixed = [i for i in range(len(pts)) if i == 0 or i == len(pts) - 1 or keep[i]]
    out = set(fixed)
    stack = list(zip(fixed, fixed[1:]))
    while stack:
        a, b = stack.pop()
        if b - a < 2:
            continue
        ax, ay = pts[a][1] * kx, pts[a][0] * ky
        bx, by = pts[b][1] * kx, pts[b][0] * ky
        dx, dy = bx - ax, by - ay
        n = dx * dx + dy * dy
        best, far = -1, eps
        for i in range(a + 1, b):
            px, py = pts[i][1] * kx, pts[i][0] * ky
            t = 0 if n == 0 else max(0, min(1, ((px - ax) * dx + (py - ay) * dy) / n))
            d = math.hypot(px - ax - t * dx, py - ay - t * dy)
            if d > far:
                best, far = i, d
        if best >= 0:
            out.add(best)
            stack += [(a, best), (best, b)]
    return [pts[i] for i in sorted(out)]


def varint(out, v):
    v = (v << 1) ^ (v >> 63)
    while v >= 0x80:
        out.append(v & 0x7F | 0x80)
        v >>= 7
    out.append(v)


def main():
    work = sys.argv[1] if len(sys.argv) > 1 else os.path.join(tempfile.gettempdir(), "vardi-places")
    os.makedirs(work, exist_ok=True)
    path = fetch(work)
    fp = osmium.FileProcessor(path).with_locations().with_filter(osmium.filter.KeyFilter("highway", "railway", "aerialway"))
    ways, used = [], collections.Counter()
    for o in fp:
        if not o.is_way():
            continue
        layer = layer_of(o.tags)
        if layer is None:
            continue
        nodes = [(n.ref, round(n.lat * 1e5), round(n.lon * 1e5)) for n in o.nodes if n.location.valid()]
        if len(nodes) < 2 or not any(SOUTH * 1e5 <= la <= NORTH * 1e5 and WEST * 1e5 <= lo <= EAST * 1e5 for _, la, lo in nodes):
            continue
        ways.append((layer, nodes))
        used.update(n[0] for n in nodes)
    print(len(ways), "yol")

    blocks = collections.defaultdict(list)
    for layer, nodes in ways:
        pts = simplify([(la, lo) for _, la, lo in nodes], [used[ref] > 1 for ref, _, _ in nodes])
        # every segment belongs to the cell of its first point; neighbouring pieces share an end point
        piece, cell = [pts[0]], None
        for a, b in zip(pts, pts[1:]):
            c = (int((a[0] / 1e5 - LAT0) / DLAT), int((a[1] / 1e5 - LON0) / DLON))
            if cell is not None and c != cell:
                blocks[(layer, *cell)].append(piece)
                piece = [a]
            cell = c
            piece.append(b)
        blocks[(layer, *cell)].append(piece)

    packed = []
    for key in sorted(blocks):
        out = bytearray()
        varint(out, len(blocks[key]))
        for piece in blocks[key]:
            varint(out, len(piece))
            la = lo = 0
            for a, o in piece:
                varint(out, a - la)
                varint(out, o - lo)
                la, lo = a, o
        packed.append((key, zlib.compress(bytes(out), 9)))
    head = 8 + 13 * len(packed)
    target = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "assets", "ways.bin")
    with open(target, "wb") as f:
        f.write(b"VWG1" + struct.pack(">i", len(packed)))
        at = head
        for (layer, cy, cx), data in packed:
            f.write(struct.pack(">bhhii", layer, cy, cx, at, len(data)))
            at += len(data)
        for _, data in packed:
            f.write(data)
    print(len(packed), "blok,", os.path.getsize(target) // 1024, "KiB")


if __name__ == "__main__":
    main()
