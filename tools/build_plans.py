#!/usr/bin/env python3
"""Builds app/src/main/assets/plans.zip: planned departure times of every İETT line.

Sources:
  --source gtfs (default): data.ibb.gov.tr iett-gtfs-verisi (uses stop_times.zip, NEVER truncated stop_times.csv!)
  --source soap: legacy api.ibb.gov.tr/iett SOAP (GetHat_json + GetPlanlananSeferSaati_json)

Usage:
  python3 tools/build_plans.py [out.zip] [--source gtfs|soap]
"""
import argparse, concurrent.futures as cf, csv, html, io, json, re, sys, time, urllib.request, zipfile

BASE = "https://api.ibb.gov.tr/iett/UlasimAnaVeri/"
CKAN_GTFS = "https://data.ibb.gov.tr/api/3/action/package_show?id=iett-gtfs-verisi"
FIELDS = ("SGUZERAH", "SYON", "SGUNTIPI", "GUZERGAH_ISARETI", "SSERVISTIPI", "DT")
SERVICE_DAY = {"0": "I", "6": "C", "7": "P", "WEEKDAYS": "I", "SATURDAY": "C", "SUNDAY": "P"}


def fix_mojibake(s: str) -> str:
    """Repairs İBB GTFS hybrid latin-1/cp1252 UTF-8 mojibake (100% clean Turkish)."""
    if not s:
        return s
    b = bytearray()
    for ch in s:
        o = ord(ch)
        if o <= 0xFF:
            b.append(o)
        else:
            try:
                b.extend(ch.encode("cp1252"))
            except UnicodeEncodeError:
                return s
    try:
        return b.decode("utf-8")
    except UnicodeDecodeError:
        return s


def norm_time(t: str) -> str | None:
    """Normalizes GTFS HH:MM:SS (including 24:xx:xx+) to HH:MM."""
    p = (t or "").strip().split(":")
    if len(p) < 2:
        return None
    try:
        hh = int(p[0]) % 24
        mm = int(p[1])
    except ValueError:
        return None
    return f"{hh:02d}:{mm:02d}"


def fetch(url: str, timeout: int = 120) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "VardiMi-build/0.3.1"})
    return urllib.request.urlopen(req, timeout=timeout).read()


def build_from_gtfs(out: str) -> None:
    meta = json.loads(fetch(CKAN_GTFS, 30).decode("utf-8"))
    resources = {r["name"].lower(): r["url"] for r in meta["result"]["resources"]}

    def res_url(*keys):
        for k in keys:
            for name, url in resources.items():
                if k in name:
                    return url
        sys.exit(f"Missing GTFS resource matching {keys} in {sorted(resources)}")

    routes_raw = fetch(res_url("routes.csv", "routes")).decode("utf-8", "replace")
    trips_raw = fetch(res_url("trips.csv", "trips")).decode("utf-8", "replace")
    stop_times_zip = fetch(res_url("stop_times.zip"), 300)

    route_info = {}
    for row in csv.DictReader(io.StringIO(routes_raw), delimiter=";"):
        rid = (row.get("route_id") or "").strip()
        short = fix_mojibake((row.get("route_short_name") or "").strip())
        rcode = fix_mojibake((row.get("route_code") or "").strip())
        if rid and short:
            yon = "D" if "_D_" in rcode else "G"
            route_info[rid] = (short, rcode or f"{short}_{yon}_D0", yon)

    trip_info = {}
    for row in csv.DictReader(io.StringIO(trips_raw), delimiter=";"):
        tid = (row.get("trip_id") or "").strip()
        rid = (row.get("route_id") or "").strip()
        sid = (row.get("service_id") or "").strip()
        day = SERVICE_DAY.get(sid)
        info = route_info.get(rid)
        if tid and day and info:
            short, rcode, yon = info
            dir_id = (row.get("direction_id") or "").strip()
            if dir_id == "1":
                yon = "D"
            elif dir_id == "0":
                yon = "G"
            trip_info[tid] = (short, rcode, yon, day)

    plans = {}
    with zipfile.ZipFile(io.BytesIO(stop_times_zip)) as zf:
        txt_name = next(n for n in zf.namelist() if n.endswith(".txt") or n.endswith(".csv"))
        with zf.open(txt_name) as fp:
            reader = csv.DictReader(io.TextIOWrapper(fp, encoding="utf-8", errors="replace"), delimiter=",")
            for row in reader:
                if (row.get("stop_sequence") or "").strip() != "1":
                    continue
                info = trip_info.get((row.get("trip_id") or "").strip())
                if not info:
                    continue
                dt = norm_time(row.get("departure_time") or row.get("arrival_time") or "")
                if not dt:
                    continue
                short, rcode, yon, day = info
                plans.setdefault(short, []).append({
                    "SGUZERAH": rcode,
                    "SYON": yon,
                    "SGUNTIPI": day,
                    "GUZERGAH_ISARETI": "",
                    "SSERVISTIPI": "",
                    "DT": dt,
                })

    write_plans_zip(out, plans)


def soap(service, method, params):
    body = "".join(f"<{k}>{html.escape(v, quote=False)}</{k}>" for k, v in params.items())
    xml = ('<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">'
           f'<soap:Body><{method} xmlns="http://tempuri.org/">{body}</{method}></soap:Body></soap:Envelope>')
    req = urllib.request.Request(BASE + service, data=xml.encode(), headers={
        "Content-Type": "text/xml; charset=utf-8", "SOAPAction": f'"http://tempuri.org/{method}"', "User-Agent": "VardiMi-build/0.3.1"})
    text = urllib.request.urlopen(req, timeout=60).read().decode()
    return json.loads(html.unescape(re.search(f"<{method}Result>(.*)</{method}Result>", text, re.S).group(1)))


def plan_soap(code):
    for attempt in range(4):
        try:
            rows = soap("PlanlananSeferSaati.asmx", "GetPlanlananSeferSaati_json", {"HatKodu": code})
            time.sleep(0.1)
            return code, rows
        except Exception:
            time.sleep(2 * (attempt + 1))
    return code, None


def build_from_soap(out: str) -> None:
    codes = [h["SHATKODU"] for h in soap("HatDurakGuzergah.asmx", "GetHat_json", {"HatKodu": ""})]
    with cf.ThreadPoolExecutor(3) as pool:
        plans = dict(pool.map(plan_soap, codes))
    failed = [c for c, rows in plans.items() if rows is None]
    if failed:
        sys.exit(f"{len(failed)} lines failed, nothing written: {failed[:10]}")
    write_plans_zip(out, plans)


def write_plans_zip(out: str, plans: dict) -> None:
    stamp = time.gmtime()
    count = 0
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for code in sorted(plans):
            rows = plans[code]
            if not rows:
                continue
            compact = [{k: r.get(k, "") for k in FIELDS} for r in rows]
            info = zipfile.ZipInfo(code.replace("/", "_") + ".json", stamp[:6])
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, json.dumps(compact, ensure_ascii=False, separators=(",", ":")))
            count += 1
    print(f"Wrote {out}: {count} lines, BUNDLED_PLANS = {int(time.time() * 1000)}L")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("out", nargs="?", default="app/src/main/assets/plans.zip")
    ap.add_argument("--source", choices=("gtfs", "soap"), default="gtfs")
    args = ap.parse_args()
    if args.source == "gtfs":
        build_from_gtfs(args.out)
    else:
        build_from_soap(args.out)


if __name__ == "__main__":
    main()
