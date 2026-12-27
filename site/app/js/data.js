/* Prebuilt repo data + 12 direct browser APIs + Cloudflare Worker proxy (İETT/İBB) */
import { buildStopGrid } from "./geo.js";

const cache = new Map();

export const PROXY = "https://vardimi-proxy.mmetem55.workers.dev";

export function loadLocalJson(url) {
  if (cache.has(url)) return cache.get(url);
  const p = fetch(url)
    .then((r) => {
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return r.json();
    })
    .catch((err) => {
      cache.delete(url);
      throw err;
    });
  cache.set(url, p);
  return p;
}

export async function fetchJson(url, timeoutMs = 12000) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  const t0 = performance.now();
  try {
    const res = await fetch(url, { signal: ctrl.signal });
    const text = await res.text();
    const ms = Math.round(performance.now() - t0);
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return { data: JSON.parse(text), status: res.status, ms, bytes: text.length };
  } finally {
    clearTimeout(timer);
  }
}

/* Prebuilt repo datasets */
export const loadBus = () => loadLocalJson("data/bus.json");
export const loadTransit = () => loadLocalJson("data/transit.json");
export const loadMeta = () => loadLocalJson("data/meta.json");
export const loadPlaces = () => loadLocalJson("data/places.json").catch(() => []);
export const loadSchedule = (code) => {
  const file = encodeURIComponent(code).replace(/%20/g, "+").replace(/%/g, "_");
  return loadLocalJson(`data/saat/${file}.json`);
};

/* Direct browser APIs (12/12 verified) + Cloudflare Worker proxy endpoints */
export const API = {
  weather: "https://api.open-meteo.com/v1/forecast?latitude=41.01&longitude=28.97&current=temperature_2m,apparent_temperature,relative_humidity_2m,weather_code,wind_speed_10m&timezone=Europe%2FIstanbul",
  tkmLive: "https://tkmservices.ibb.gov.tr/web/api/TrafficData/v1/TrafficIndex_Sc1_Cont",
  tkmAnn: "https://tkmservices.ibb.gov.tr/web/api/IntensityMap/v1/CurrentAnnouncement",
  metroStatus: "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetServiceStatuses",
  metroLines: "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetLines",
  metroStations: "https://api.ibb.gov.tr/MetroIstanbul/api/MetroMobile/V2/GetStations",
  ispark: "https://api.ibb.gov.tr/ispark/Park",
  dams: "https://www.dolulukorani.com/api/v1/provinces/istanbul",
  quakesStatus: "https://api.orhanaydogdu.com.tr/deprem/status",
  quakes: "https://api.orhanaydogdu.com.tr/deprem/?limit=20",
  pharmacy: "https://api.teknikzeka.net/eczane/api.php?islem=nobetci&il=ISTANBUL",
  photon: "https://photon.komoot.io/api/",

  /* Cloudflare Worker CORS Proxy */
  proxyHealth: `${PROXY}/health`,
  aqiStations: `${PROXY}/aqi`,
  tkmHistory: `${PROXY}/traffic-history`,
  ckan: `${PROXY}/ckan?q=iett`,
  iettAnn: `${PROXY}/iett/announcements`,
  iettLive: (hat) => `${PROXY}/iett/live?hat=${encodeURIComponent(hat)}`,
  iettSchedule: (hat) => `${PROXY}/iett/schedule?hat=${encodeURIComponent(hat)}`,
  iettLineStatus: (hat) => `${PROXY}/iett/line-status?hat=${encodeURIComponent(hat)}`,
  iettStationInfo: (dcode) => `${PROXY}/iett/station-info?dcode=${encodeURIComponent(dcode)}`,
};

const liveCache = new Map();
export async function getLive(key, url, ttlMs = 60000) {
  const hit = liveCache.get(key);
  if (hit && Date.now() - hit.at < ttlMs) return hit.val;
  const val = await fetchJson(url);
  liveCache.set(key, { at: Date.now(), val });
  return val;
}

export async function searchPlace(query, limit = 6) {
  const u = `${API.photon}?q=${encodeURIComponent(query)}&limit=${limit}&lat=41.01&lon=28.97`;
  const r = await fetchJson(u, 8000);
  return (r.data && r.data.features) || [];
}

export function getTrafficLive() {
  return getLive("tkmLive", API.tkmLive, 60000);
}

let stopGridPromise = null;
export function getStopGrid() {
  if (stopGridPromise) return stopGridPromise;
  stopGridPromise = loadBus().then((bus) => buildStopGrid(bus.stops)).catch((err) => {
    stopGridPromise = null;
    throw err;
  });
  return stopGridPromise;
}
