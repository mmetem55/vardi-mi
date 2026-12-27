/* Nasıl Giderim? — Auto-resolving multi-mode route finder (İETT + Vapur + Minibüs + Raylı + Photon) */

import { h, clear, icon, fold, pageHead, backBtn, searchBox, menuRow, kmBetween, fmtDist, infoNote, emptyState, toast } from "../core.js";
import { loadBus, loadTransit, getStopGrid, loadPlaces, searchPlace } from "../data.js";
import { nearestStops } from "../geo.js";

export function renderRoute(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("Nasıl Giderim?", "Başlangıç ve varış yazın; doğrudan veya tek aktarmalı hatları bulalım."));

  let fromPt = null;
  let toPt = null;
  let busData = null;
  let transitData = null;
  let stopGrid = null;
  let curatedPlaces = [];

  const ensureData = async () => {
    if (!busData) busData = await loadBus().catch(() => null);
    if (!transitData) transitData = await loadTransit().catch(() => null);
    if (!stopGrid) stopGrid = await getStopGrid().catch(() => null);
    if (!curatedPlaces.length) curatedPlaces = await loadPlaces().catch(() => []);
  };

  const resBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });

  const resolveText = async (raw) => {
    const q = fold(raw);
    if (!q || q.length < 2) return null;
    await ensureData();
    if (busData) {
      const exactStop = Object.entries(busData.stops).find(([code, s]) => code === q || fold(s[0]) === q);
      if (exactStop) return { title: exactStop[1][0], lat: exactStop[1][1], lon: exactStop[1][2] };
      const partStop = Object.entries(busData.stops).find(([, s]) => fold(s[0]).includes(q));
      if (partStop) return { title: partStop[1][0], lat: partStop[1][1], lon: partStop[1][2] };
    }
    try {
      const places = await searchPlace(raw, 1);
      if (places.length) {
        const f = places[0];
        const [lon, lat] = f.geometry?.coordinates || [];
        if (Number.isFinite(lat)) return { title: f.properties?.name || raw, lat, lon };
      }
    } catch {}
    return null;
  };

  const makePicker = (label, onPick, onClear) => {
    const pickBox = h("div", { class: "card-stack", style: { marginTop: "6px", display: "none" } });
    let seq = 0;
    const sbox = searchBox(label, "", (raw) => {
      if (onClear) onClear();
      clearTimeout(sbox._t);
      sbox._t = setTimeout(async () => {
        const q = fold(raw);
        const id = ++seq;
        if (q.length < 2) { pickBox.style.display = "none"; clear(pickBox); return; }
        pickBox.style.display = "flex";
        clear(pickBox);
        await ensureData();
        if (id !== seq) return;
        const add = (title, sub, lat, lon) => {
          pickBox.appendChild(h("button", {
            class: "menu-row",
            type: "button",
            style: { minHeight: "48px", padding: "8px 12px" },
            onclick: () => {
              sbox.input.value = title;
              pickBox.style.display = "none";
              onPick({ title, lat, lon });
            },
          },
            h("span", { class: "icon-circle neutral", style: { width: "32px", height: "32px" } }, icon("pin")),
            h("div", { class: "row-body" },
              h("div", { class: "row-title" }, title),
              sub ? h("div", { class: "row-sub" }, sub) : null,
            ),
          ));
        };
        if (busData) {
          Object.entries(busData.stops)
            .filter(([code, s]) => code.includes(q) || fold(s[0]).includes(q))
            .slice(0, 4)
            .forEach(([code, s]) => add(s[0], `${s[3] || "İstanbul"} · Durak ${code}`, s[1], s[2]));
        }
        if (q.length >= 3) {
          try {
            const places = await searchPlace(raw, 4);
            if (id !== seq) return;
            places.forEach((f) => {
              const p = f.properties || {};
              const [lon, lat] = f.geometry?.coordinates || [];
              if (Number.isFinite(lat)) add(p.name || p.street || "Konum", [p.district, p.city].filter(Boolean).join(", "), lat, lon);
            });
          } catch {}
        }
      }, 200);
    });
    return { sbox, pickBox };
  };

  const fromPicker = makePicker("Başlangıç (durak veya yer)…", (pt) => { fromPt = pt; }, () => { fromPt = null; });
  const toPicker = makePicker("Varış (durak veya yer)…", (pt) => { toPt = pt; }, () => { toPt = null; });

  const useGpsBtn = h("button", {
    class: "chip",
    type: "button",
    onclick: () => {
      if (!navigator.geolocation) { toast("Tarayıcınız konum özelliğini desteklemiyor."); return; }
      navigator.geolocation.getCurrentPosition(
        (pos) => {
          fromPt = { title: "Konumum", lat: pos.coords.latitude, lon: pos.coords.longitude };
          fromPicker.sbox.input.value = "Konumum";
          toast("Başlangıç konumu ayarlandı.");
        },
        () => toast("Konum izni alınamadı."),
        { enableHighAccuracy: true, timeout: 8000 },
      );
    },
  }, icon("locate"), "Konumumdan başla");

  const findRoutes = async () => {
    clear(resBox);
    resBox.appendChild(h("div", { class: "loading-row" }, "Konumlar çözümleniyor ve hatlar aranıyor…"));
    await ensureData();

    if (!fromPt && fromPicker.sbox.input.value.trim()) fromPt = await resolveText(fromPicker.sbox.input.value);
    if (!toPt && toPicker.sbox.input.value.trim()) toPt = await resolveText(toPicker.sbox.input.value);

    clear(resBox);
    if (!fromPt || !toPt) {
      resBox.appendChild(infoNote("Lütfen geçerli bir başlangıç ve varış noktası girin veya öneri listesinden seçin."));
      return;
    }
    if (!busData) {
      resBox.appendChild(infoNote("Hat verileri yüklenemedi.", "err"));
      return;
    }

    fromPicker.sbox.input.value = fromPt.title;
    toPicker.sbox.input.value = toPt.title;

    const nearBusStops = (pt, maxKm = 1.5) => stopGrid
      ? nearestStops(stopGrid, pt.lat, pt.lon, 36, maxKm)
      : Object.entries(busData.stops).map(([code, s]) => ({ code, s, d: kmBetween(pt.lat, pt.lon, s[1], s[2]) })).filter((x) => x.d <= maxKm).sort((a, b) => a.d - b.d).slice(0, 36);

    const aStops = nearBusStops(fromPt);
    const bStops = nearBusStops(toPt);
    const direct = [];
    const linesFromA = new Map();
    const linesToB = new Map();

    if (aStops.length && bStops.length) {
      const aMap = new Map(aStops.map((x) => [x.code, x]));
      const bMap = new Map(bStops.map((x) => [x.code, x]));
      for (const [lCode, rt] of Object.entries(busData.routes)) {
        for (const dir of ["G", "D"]) {
          const seq = rt[dir] || [];
          let firstA = -1, lastB = -1;
          for (let i = 0; i < seq.length; i++) {
            if (firstA < 0 && aMap.has(seq[i])) firstA = i;
            if (bMap.has(seq[i])) lastB = i;
          }
          if (firstA >= 0 && lastB > firstA) {
            direct.push({
              mode: "bus",
              code: lCode,
              title: (busData.lines.find((l) => l[0] === lCode) || [lCode, lCode])[1],
              stops: lastB - firstA,
              board: aMap.get(seq[firstA]).s[0],
              alight: bMap.get(seq[lastB]).s[0],
              walk: aMap.get(seq[firstA]).d + bMap.get(seq[lastB]).d,
              href: `#/lines/${encodeURIComponent(lCode)}`,
            });
          }
          if (firstA >= 0 && !linesFromA.has(lCode)) linesFromA.set(lCode, seq.slice(firstA, firstA + 30));
          if (lastB >= 0 && !linesToB.has(lCode)) linesToB.set(lCode, seq.slice(Math.max(0, lastB - 30), lastB + 1));
        }
      }
    }

    /* Also check Vapur / Minibüs / Raylı direct routes from transit.json */
    if (transitData) {
      const nearT = (pt, maxKm = 1.5) => Object.entries(transitData.stops)
        .map(([id, s]) => ({ id, s, d: kmBetween(pt.lat, pt.lon, s[1], s[2]) }))
        .filter((x) => x.d <= maxKm)
        .sort((a, b) => a.d - b.d)
        .slice(0, 28);
      const tA = new Map(nearT(fromPt).map((x) => [x.id, x]));
      const tB = new Map(nearT(toPt).map((x) => [x.id, x]));
      for (const r of transitData.routes) {
        for (const d of (r.d || [])) {
          const seq = d.s || [];
          let fa = -1, lb = -1;
          for (let i = 0; i < seq.length; i++) {
            if (fa < 0 && tA.has(seq[i])) fa = i;
            if (tB.has(seq[i])) lb = i;
          }
          if (fa >= 0 && lb > fa) {
            direct.push({
              mode: r.m,
              code: r.n,
              title: r.g || r.n,
              stops: lb - fa,
              board: tA.get(seq[fa]).s[0],
              alight: tB.get(seq[lb]).s[0],
              walk: tA.get(seq[fa]).d + tB.get(seq[lb]).d,
              href: `#/transit/${r.m}/${encodeURIComponent(r.id)}`,
            });
            break;
          }
        }
      }
    }

    direct.sort((x, y) => (x.stops + x.walk * 7) - (y.stops + y.walk * 7));
    if (direct.length) {
      resBox.appendChild(h("div", { class: "section-label" }, `Doğrudan seçenekler (${Math.min(direct.length, 12)})`));
      direct.slice(0, 12).forEach((d) => {
        resBox.appendChild(menuRow({
          badge: d.code.length > 7 ? d.code.slice(0, 6) : d.code,
          badgeCls: d.mode === "bus" ? "" : d.mode,
          title: d.title,
          sub: `${d.stops} durak · ${d.board} → ${d.alight} · ${fmtDist(d.walk)} yürüyüş`,
          href: d.href,
        }));
      });
    }

    /* Always show 1-transfer bus suggestions if fewer than 4 direct options */
    if (direct.length < 4 && linesFromA.size && linesToB.size) {
      const transfers = [];
      const toBStopToLine = new Map();
      for (const [l2, seq2] of linesToB.entries()) {
        for (const sc of seq2) {
          if (!toBStopToLine.has(sc)) toBStopToLine.set(sc, l2);
        }
      }
      const seen = new Set();
      for (const [l1, seq1] of linesFromA.entries()) {
        for (const sc of seq1) {
          const l2 = toBStopToLine.get(sc);
          if (l2 && l2 !== l1) {
            const key = `${l1}>${l2}`;
            if (seen.has(key)) continue;
            seen.add(key);
            transfers.push({ l1, l2, stop: busData.stops[sc] });
            if (transfers.length >= 6) break;
          }
        }
        if (transfers.length >= 6) break;
      }
      if (transfers.length) {
        resBox.appendChild(h("div", { class: "section-label" }, "Tek aktarmalı öneriler"));
        transfers.forEach((tr) => {
          resBox.appendChild(menuRow({
            badge: `${tr.l1}→${tr.l2}`,
            title: `${tr.stop ? tr.stop[0] : "Aktarma"} üzerinden`,
            sub: `${tr.l1} hattından ${tr.l2} hattına aktarma`,
            href: `#/lines/${encodeURIComponent(tr.l1)}`,
          }));
        });
      }
    }

    if (!resBox.children.length) {
      resBox.appendChild(emptyState("route", "Uygun hat bulunamadı", "Seçilen noktalar arasında doğrudan veya tek aktarmalı hat eşleşmedi. Daha merkezi bir durak veya semt deneyin."));
    }
  };

  wrap.appendChild(h("div", { class: "card" },
    fromPicker.sbox.el,
    fromPicker.pickBox,
    h("div", { style: { height: "10px" } }),
    toPicker.sbox.el,
    toPicker.pickBox,
    h("div", { class: "chips", style: { marginTop: "12px", justifyContent: "space-between" } },
      useGpsBtn,
      h("button", { class: "btn primary", type: "button", onclick: findRoutes }, icon("search"), "Rota bul"),
    ),
  ));
  wrap.appendChild(resBox);
  ensureData();
}
