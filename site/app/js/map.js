/* Theme-aware Leaflet map wrapper using OpenStreetMap (no API key required) */

const OSM_URL = "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
const ATTR = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> katkıcıları';

export function createMap(container, { center = [41.015, 28.979], zoom = 12, zoomControl = false } = {}) {
  const L = window.L;
  const map = L.map(container, { center, zoom, zoomControl, preferCanvas: true });
  L.tileLayer(OSM_URL, { attribution: ATTR, maxZoom: 19 }).addTo(map);

  const destroy = () => {
    map.remove();
  };

  return { map, L, destroy };
}

export function drawRouteLine(ctx, coords, { color = "#F2B05E", fit = true } = {}) {
  const { map, L } = ctx;
  const valid = coords.filter((c) => Number.isFinite(c[0]) && Number.isFinite(c[1]));
  if (!valid.length) return null;
  const group = L.layerGroup().addTo(map);
  if (valid.length >= 2) {
    L.polyline(valid, { color, weight: 4.5, opacity: 0.92, lineJoin: "round" }).addTo(group);
  }
  const start = valid[0];
  const end = valid[valid.length - 1];
  L.circleMarker(start, { radius: 6.5, fillColor: "#4ADE80", color: "#000", weight: 2, fillOpacity: 1 }).addTo(group);
  if (valid.length >= 2) {
    L.circleMarker(end, { radius: 6.5, fillColor: color, color: "#000", weight: 2, fillOpacity: 1 }).addTo(group);
  }
  if (fit) {
    map.fitBounds(L.latLngBounds(valid), { padding: [26, 26], maxZoom: 15 });
  }
  return group;
}
