/* Vapur, Minibüs ve Raylı Sistemler — Prebuilt transit.json + live Metro İstanbul */

import { h, clear, icon, fold, pageHead, backBtn, searchBox, menuRow, isFav, toggleFav, emptyState, infoNote, trackUsage } from "../core.js";
import { loadTransit, API, getLive } from "../data.js";
import { createMap, drawRouteLine } from "../map.js";

const MODES = {
  f: { title: "Vapur", sub: "Şehir Hatları ve deniz ulaşımı hatları.", color: "#5EB0FF" },
  b: { title: "Minibüs", sub: "İstanbul minibüs hatları ve güzergâhları.", color: "#FBBF24" },
  r: { title: "Raylı sistemler", sub: "Metro, tramvay, füniküler ve banliyö hatları.", color: "#4ADE80" },
};

export function renderTransit(root, mode = "f", routeId = null) {
  const m = MODES[mode] ? mode : "f";
  if (routeId) return renderTransitDetail(root, m, routeId);

  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead(MODES[m].title, MODES[m].sub));

  const listBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });
  let tData = null;

  const draw = (raw = "") => {
    clear(listBox);
    if (!tData) { listBox.appendChild(h("div", { class: "loading-row" }, "Hatlar yükleniyor…")); return; }
    const q = fold(raw);
    const items = tData.routes
      .filter((r) => r.m === m && (!q || fold(r.n).includes(q) || fold(r.g).includes(q) || fold(r.a).includes(q)))
      .slice(0, 80);
    if (!items.length) {
      listBox.appendChild(emptyState(m === "f" ? "ferry" : m === "b" ? "minibus" : "rail", "Hat bulunamadı", "Farklı bir hat veya iskele/istasyon adı deneyin."));
      return;
    }
    items.forEach((r) => {
      listBox.appendChild(menuRow({
        badge: r.n.length > 7 ? MODES[m].title.slice(0, 5) : r.n,
        badgeCls: m,
        title: r.g || r.n,
        sub: `${r.a || MODES[m].title} · ${r.d?.length || 1} yön`,
        href: `#/transit/${m}/${encodeURIComponent(r.id)}`,
      }));
    });
  };

  const sbox = searchBox(`${MODES[m].title} hattı ara…`, "", (v) => draw(v));
  wrap.appendChild(sbox.el);

  /* Live Metro İstanbul status strip on rail view */
  if (m === "r") {
    const statusHost = h("div", { style: { marginTop: "12px" } });
    wrap.appendChild(statusHost);
    getLive("metroStatus", API.metroStatus, 60000).then(({ data }) => {
      const active = (data?.Data || []).filter((x) => x.IsActive && x.Description);
      if (active.length) {
        statusHost.appendChild(infoNote(`${active.length} raylı sistem hattında aktif sefer duyurusu bulunuyor. Ayrıntılar için Duyurular sekmesine geçebilirsiniz.`, "warn"));
      }
    }).catch(() => {});
  }

  wrap.appendChild(listBox);

  loadTransit().then((d) => { tData = d; draw(sbox.input.value); }).catch(() => {
    clear(listBox);
    listBox.appendChild(infoNote("Ulaşım verileri yüklenemedi.", "err"));
  });
}

function renderTransitDetail(root, mode, routeId) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn(MODES[mode].title, `#/transit/${mode}`));

  const body = h("div");
  body.appendChild(h("div", { class: "loading-row" }, "Güzergâh yükleniyor…"));
  wrap.appendChild(body);
  let mapCtx = null;

  loadTransit().then((tData) => {
    clear(body);
    const rt = tData.routes.find((r) => String(r.id) === String(routeId));
    if (!rt) {
      body.appendChild(emptyState("info", "Hat bulunamadı", "Bu kayıt artık mevcut olmayabilir."));
      return;
    }

    const favItem = { id: rt.id, code: rt.n, name: rt.g || rt.n, agency: rt.a, m: mode };
    const favBtn = h("button", {
      class: `icon-btn ${isFav("transit", rt.id) ? "active" : ""}`,
      type: "button",
      "aria-label": isFav("transit", rt.id) ? "Favorilerden çıkar" : "Favorilere ekle",
      onclick: () => {
        const added = toggleFav("transit", favItem);
        favBtn.classList.toggle("active", added);
        clear(favBtn);
        favBtn.appendChild(icon(added ? "starFill" : "star"));
      },
    }, icon(isFav("transit", rt.id) ? "starFill" : "star"));

    trackUsage("transit", rt.id, rt.g || rt.n);
    body.appendChild(pageHead(rt.n, rt.g || rt.a || MODES[mode].title, favBtn));
    if (rt.a) body.appendChild(h("span", { class: "pill accent", style: { marginBottom: "12px" } }, rt.a));

    const mapEl = h("div", { class: "mini-map", style: { marginTop: "12px" } });
    body.appendChild(mapEl);
    mapCtx = createMap(mapEl, { zoom: 12 });
    let layer = null;

    let dIdx = 0;
    const dirs = rt.d || [];
    const stopsHost = h("div", { class: "card-stack", style: { marginTop: "10px" } });

    const drawDir = () => {
      if (layer) mapCtx.map.removeLayer(layer);
      clear(stopsHost);
      const d = dirs[dIdx];
      if (!d) return;
      const stList = (d.s || []).map((id) => ({ id, s: tData.stops[id] })).filter((x) => x.s);
      const coords = stList.map((x) => [x.s[1], x.s[2]]);
      if (coords.length) layer = drawRouteLine(mapCtx, coords, { color: MODES[mode].color });
      stList.forEach(({ s }, idx) => {
        stopsHost.appendChild(h("div", { class: "menu-row", style: { minHeight: "52px", padding: "9px 14px", cursor: "default" } },
          h("span", { class: "stop-seq" }, String(idx + 1)),
          h("div", { class: "row-body" }, h("div", { class: "row-title" }, s[0])),
        ));
      });
    };

    if (dirs.length > 1) {
      const btns = [];
      body.appendChild(h("div", { class: "segmented", style: { marginTop: "14px" } },
        dirs.map((d, i) => {
          const b = h("button", {
            type: "button",
            class: i === 0 ? "active" : "",
            onclick: () => {
              dIdx = i;
              btns.forEach((x) => x.el.classList.toggle("active", x.i === dIdx));
              drawDir();
            },
          }, d.h || `Yön ${i + 1}`);
          btns.push({ i, el: b });
          return b;
        }),
      ));
    }

    body.appendChild(h("div", { class: "section-label" }, "Durak / iskele sırası"));
    body.appendChild(stopsHost);
    drawDir();
  }).catch(() => {
    clear(body);
    body.appendChild(infoNote("Güzergâh verisi yüklenemedi.", "err"));
  });

  return () => { if (mapCtx) mapCtx.destroy(); };
}
