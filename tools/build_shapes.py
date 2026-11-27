#!/usr/bin/env python3
"""Builds app/src/main/assets/shapes.bin from the İBB open-data "İETT Hat Güzergahları" GeoJSON.

Source: https://data.ibb.gov.tr/dataset/iett-hat-guzergahlari (İBB Open Data License).
Usage: python3 tools/build_shapes.py routes.geojson [out.bin]

Format (little endian): "VSH1", u32 count, then per route:
  u8 codeLen, code, u16 nameLen, name (UTF-8), u32 lengthMeters, u32 dataLen, data
  data = u32 pointCount, zigzag-varint deltas of (lat,lon) in 1e-6 degrees, starting from 0,0.
"""
import json, re, struct, sys
from shapely.geometry import LineString

TOL = 0.00003  # ~3 m

def varint(n, out):
    n = (n << 1) ^ (n >> 63)
    while n > 0x7F:
        out.append((n & 0x7F) | 0x80); n >>= 7
    out.append(n)

def main(src, dst):
    feats = json.load(open(src))["features"]
    out = bytearray(b"VSH1" + struct.pack("<I", len(feats)))
    total = 0
    for f in feats:
        p = f["properties"]
        ls = LineString(f["geometry"]["coordinates"]).simplify(TOL, preserve_topology=False)
        pts = list(ls.coords)
        data = bytearray(struct.pack("<I", len(pts)))
        la = lo = 0
        for x, y in pts:
            ila, ilo = round(y * 1e6), round(x * 1e6)
            varint(ila - la, data); varint(ilo - lo, data); la, lo = ila, ilo
        total += len(pts)
        code = p["GUZERGAH_KODU"].encode(); name = re.sub(r"\s+", " ", p["GUZERGAH_ADI"]).strip().encode()
        length = int(float(p["UZUNLUK"].replace(",", ".")))
        out += struct.pack("<B", len(code)) + code + struct.pack("<H", len(name)) + name + struct.pack("<II", length, len(data)) + data
    open(dst, "wb").write(out)
    print(len(feats), "routes", total, "points", len(out), "bytes")

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else "app/src/main/assets/shapes.bin")
