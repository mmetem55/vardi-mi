/* Nasıl Giderim? — Point-to-point route finder using prebuilt data & Photon */

import { h, clear, icon, fold, pageHead, backBtn, searchBox, menuRow, kmBetween, fmtDist, infoNote, emptyState, toast } from "../core.js";
import { loadBus, searchPlace } from "../data.js";

export function renderRoute(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("Nasıl Giderim?", "Başlangıç ve varış seçin; doğrudan veya tek aktarmalı hatları listeleyelim."));

  let fromPt = null;
  let toPt = null;
  let busData = null;

  const resBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });

  const makePicker = (label, onPick) => {
    const pickBox = h("div", { class: "card-stack", style: { marginTop: "6px", display: "none" } });
    let seq = 0;
    const sbox = searchBox(label, "", (raw) => {
      clearTimeout(sbox._t);
      sbox._t = setTimeout(async () => {
        const q = fold(raw);
        const id = ++seq;
        if (q.length < 2) { pickBox.style.display = "none"; clear(pickBox); return; }
        pickBox.style.display = "flex";
        clear(pickBox);
        if (!busData) busData = await loadBus().catch(() => null);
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
      }, 220);
    });
    return { sbox, pickBox };
  };

  const fromPicker = makePicker("Başlangıç (durak veya yer)…", (pt) => { fromPt = pt; });
  const toPicker = makePicker("Varış (durak veya yer)…", (pt) => { toPt = pt; });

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
    if (!fromPt || !toPt) {
      resBox.appendChild(infoNote("Lütfen listeden bir başlangıç ve bir varış noktası seçin."));
      return;
    }
    resBox.appendChild(h("div", { class: "loading-row" }, "Uygun hatlar hesaplanıyor…"));
    if (!busData) busData = await loadBus().catch(() => null);
    if (!busData) { clear(resBox); resBox.appendChild(infoNote("Hat verileri yüklenemedi.", "err")); return; }

    const nearStops = (pt, maxKm = 1.2) => Object.entries(busData.stops)
      .map(([code, s]) => ({ code, s, d: kmBetween(pt.lat, pt.lon, s[1], s[2]) }))
      .filter((x) => x.d <= maxKm)
      .sort((a, b) => a.d - b.d)
      .slice(0, 28);

    const aStops = nearStops(fromPt);
    const bStops = nearStops(toPt);
    clear(resBox);

    if (!aStops.length || !bStops.length) {
      resBox.appendChild(emptyState("route", "Yakında durak bulunamadı", "Seçilen noktaların 1,2 km çevresinde kayıtlı durak yok."));
      return;
    }

    const aMap = new Map(aStops.map((x) => [x.code, x]));
    const bMap = new Map(bStops.map((x) => [x.code, x]));
    const direct = [];
    const linesFromA = new Map();
    const linesToB = new Map();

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
            code: lCode,
            dir,
            stops: lastB - firstA,
            board: aMap.get(seq[firstA]),
            alight: bMap.get(seq[lastB]),
            walk: aMap.get(seq[firstA]).d + bMap.get(seq[lastB]).d,
          });
        }
        if (firstA >= 0 && !linesFromA.has(lCode)) linesFromA.set(lCode, seq.slice(firstA, firstA + 25));
        if (lastB >= 0 && !linesToB.has(lCode)) linesToB.set(lCode, seq.slice(Math.max(0, lastB - 25), lastB + 1));
      }
    }

    direct.sort((x, y) => (x.stops + x.walk * 8) - (y.stops + y.walk * 8));
    if (direct.length) {
      resBox.appendChild(h("div", { class: "section-label" }, `Doğrudan ulaşım (${Math.min(direct.length, 10)})`));
      direct.slice(0, 10).forEach((d) => {
        const info = busData.lines.find((l) => l[0] === d.code);
        resBox.appendChild(menuRow({
          badge: d.code,
          title: info ? info[1] : d.code,
          sub: `${d.stops} durak · ${d.board.s[0]} → ${d.alight.s[0]} · ${fmtDist(d.walk)} yürüyüş`,
          href: `#/lines/${encodeURIComponent(d.code)}`,
        }));
      });
    } else {
      /* 1-transfer fallback */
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
            transfers.push({ l1, l2, stop: busData.stops[sc], code: sc });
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
      } else {
        resBox.appendChild(emptyState("route", "Uygun hat bulunamadı", "Bu iki nokta arasında doğrudan veya tek aktarmalı İETT hattı eşleşmedi."));
      }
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
}
