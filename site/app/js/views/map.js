/* Harita — Full-bleed theme-aware map matching mobile MapScreen */

import { h, clear, icon, fold, toast, searchBox } from "../core.js";
import { loadBus, API, getLive, searchPlace } from "../data.js";
import { createMap } from "../map.js";

export function renderMapView(root, params = []) {
  const wrap = h("div", { class: "full-map-wrap" });
  const mapEl = h("div", { class: "full-map" });
  wrap.appendChild(mapEl);
  root.appendChild(wrap);

  const initLat = Number(params[0]);
  const initLng = Number(params[1]);
  const initLabel = params[2] || "";
  const hasInit = Number.isFinite(initLat) && Number.isFinite(initLng);

  const ctx = createMap(mapEl, {
    center: hasInit ? [initLat, initLng] : [41.015, 28.979],
    zoom: hasInit ? 15 : 12,
  });
  const { map, L } = ctx;

  if (hasInit) {
    L.circleMarker([initLat, initLng], {
      radius: 8, fillColor: "#F2B05E", color: "#000", weight: 2, fillOpacity: 1,
    }).addTo(map).bindPopup(`<strong>${initLabel || "Seçilen konum"}</strong>`).openPopup();
  }

  const overlay = h("div", { class: "map-top-overlay" });
  const resBox = h("div", { class: "map-search-results", style: { display: "none" } });
  let busData = null;
  let seq = 0;

  const doSearch = async (raw) => {
    const q = fold(raw);
    const id = ++seq;
    if (!q || q.length < 2) {
      resBox.style.display = "none";
      clear(resBox);
      return;
    }
    resBox.style.display = "block";
    clear(resBox);

    if (!busData) busData = await loadBus().catch(() => null);
    if (id !== seq) return;

    const addItem = (iconName, title, sub, onPick) => {
      resBox.appendChild(h("button", {
        class: "menu-row",
        type: "button",
        style: { minHeight: "52px", padding: "9px 12px", borderRadius: "14px", border: "0", background: "transparent" },
        onclick: () => {
          resBox.style.display = "none";
          onPick();
        },
      },
        h("span", { class: "icon-circle neutral", style: { width: "34px", height: "34px" } }, icon(iconName)),
        h("div", { class: "row-body" },
          h("div", { class: "row-title" }, title),
          sub ? h("div", { class: "row-sub" }, sub) : null,
        ),
      ));
    };

    if (busData) {
      Object.entries(busData.stops)
        .filter(([code, s]) => code.includes(q) || fold(s[0]).includes(q))
        .slice(0, 5)
        .forEach(([code, s]) => {
          addItem("stop", s[0], `${s[3] || "İstanbul"} · Kod ${code}`, () => {
            map.setView([s[1], s[2]], 16);
            L.popup().setLatLng([s[1], s[2]])
              .setContent(`<strong>${s[0]}</strong><br><a href="#/stops/${encodeURIComponent(code)}">Durağa git</a>`)
              .openOn(map);
          });
        });
    }

    if (q.length >= 3) {
      try {
        const places = await searchPlace(raw, 4);
        if (id !== seq) return;
        places.forEach((f) => {
          const p = f.properties || {};
          const [lon, lat] = f.geometry?.coordinates || [];
          if (!Number.isFinite(lat)) return;
          const title = p.name || p.street || "Konum";
          const sub = [p.district, p.city].filter(Boolean).join(", ");
          addItem("pin", title, sub, () => {
            map.setView([lat, lon], 15);
            L.popup().setLatLng([lat, lon]).setContent(`<strong>${title}</strong>`).openOn(map);
          });
        });
      } catch {}
    }

    if (!resBox.children.length) {
      resBox.appendChild(h("div", { class: "loading-row" }, "Sonuç bulunamadı."));
    }
  };

  const sbox = searchBox("Haritada durak veya yer ara…", "", (v) => {
    clearTimeout(sbox._t);
    sbox._t = setTimeout(() => doSearch(v), 220);
  });
  overlay.appendChild(sbox.el);
  overlay.appendChild(resBox);
  wrap.appendChild(overlay);

  const layerState = { stops: false, metro: false, parks: false, aqi: false, quakes: false };
  const layerGroups = {
    stops: L.layerGroup().addTo(map),
    parks: L.layerGroup().addTo(map),
    metro: L.layerGroup().addTo(map),
    aqi: L.layerGroup().addTo(map),
    quakes: L.layerGroup().addTo(map),
  };

  const renderStopsInBounds = async () => {
    layerGroups.stops.clearLayers();
    if (!layerState.stops) return;
    if (map.getZoom() < 15) {
      toast("Durakları görmek için haritayı biraz daha yakınlaştırın.");
      return;
    }
    if (!busData) busData = await loadBus().catch(() => null);
    if (!busData) return;
    const b = map.getBounds();
    let count = 0;
    for (const [code, s] of Object.entries(busData.stops)) {
      if (count >= 120) break;
      if (s[1] >= b.getSouth() && s[1] <= b.getNorth() && s[2] >= b.getWest() && s[2] <= b.getEast()) {
        L.circleMarker([s[1], s[2]], {
          radius: 5, fillColor: "#F2B05E", color: "#000", weight: 1.5, fillOpacity: 0.92,
        }).bindPopup(`<strong>${s[0]}</strong><br>Kod ${code}<br><a href="#/stops/${encodeURIComponent(code)}">Saatler ve geçen hatlar</a>`).addTo(layerGroups.stops);
        count++;
      }
    }
  };

  let moveTimer = null;
  map.on("moveend", () => {
    if (!layerState.stops) return;
    clearTimeout(moveTimer);
    moveTimer = setTimeout(renderStopsInBounds, 180);
  });

  const toggleLayer = async (key, btn) => {
    layerState[key] = !layerState[key];
    btn?.classList.toggle("active", layerState[key]);
    if (!layerState[key]) {
      layerGroups[key].clearLayers();
      return;
    }
    if (key === "stops") {
      await renderStopsInBounds();
        } else if (key === "metro") {
      try {
        const { data } = await getLive("metroStations", API.metroStations, 300000);
        layerGroups.metro.clearLayers();
        (data?.Data || []).forEach((st) => {
          const lat = Number(st.DetailInfo?.Latitude), lng = Number(st.DetailInfo?.Longitude);
          if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
          const extras = [];
          if (st.DetailInfo?.Lift) extras.push(`Asansör: ${st.DetailInfo.Lift}`);
          if (st.DetailInfo?.Escolator) extras.push(`Y. Merdiven: ${st.DetailInfo.Escolator}`);
          if (st.DetailInfo?.WC) extras.push("WC");
          if (st.DetailInfo?.BabyRoom) extras.push("Bebek bakım");
          L.circleMarker([lat, lng], {
            radius: 5.5, fillColor: "#4ADE80", color: "#000", weight: 1.5, fillOpacity: 0.92,
          }).bindPopup(`<strong>${st.Description || st.Name}</strong><br>${st.LineName || "Raylı sistem"}${extras.length ? `<br>${extras.join(" · ")}` : ""}`).addTo(layerGroups.metro);
        });
        toast("Metro istasyonları yüklendi.");
      } catch { toast("Metro istasyonlarına erişilemedi."); }
    } else if (key === "parks") {
      try {
        const { data } = await getLive("ispark", API.ispark, 120000);
        layerGroups.parks.clearLayers();
        (Array.isArray(data) ? data : []).slice(0, 180).forEach((p) => {
          const lat = Number(p.lat), lng = Number(p.lng);
          if (!Number.isFinite(lat) || !Number.isFinite(lng)) return;
          const color = p.isOpen ? (p.emptyCapacity > 20 ? "#4ADE80" : "#FBBF24") : "#F87171";
          L.circleMarker([lat, lng], {
            radius: 5.5, fillColor: color, color: "#000", weight: 1.2, fillOpacity: 0.9,
          }).bindPopup(`<strong>${p.parkName}</strong><br>${p.district || ""}<br>Boş: <b>${p.emptyCapacity}</b> / ${p.capacity}`).addTo(layerGroups.parks);
        });
        toast("İSPARK otoparkları yüklendi.");
      } catch { toast("İSPARK verisine erişilemedi."); }
    } else if (key === "aqi") {
      try {
        const { data } = await getLive("aqiStations", API.aqiStations, 300000);
        layerGroups.aqi.clearLayers();
        (Array.isArray(data) ? data : []).forEach((st) => {
          const m = /POINT \(([-\d.]+)\s+([-\d.]+)\)/.exec(st.Location || "");
          if (!m) return;
          const lon = Number(m[1]), lat = Number(m[2]);
          L.circleMarker([lat, lon], {
            radius: 7, fillColor: "#73B7F7", color: "#000", weight: 1.5, fillOpacity: 0.95,
          }).bindPopup(`<strong>${st.Name}</strong><br>${st.Adress || "Hava kalitesi istasyonu"}`).addTo(layerGroups.aqi);
        });
        toast("Hava kalitesi istasyonları yüklendi.");
      } catch { toast("İstasyon verisine erişilemedi."); }
    } else if (key === "quakes") {
      try {
        const { data } = await getLive("quakes", API.quakes, 120000);
        layerGroups.quakes.clearLayers();
        (data?.result || []).forEach((q) => {
          const [lon, lat] = q.geojson?.coordinates || [];
          if (!Number.isFinite(lat)) return;
          const mag = Number(q.mag) || 1;
          L.circleMarker([lat, lon], {
            radius: Math.max(5, mag * 3), fillColor: mag >= 4 ? "#F87171" : "#FBBF24", color: "#000", weight: 1.5, fillOpacity: 0.78,
          }).bindPopup(`<strong>M ${mag.toFixed(1)}</strong> · ${q.title || ""}<br>Derinlik: ${q.depth ?? "—"} km`).addTo(layerGroups.quakes);
        });
        toast("Son depremler yüklendi.");
      } catch { toast("Deprem verisine erişilemedi."); }
    }
  };

  let sheetOpen = false;
  const sheet = h("div", { class: "map-sheet", style: { display: "none" } },
    h("div", { style: { display: "flex", alignItems: "center", justifyContent: "space-between", marginBottom: "10px" } },
      h("strong", { style: { fontSize: "16px" } }, "Harita katmanları"),
      h("button", { class: "icon-btn", type: "button", "aria-label": "Kapat", style: { width: "36px", height: "36px" }, onclick: () => { sheetOpen = false; sheet.style.display = "none"; layersBtn.classList.remove("active"); } }, icon("x")),
    ),
    h("div", { class: "chips" },
      ...[
        ["stops", "Duraklar", "stop"],
        ["metro", "Metro istasyonları", "rail"],
        ["parks", "İSPARK", "park"],
        ["aqi", "Hava kalitesi", "wind"],
        ["quakes", "Depremler", "quake"],
      ].map(([k, label, ic]) => {
        const b = h("button", { class: "chip", type: "button" }, icon(ic), label);
        b.addEventListener("click", () => toggleLayer(k, b));
        return b;
      }),
    ),
  );
  wrap.appendChild(sheet);

  const layersBtn = h("button", {
    class: "map-fab",
    type: "button",
    "aria-label": "Katmanlar",
    onclick: () => {
      sheetOpen = !sheetOpen;
      sheet.style.display = sheetOpen ? "block" : "none";
      layersBtn.classList.toggle("active", sheetOpen);
    },
  }, icon("layers"));

  const locateBtn = h("button", {
    class: "map-fab",
    type: "button",
    "aria-label": "Konumumu bul",
    onclick: () => {
      if (!navigator.geolocation) { toast("Tarayıcınız konum özelliğini desteklemiyor."); return; }
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          const { latitude, longitude } = pos.coords;
          map.setView([latitude, longitude], 15);
          L.circleMarker([latitude, longitude], {
            radius: 8, fillColor: "#3B82F6", color: "#fff", weight: 3, fillOpacity: 1,
          }).addTo(map).bindPopup("Konumunuz").openPopup();
        },
        () => toast("Konum izni alınamadı."),
        { enableHighAccuracy: true, timeout: 8000 },
      );
    },
  }, icon("locate"));

  wrap.appendChild(h("div", { class: "map-fab-col" }, layersBtn, locateBtn));

  return () => ctx.destroy();
}
