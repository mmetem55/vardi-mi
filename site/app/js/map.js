/* Theme-aware Leaflet map wrapper */

const TILES = {
  dark: "https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png",
  light: "https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png",
};

const ATTR = '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> &middot; <a href="https://carto.com/attributions">CARTO</a>';

function currentTheme() {
  return document.documentElement.dataset.theme === "light" ? "light" : "dark";
}

export function createMap(container, { center = [41.015, 28.979], zoom = 12, zoomControl = false } = {}) {
  const L = window.L;
  const map = L.map(container, { center, zoom, zoomControl, preferCanvas: true });
  let tile = L.tileLayer(TILES[currentTheme()], { attribution: ATTR, maxZoom: 19 }).addTo(map);

  const onTheme = () => {
    tile.setUrl(TILES[currentTheme()]);
  };
  window.addEventListener("vm:theme", onTheme);

  const destroy = () => {
    window.removeEventListener("vm:theme", onTheme);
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
    L.polyline(valid, { color, weight: 4, opacity: 0.9, lineJoin: "round" }).addTo(group);
  }
  const start = valid[0];
  const end = valid[valid.length - 1];
  L.circleMarker(start, { radius: 6, fillColor: "#4ADE80", color: "#000", weight: 2, fillOpacity: 1 }).addTo(group);
  if (valid.length >= 2) {
    L.circleMarker(end, { radius: 6, fillColor: color, color: "#000", weight: 2, fillOpacity: 1 }).addTo(group);
  }
  if (fit) {
    map.fitBounds(L.latLngBounds(valid), { padding: [26, 26], maxZoom: 15 });
  }
  return group;
}
