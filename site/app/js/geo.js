/* Pure JS port of app/src/main/rust/src/geo.rs — O(1) spatial grid index (~1.1 km cells) */

import { fold, kmBetween } from "./core.js";

const CELL = 0.01;
const cellOf = (v) => Math.floor(v / CELL);
const keyOf = (cx, cy) => `${cx}:${cy}`;

export function buildStopGrid(stopsObj) {
  const grid = new Map();
  const list = [];
  for (const [code, s] of Object.entries(stopsObj)) {
    const lat = s[1], lon = s[2];
    if (!Number.isFinite(lat) || !Number.isFinite(lon)) continue;
    const item = { code, s, lat, lon, fName: fold(s[0]), fDist: fold(s[3]) };
    const idx = list.length;
    list.push(item);
    const k = keyOf(cellOf(lat), cellOf(lon));
    let bucket = grid.get(k);
    if (!bucket) { bucket = []; grid.set(k, bucket); }
    bucket.push(idx);
  }
  return { grid, list };
}

export function stopsInBox(index, south, west, north, east, max = 120) {
  if (!index) return [];
  const x0 = cellOf(south), x1 = cellOf(north);
  const y0 = cellOf(west), y1 = cellOf(east);
  const out = [];
  for (let cx = x0; cx <= x1; cx++) {
    for (let cy = y0; cy <= y1; cy++) {
      const bucket = index.grid.get(keyOf(cx, cy));
      if (!bucket) continue;
      for (let i = 0; i < bucket.length; i++) {
        const it = index.list[bucket[i]];
        if (it.lat >= south && it.lat <= north && it.lon >= west && it.lon <= east) {
          out.push(it);
          if (out.length >= max) return out;
        }
      }
    }
  }
  return out;
}

export function nearestStops(index, lat, lon, k = 20, maxKm = 2.0) {
  if (!index) return [];
  const cx0 = cellOf(lat), cy0 = cellOf(lon);
  const maxRing = Math.max(1, Math.ceil(maxKm / 0.9));
  const found = [];
  for (let ring = 0; ring <= maxRing; ring++) {
    for (let dx = -ring; dx <= ring; dx++) {
      for (let dy = -ring; dy <= ring; dy++) {
        if (ring > 0 && Math.abs(dx) !== ring && Math.abs(dy) !== ring) continue;
        const bucket = index.grid.get(keyOf(cx0 + dx, cy0 + dy));
        if (!bucket) continue;
        for (let i = 0; i < bucket.length; i++) {
          const it = index.list[bucket[i]];
          const d = kmBetween(lat, lon, it.lat, it.lon);
          if (d <= maxKm) found.push({ code: it.code, s: it.s, d });
        }
      }
    }
    if (found.length >= k * 2 && ring >= 1) break;
  }
  found.sort((a, b) => a.d - b.d);
  return found.slice(0, k);
}

export function searchStopsFast(index, rawQuery, limit = 40) {
  if (!index) return [];
  const q = fold(rawQuery);
  if (!q) return [];
  const out = [];
  const list = index.list;
  for (let i = 0; i < list.length; i++) {
    const it = list[i];
    if (it.code.includes(q) || it.fName.includes(q) || it.fDist.includes(q)) {
      out.push(it);
      if (out.length >= limit) break;
    }
  }
  return out;
}
