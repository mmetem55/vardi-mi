/* İETT Hatları & Detay — Prebuilt schedules, real shapes.bin road line & live vehicles via Worker */

import { h, clear, icon, fold, pageHead, backBtn, searchBox, menuRow, isFav, toggleFav, istanbulNow, infoNote, emptyState, trackUsage } from "../core.js";
import { loadBus, loadSchedule, loadMeta, API, fetchJson } from "../data.js";
import { createMap, drawRouteLine } from "../map.js";
import { loadShapes, pickVariant, decodeVariant } from "../shapes.js";

export function renderLines(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("İETT Hatları", "Hat kodu veya güzergâh adıyla arayın."));

  const listBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });
  let busData = null;

  const draw = (raw = "") => {
    clear(listBox);
    if (!busData) { listBox.appendChild(h("div", { class: "loading-row" }, "Hatlar yükleniyor…")); return; }
    const q = fold(raw);
    const items = q
      ? busData.lines.filter((l) => fold(l[0]).includes(q) || fold(l[1]).includes(q)).slice(0, 60)
      : busData.lines.slice(0, 40);
    if (!items.length) {
      listBox.appendChild(emptyState("bus", "Hat bulunamadı", "Farklı bir hat kodu veya semt adı deneyin."));
      return;
    }
    items.forEach((l) => {
      listBox.appendChild(menuRow({
        badge: l[0],
        title: l[1],
        sub: [l[2] ? `${String(l[2]).replace(".", ",")} km` : "", l[3] ? `${l[3]} dk` : "", l[4] || ""].filter(Boolean).join(" · "),
        href: `#/lines/${encodeURIComponent(l[0])}`,
      }));
    });
  };

  const sbox = searchBox("Hat ara (ör. 15F, 500T, Kadıköy)…", "", (v) => draw(v));
  wrap.appendChild(sbox.el);
  wrap.appendChild(listBox);

  loadBus().then((d) => { busData = d; draw(sbox.input.value); }).catch(() => {
    clear(listBox);
    listBox.appendChild(infoNote("Hat verileri yüklenemedi. Sayfayı yenilemeyi deneyin.", "err"));
  });
}

export function renderLineDetail(root, code) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Hatlar", "#/lines"));

  const body = h("div");
  body.appendChild(h("div", { class: "loading-row" }, "Hat bilgileri yükleniyor…"));
  wrap.appendChild(body);

  let mapCtx = null;
  let liveTimer = null;
  let disposed = false;

  Promise.all([loadBus(), loadSchedule(code).catch(() => null), loadMeta().catch(() => null)]).then(([bus, sched, meta]) => {
    if (disposed) return;
    clear(body);
    const info = bus.lines.find((l) => l[0] === code) || [code, code, "", "", ""];
    const rt = bus.routes[code] || {};
    const dirs = ["G", "D"].filter((k) => (rt[k]?.length || 0) > 0 || (sched?.[istanbulNow().dayKey]?.[k]?.length || 0) > 0);
    let dir = dirs[0] || "G";
    const now = istanbulNow();
    let day = now.dayKey;

    const favBtn = h("button", {
      class: `icon-btn ${isFav("lines", code) ? "active" : ""}`,
      type: "button",
      "aria-label": isFav("lines", code) ? "Favorilerden çıkar" : "Favorilere ekle",
      onclick: () => {
        const added = toggleFav("lines", { id: code, name: info[1] });
        favBtn.classList.toggle("active", added);
        clear(favBtn);
        favBtn.appendChild(icon(added ? "starFill" : "star"));
      },
    }, icon(isFav("lines", code) ? "starFill" : "star"));

    trackUsage("lines", code, info[1]);
    body.appendChild(pageHead(info[0], info[1], favBtn));

    const livePill = h("span", { class: "pill" }, "Canlı araçlar yükleniyor…");
    const refreshLiveBtn = h("button", {
      class: "chip",
      type: "button",
      onclick: () => fetchLiveVehicles(),
    }, icon("refresh"), "Yenile");

    const metaParts = [
      info[2] ? `${String(info[2]).replace(".", ",")} km` : "",
      info[3] ? `Yaklaşık ${info[3]} dk` : "",
      info[4] || "",
      meta?.tarife ? `Tarife: ${meta.tarife}` : "",
    ].filter(Boolean);

    body.appendChild(h("div", { class: "chips", style: { marginBottom: "12px", alignItems: "center" } },
      livePill,
      refreshLiveBtn,
      metaParts.map((t) => h("span", { class: "pill" }, t)),
    ));

    const mapEl = h("div", { class: "mini-map", style: { height: "300px" } });
    body.appendChild(mapEl);
    mapCtx = createMap(mapEl, { zoom: 12 });
    let lineLayer = null;
    const busLayer = mapCtx.L.layerGroup().addTo(mapCtx.map);
    let shapesReady = false;

    const drawMap = () => {
      if (lineLayer) mapCtx.map.removeLayer(lineLayer);
      let coords = [];
      if (shapesReady) {
        const v = pickVariant(code, dir);
        if (v) coords = decodeVariant(v);
      }
      if (coords.length < 2) {
        const stops = (rt[dir] || []).map((id) => bus.stops[id]).filter(Boolean);
        coords = stops.map((s) => [s[1], s[2]]);
      }
      if (coords.length) lineLayer = drawRouteLine(mapCtx, coords, { color: "#F2B05E" });
    };
    loadShapes().then(() => { if (!disposed) { shapesReady = true; drawMap(); } }).catch(() => {});

    const fetchLiveVehicles = async () => {
      if (disposed) return;
      try {
        const { data } = await fetchJson(API.iettLive(code), 10000);
        if (disposed) return;
        const arr = Array.isArray(data) ? data : [];
        busLayer.clearLayers();
        let plotted = 0;
        arr.forEach((v) => {
          const lat = Number(v.enlem);
          const lon = Number(v.boylam);
          if (!Number.isFinite(lat) || !Number.isFinite(lon)) return;
          plotted++;
          const door = v.kapino || "";
          const routeName = v.guzergahkodu || v.yon || "";
          const ts = v.son_konum_zamani || "";
          mapCtx.L.circleMarker([lat, lon], {
            radius: 7.5,
            fillColor: "#3B82F6",
            color: "#FFFFFF",
            weight: 2.2,
            fillOpacity: 1,
          }).bindPopup(`<strong>${code}</strong>${door ? ` · Kapı ${door}` : ""}${routeName ? `<br>${routeName}` : ""}${ts ? `<br><small>${ts}</small>` : ""}`).addTo(busLayer);
        });
        if (plotted > 0) {
          livePill.className = "pill ok";
          livePill.textContent = `Canlı: ${plotted} araç`;
        } else {
          livePill.className = "pill warn";
          livePill.textContent = "Şu an aktif araç yok";
        }
      } catch {
        if (disposed) return;
        livePill.className = "pill";
        livePill.textContent = "Canlı konum alınamadı";
      }
    };

    const dirHost = h("div", { style: { marginTop: "14px" } });
    const dayHost = h("div", { style: { marginTop: "10px" } });
    const timeHost = h("div", { style: { marginTop: "12px" } });
    const stopsHost = h("div", { class: "card-stack", style: { marginTop: "10px" } });

    const renderDynamic = () => {
      drawMap();
      clear(timeHost);
      const list = sched?.[day]?.[dir] || [];
      if (!list.length) {
        timeHost.appendChild(infoNote("Bu gün ve yön için kayıtlı sefer saati bulunmuyor."));
      } else {
        const grid = h("div", { class: "time-grid" });
        let nextMarked = false;
        list.forEach((raw) => {
          const clean = String(raw).replace("*", "");
          const [hh, mm] = clean.split(":").map(Number);
          const mins = hh * 60 + mm;
          const isToday = day === now.dayKey;
          const past = isToday && mins < now.mins;
          const isNext = isToday && !nextMarked && mins >= now.mins;
          if (isNext) nextMarked = true;
          grid.appendChild(h("div", {
            class: `time-cell ${past ? "past" : ""} ${isNext ? "next" : ""}`,
            title: String(raw).includes("*") ? "Özel / notlu sefer" : "",
          }, raw));
        });
        timeHost.appendChild(h("div", { class: "card" },
          h("div", { style: { display: "flex", justifyContent: "space-between", alignItems: "center" } },
            h("strong", { style: { fontSize: "14px" } }, `Sefer saatleri (${list.length})`),
            list.some((x) => String(x).includes("*")) ? h("span", { class: "row-sub", style: { margin: 0 } }, "* notlu sefer") : null,
          ),
          grid,
        ));
      }

      clear(stopsHost);
      const stIds = rt[dir] || [];
      stIds.forEach((id, idx) => {
        const s = bus.stops[id];
        if (!s) return;
        stopsHost.appendChild(h("a", { class: "menu-row", href: `#/stops/${encodeURIComponent(id)}`, style: { minHeight: "58px", padding: "10px 14px" } },
          h("span", { class: "stop-seq" }, String(idx + 1)),
          h("div", { class: "row-body" },
            h("div", { class: "row-title" }, s[0]),
            h("div", { class: "row-sub" }, `${s[3] || "İstanbul"} · Kod ${id}`),
          ),
          h("span", { class: "row-chev" }, icon("chev")),
        ));
      });
    };

    if (dirs.length > 1) {
      const btns = [];
      dirHost.appendChild(h("div", { class: "segmented" },
        dirs.map((d) => {
          const b = h("button", {
            type: "button",
            class: dir === d ? "active" : "",
            onclick: () => {
              dir = d;
              btns.forEach((x) => x.el.classList.toggle("active", x.d === dir));
              renderDynamic();
            },
          }, d === "G" ? "Gidiş" : "Dönüş");
          btns.push({ d, el: b });
          return b;
        }),
      ));
    }

    const dayBtns = [];
    dayHost.appendChild(h("div", { class: "segmented" },
      [["I", "Hafta içi"], ["C", "Cumartesi"], ["P", "Pazar"]].map(([k, lbl]) => {
        const b = h("button", {
          type: "button",
          class: day === k ? "active" : "",
          onclick: () => {
            day = k;
            dayBtns.forEach((x) => x.el.classList.toggle("active", x.k === day));
            renderDynamic();
          },
        }, lbl);
        dayBtns.push({ k, el: b });
        return b;
      }),
    ));

    body.appendChild(dirHost);
    body.appendChild(dayHost);
    body.appendChild(timeHost);
    body.appendChild(h("div", { class: "section-label" }, "Güzergâh durakları"));
    body.appendChild(stopsHost);
    renderDynamic();
    fetchLiveVehicles();
    liveTimer = setInterval(fetchLiveVehicles, 15000);
  }).catch(() => {
    clear(body);
    body.appendChild(infoNote("Hat verileri yüklenemedi.", "err"));
  });

  return () => {
    disposed = true;
    if (liveTimer) clearInterval(liveTimer);
    if (mapCtx) mapCtx.destroy();
  };
}
