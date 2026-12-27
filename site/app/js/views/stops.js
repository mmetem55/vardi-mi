/* Duraklar & Detay — Search, nearby stops, Photon lookup & passing lines */

import { h, clear, icon, fold, pageHead, backBtn, searchBox, menuRow, isFav, toggleFav, kmBetween, fmtDist, infoNote, emptyState, toast, trackUsage } from "../core.js";
import { loadBus, getStopGrid } from "../data.js";
import { nearestStops, searchStopsFast } from "../geo.js";
import { createMap } from "../map.js";

export function renderStops(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));

  const listBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });
  let busData = null;

  const draw = (raw = "") => {
    clear(listBox);
    if (!busData) { listBox.appendChild(h("div", { class: "loading-row" }, "Duraklar yükleniyor…")); return; }
    const q = fold(raw);
    if (!q) {
      listBox.appendChild(infoNote("Durak adı, ilçe veya 6 haneli durak koduyla arama yapın ya da yakınınızdaki durakları listeleyin."));
      return;
    }
    const grid = window.__vmStopGrid;
    const hits = grid
      ? searchStopsFast(grid, raw, 50).map((it) => [it.code, it.s])
      : Object.entries(busData.stops).filter(([code, s]) => code.includes(q) || fold(s[0]).includes(q) || fold(s[3]).includes(q)).slice(0, 50);
    if (!hits.length) {
      listBox.appendChild(emptyState("stop", "Durak bulunamadı", "Farklı bir durak adı veya kod deneyin."));
      return;
    }
    hits.forEach(([code, s]) => {
      listBox.appendChild(menuRow({
        iconName: "stop",
        tone: "neutral",
        title: s[0],
        sub: `${[s[3], s[4]].filter(Boolean).join(" · ") || "İstanbul"} · Kod ${code}`,
        href: `#/stops/${encodeURIComponent(code)}`,
      }));
    });
  };

  const findNearby = () => {
    if (!navigator.geolocation) { toast("Tarayıcınız konum özelliğini desteklemiyor."); return; }
    if (!busData) { toast("Durak verisi henüz yükleniyor."); return; }
    navigator.geolocation.getCurrentPosition(
      (pos) => {
        const { latitude, longitude } = pos.coords;
        const near = window.__vmStopGrid
          ? nearestStops(window.__vmStopGrid, latitude, longitude, 20, 3.0)
          : Object.entries(busData.stops).map(([code, s]) => ({ code, s, d: kmBetween(latitude, longitude, s[1], s[2]) })).sort((a, b) => a.d - b.d).slice(0, 20);
        clear(listBox);
        listBox.appendChild(h("div", { class: "section-label" }, "Size en yakın duraklar"));
        near.forEach(({ code, s, d }) => {
          listBox.appendChild(menuRow({
            iconName: "stop",
            title: s[0],
            sub: `${fmtDist(d)} · ${s[3] || "İstanbul"} · Kod ${code}`,
            href: `#/stops/${encodeURIComponent(code)}`,
          }));
        });
      },
      () => toast("Konum izni alınamadı."),
      { enableHighAccuracy: true, timeout: 8000 },
    );
  };

  wrap.appendChild(pageHead("Duraklar", "15.000'den fazla İstanbul otobüs durağı.",
    h("button", { class: "btn tonal", type: "button", onclick: findNearby }, icon("locate"), "Yakınımda"),
  ));
  const sbox = searchBox("Durak adı, ilçe veya kod…", "", (v) => draw(v));
  wrap.appendChild(sbox.el);
  wrap.appendChild(listBox);

  Promise.all([loadBus(), getStopGrid()]).then(([d, g]) => { busData = d; window.__vmStopGrid = g; draw(sbox.input.value); }).catch(() => {
    clear(listBox);
    listBox.appendChild(infoNote("Durak verileri yüklenemedi.", "err"));
  });
}

export function renderStopDetail(root, code) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Duraklar", "#/stops"));

  const body = h("div");
  body.appendChild(h("div", { class: "loading-row" }, "Durak bilgileri yükleniyor…"));
  wrap.appendChild(body);
  let mapCtx = null;

  loadBus().then((bus) => {
    clear(body);
    const s = bus.stops[code];
    if (!s) {
      body.appendChild(emptyState("stop", "Durak bulunamadı", `Kod ${code} için kayıtlı durak yok.`));
      return;
    }

    const favBtn = h("button", {
      class: `icon-btn ${isFav("stops", code) ? "active" : ""}`,
      type: "button",
      "aria-label": isFav("stops", code) ? "Favorilerden çıkar" : "Favorilere ekle",
      onclick: () => {
        const added = toggleFav("stops", { id: code, name: s[0] });
        favBtn.classList.toggle("active", added);
        clear(favBtn);
        favBtn.appendChild(icon(added ? "starFill" : "star"));
      },
    }, icon(isFav("stops", code) ? "starFill" : "star"));

    trackUsage("stops", code, s[0]);
    body.appendChild(pageHead(s[0], `${[s[3], s[4]].filter(Boolean).join(" · ") || "İstanbul"} · Kod ${code}`, favBtn));

    const mapEl = h("div", { class: "mini-map" });
    body.appendChild(mapEl);
    mapCtx = createMap(mapEl, { center: [s[1], s[2]], zoom: 16 });
    mapCtx.L.circleMarker([s[1], s[2]], {
      radius: 8, fillColor: "#F2B05E", color: "#000", weight: 2, fillOpacity: 1,
    }).addTo(mapCtx.map).bindPopup(`<strong>${s[0]}</strong>`).openPopup();

    body.appendChild(h("div", { class: "chips", style: { marginTop: "12px" } },
      h("a", { class: "btn tonal", href: `#/map/${s[1]}/${s[2]}/${encodeURIComponent(s[0])}` }, icon("map"), "Büyük haritada aç"),
      h("a", { class: "btn", href: `https://www.openstreetmap.org/directions?to=${s[1]},${s[2]}`, target: "_blank", rel: "noopener" }, icon("ext"), "Yol tarifi"),
    ));

    const passing = [];
    for (const [lCode, rt] of Object.entries(bus.routes)) {
      if ((rt.G || []).includes(code) || (rt.D || []).includes(code)) {
        const info = bus.lines.find((l) => l[0] === lCode);
        passing.push({ code: lCode, name: info ? info[1] : lCode });
      }
    }
    passing.sort((a, b) => a.code.localeCompare(b.code, "tr"));

    body.appendChild(h("div", { class: "section-label" }, `Bu duraktan geçen hatlar (${passing.length})`));
    if (!passing.length) {
      body.appendChild(infoNote("Bu durak için kayıtlı hat bulunamadı."));
    } else {
      const stack = h("div", { class: "card-stack" });
      passing.forEach((l) => {
        stack.appendChild(menuRow({
          badge: l.code,
          title: l.name,
          sub: "Sefer saatleri ve güzergâh",
          href: `#/lines/${encodeURIComponent(l.code)}`,
        }));
      });
      body.appendChild(stack);
    }
  }).catch(() => {
    clear(body);
    body.appendChild(infoNote("Durak verileri yüklenemedi.", "err"));
  });

  return () => { if (mapCtx) mapCtx.destroy(); };
}
