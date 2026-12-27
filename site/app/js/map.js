import { h } from "./core.js";

const activeMaps = [];

export function clearMaps() {
  while (activeMaps.length) {
    try { activeMaps.pop().remove(); } catch { /* noop */ }
  }
}

export function createMap(points, label, { drawLine = false } = {}) {
  const el = h("div", { class: "map", role: "region", "aria-label": label });
  requestAnimationFrame(() => {
    if (!el.isConnected || !window.L || !points.length) return;
    const isDark =
      document.documentElement.getAttribute("data-theme") === "dark" ||
      (!document.documentElement.getAttribute("data-theme") &&
        matchMedia("(prefers-color-scheme: dark)").matches);
    const tileUrl = isDark
      ? "https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png"
      : "https://tile.openstreetmap.org/{z}/{x}/{y}.png";
    const attribution = isDark
      ? "© OpenStreetMap · © CARTO"
      : "© OpenStreetMap katkıcıları";

    const m = L.map(el, { scrollWheelZoom: false });
    activeMaps.push(m);
    L.tileLayer(tileUrl, { maxZoom: 19, attribution }).addTo(m);

    const coords = points.map((p) => [p[1], p[2]]);
    if (drawLine && coords.length > 1) {
      L.polyline(coords, {
        color: isDark ? "#f2824b" : "#c9420e",
        weight: 3,
        opacity: 0.85,
      }).addTo(m);
    }

    points.forEach((p, idx) => {
      const isEdge = drawLine && (idx === 0 || idx === points.length - 1);
      L.circleMarker([p[1], p[2]], {
        radius: isEdge ? 6 : 4,
        color: isDark ? "#f2824b" : "#c9420e",
        weight: isEdge ? 2.5 : 1.5,
        fillColor: isEdge ? (isDark ? "#f2824b" : "#c9420e") : "#ffffff",
        fillOpacity: 1,
      }).bindTooltip(p[0]).addTo(m);
    });

    m.fitBounds(coords, { padding: [22, 22], maxZoom: 16 });
    el.map = m;
  });
  return el;
}
