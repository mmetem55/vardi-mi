#!/usr/bin/env python3
"""Builds app/src/main/assets/plans.zip: the planned departure times of every İETT line, shown when the service is down.

Source: GetHat_json and GetPlanlananSeferSaati_json (İETT, İBB Open Data License). Takes a few minutes (3 requests at a time).
After a new build, set BUNDLED_PLANS in data/Repo.kt to the printed value.
Usage: python3 tools/build_plans.py [out.zip]
"""
import concurrent.futures as cf, html, json, re, sys, time, urllib.request, zipfile

BASE = "https://api.ibb.gov.tr/iett/UlasimAnaVeri/"
FIELDS = ("SGUZERAH", "SYON", "SGUNTIPI", "GUZERGAH_ISARETI", "SSERVISTIPI", "DT")


def soap(service, method, params):
    body = "".join(f"<{k}>{html.escape(v, quote=False)}</{k}>" for k, v in params.items())
    xml = ('<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/">'
           f'<soap:Body><{method} xmlns="http://tempuri.org/">{body}</{method}></soap:Body></soap:Envelope>')
    req = urllib.request.Request(BASE + service, data=xml.encode(), headers={
        "Content-Type": "text/xml; charset=utf-8", "SOAPAction": f'"http://tempuri.org/{method}"', "User-Agent": "VardiMi-build"})
    text = urllib.request.urlopen(req, timeout=60).read().decode()
    return json.loads(html.unescape(re.search(f"<{method}Result>(.*)</{method}Result>", text, re.S).group(1)))


def plan(code):
    for attempt in range(4):
        try:
            rows = soap("PlanlananSeferSaati.asmx", "GetPlanlananSeferSaati_json", {"HatKodu": code})
            time.sleep(0.1)
            return code, rows
        except Exception:
            time.sleep(2 * (attempt + 1))
    return code, None


def main(out):
    codes = [h["SHATKODU"] for h in soap("HatDurakGuzergah.asmx", "GetHat_json", {"HatKodu": ""})]
    with cf.ThreadPoolExecutor(3) as pool:
        plans = dict(pool.map(plan, codes))
    failed = [c for c, rows in plans.items() if rows is None]
    if failed:
        sys.exit(f"{len(failed)} lines failed, nothing written: {failed[:10]}")
    stamp = time.gmtime()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for code, rows in plans.items():
            if not rows:
                continue
            slim = [{k: r[k] for k in FIELDS if r.get(k) is not None} for r in rows]
            info = zipfile.ZipInfo(code.replace("/", "_") + ".json", date_time=stamp[:3] + (0, 0, 0))
            info.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(info, json.dumps(slim, ensure_ascii=False, separators=(",", ":")))
    print(len(plans), "lines; BUNDLED_PLANS =", int(time.time()) * 1000)


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/main/assets/plans.zip")
