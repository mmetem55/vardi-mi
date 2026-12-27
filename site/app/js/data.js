const jsonCache = new Map();

export function loadLocalJson(url) {
  if (jsonCache.has(url)) return jsonCache.get(url);
  const p = fetch(url)
    .then((r) => {
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return r.json();
    })
    .catch((err) => {
      jsonCache.delete(url);
      throw err;
    });
  jsonCache.set(url, p);
  return p;
}

export async function fetchText(url, opts = {}, timeoutMs = 12000) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  const t0 = performance.now();
  try {
    const res = await fetch(url, { ...opts, signal: ctrl.signal });
    const text = await res.text();
    const ms = Math.round(performance.now() - t0);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return { text, status: res.status, ms, bytes: text.length };
  } finally {
    clearTimeout(timer);
  }
}

export async function fetchJson(url, opts = {}, timeoutMs = 12000) {
  const r = await fetchText(url, opts, timeoutMs);
  return { ...r, data: JSON.parse(r.text) };
}

/* Prebuilt repo data helpers */
export const loadBus = () => loadLocalJson("data/bus.json");
export const loadTransit = () => loadLocalJson("data/transit.json");
export const loadMeta = () => loadLocalJson("data/meta.json");
export const loadSchedule = (code) => {
  const file = encodeURIComponent(code).replace(/%20/g, "+").replace(/%/g, "_");
  return loadLocalJson(`data/saat/${file}.json`);
};

/* Verified endpoints from api.txt (33/33 OK) */
export const API = {
  weather: "https://api.open-meteo.com/v1/forecast?latitude=41.01&longitude=28.97&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&timezone=Europe%2FIstanbul",
  tkmLive: "https://tkmservices.ibb.gov.tr/web/api/TrafficData/v1/TrafficIndex_Sc1_Cont",
  tkmHistory: "https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/28/H",
  tkmAnn: "https://tkmservices.ibb.gov.tr/web/api/IntensityMap/v1/CurrentAnnouncement",
  metroStatus: "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetServiceStatuses",
  ispark: "https://api.ibb.gov.tr/ispark/Park",
  aqiStations: "https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler/GetAQIStations",
  dams: "https://www.dolulukorani.com/api/v1/provinces/istanbul",
  quakes: "https://api.orhanaydogdu.com.tr/deprem/?limit=100",
  quakesStatus: "https://api.orhanaydogdu.com.tr/deprem/status",
  pharmacy: "https://api.teknikzeka.net/eczane/api.php?islem=nobetci&il=ISTANBUL",
  photon: "https://photon.komoot.io/api/",
  iettSoap: "https://api.ibb.gov.tr/iett/",
};

export async function iettSoap(path, method, params = {}) {
  const inner = Object.entries(params)
    .map(([k, v]) => `<${k}>${String(v).replace(/[<>&]/g, "")}</${k}>`)
    .join("");
  const body = `<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><${method} xmlns="http://tempuri.org/">${inner}</${method}></soap:Body></soap:Envelope>`;
  const r = await fetchText(API.iettSoap + path, {
    method: "POST",
    headers: {
      "Content-Type": "text/xml; charset=utf-8",
      SOAPAction: `"http://tempuri.org/${method}"`,
    },
    body,
  });
  const doc = new DOMParser().parseFromString(r.text, "text/xml");
  const node = doc.getElementsByTagName(`${method}Result`)[0];
  if (!node) throw new Error("SOAP yanıtı okunamadı");
  return JSON.parse(node.textContent);
}
