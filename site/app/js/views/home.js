/* Ana sayfa — Unified search, live Istanbul snapshot & favourites */

import { h, clear, icon, fold, getFavs, weatherLabel, searchBox, menuRow } from "../core.js";
import { loadBus, loadTransit, API, getLive, getTrafficLive, searchPlace } from "../data.js";

export function renderHome(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);

  const resultsBox = h("div", { class: "card-stack", style: { marginTop: "10px", display: "none" } });
  const contentBox = h("div");

  let busData = null;
  let transitData = null;
  let searchSeq = 0;

  const ensureData = async () => {
    if (!busData) busData = await loadBus().catch(() => null);
    if (!transitData) transitData = await loadTransit().catch(() => null);
  };

  const runSearch = async (raw) => {
    const q = fold(raw);
    const seq = ++searchSeq;
    if (!q || q.length < 2) {
      resultsBox.style.display = "none";
      contentBox.style.display = "block";
      clear(resultsBox);
      return;
    }
    contentBox.style.display = "none";
    resultsBox.style.display = "flex";
    clear(resultsBox);
    resultsBox.appendChild(h("div", { class: "loading-row" }, "Aranıyor…"));

    await ensureData();
    if (seq !== searchSeq) return;
    clear(resultsBox);

    const out = [];
    if (busData) {
      const lineHits = busData.lines
        .filter((l) => fold(l[0]).includes(q) || fold(l[1]).includes(q))
        .slice(0, 6);
      if (lineHits.length) {
        out.push(h("div", { class: "section-label" }, "İETT Hatları"));
        lineHits.forEach((l) => {
          out.push(menuRow({
            badge: l[0],
            title: l[1],
            sub: `${l[2] ? `${String(l[2]).replace(".", ",")} km · ` : ""}${l[3] ? `${l[3]} dk` : "Sefer saatleri"}`,
            href: `#/lines/${encodeURIComponent(l[0])}`,
          }));
        });
      }

      const stopHits = Object.entries(busData.stops)
        .filter(([code, s]) => code.includes(q) || fold(s[0]).includes(q) || fold(s[3]).includes(q))
        .slice(0, 5);
      if (stopHits.length) {
        out.push(h("div", { class: "section-label" }, "Duraklar"));
        stopHits.forEach(([code, s]) => {
          out.push(menuRow({
            iconName: "stop",
            tone: "neutral",
            title: s[0],
            sub: `${s[3] || "İstanbul"} · Kod ${code}`,
            href: `#/stops/${encodeURIComponent(code)}`,
          }));
        });
      }
    }

    if (transitData) {
      const tHits = transitData.routes
        .filter((r) => fold(r.n).includes(q) || fold(r.g).includes(q) || fold(r.a).includes(q))
        .slice(0, 4);
      if (tHits.length) {
        const names = { f: "Vapur", b: "Minibüs", r: "Raylı" };
        out.push(h("div", { class: "section-label" }, "Vapur, Minibüs ve Raylı"));
        tHits.forEach((r) => {
          out.push(menuRow({
            badge: r.n.length > 6 ? names[r.m] : r.n,
            badgeCls: r.m,
            title: r.g || r.n,
            sub: `${r.a || names[r.m]} · ${r.d?.length || 1} yön`,
            href: `#/transit/${r.m}/${encodeURIComponent(r.id)}`,
          }));
        });
      }
    }

    out.forEach((n) => resultsBox.appendChild(n));

    if (q.length >= 3) {
      try {
        const places = await searchPlace(raw, 4);
        if (seq !== searchSeq) return;
        if (places.length) {
          resultsBox.appendChild(h("div", { class: "section-label" }, "Yerler"));
          places.forEach((f) => {
            const p = f.properties || {};
            const [lon, lat] = f.geometry?.coordinates || [];
            const title = p.name || p.street || "Konum";
            const sub = [p.district, p.city || p.state].filter(Boolean).join(", ");
            resultsBox.appendChild(menuRow({
              iconName: "pin",
              tone: "neutral",
              title,
              sub: sub || "Haritada göster",
              href: Number.isFinite(lat) ? `#/map/${lat.toFixed(5)}/${lon.toFixed(5)}/${encodeURIComponent(title)}` : "#/map",
            }));
          });
        }
      } catch {}
    }

    if (!resultsBox.children.length) {
      resultsBox.appendChild(h("div", { class: "note" }, icon("info"), h("span", {}, "Aramanızla eşleşen hat, durak veya yer bulunamadı.")));
    }
  };

  const sbox = searchBox("Hat, durak veya yer ara…", "", (val) => {
    clearTimeout(sbox._t);
    sbox._t = setTimeout(() => runSearch(val), 180);
  });

  wrap.appendChild(sbox.el);
  wrap.appendChild(resultsBox);
  wrap.appendChild(contentBox);

  contentBox.appendChild(h("div", { class: "chips scroll", style: { marginTop: "14px" } },
    h("a", { class: "chip", href: "#/route" }, icon("route"), "Nasıl Giderim?"),
    h("a", { class: "chip", href: "#/lines" }, icon("bus"), "İETT Hatları"),
    h("a", { class: "chip", href: "#/stops" }, icon("stop"), "Duraklar"),
    h("a", { class: "chip", href: "#/transit/f" }, icon("ferry"), "Vapur"),
    h("a", { class: "chip", href: "#/transit/r" }, icon("rail"), "Raylı"),
    h("a", { class: "chip", href: "#/transit/b" }, icon("minibus"), "Minibüs"),
    h("a", { class: "chip", href: "#/parks" }, icon("park"), "İSPARK"),
    h("a", { class: "chip", href: "#/pharmacy" }, icon("pharmacy"), "Eczane"),
  ));

  contentBox.appendChild(h("div", { class: "section-head" },
    h("h2", {}, "İstanbul durumu"),
    h("a", { href: "#/city" }, "Tümünü gör"),
  ));

  const weatherVal = h("div", { class: "stat-val" }, "—");
  const weatherNote = h("div", { class: "stat-note" }, "Yükleniyor…");
  const trafficVal = h("div", { class: "stat-val" }, "—");
  const trafficNote = h("div", { class: "stat-note" }, "Yükleniyor…");
  const damVal = h("div", { class: "stat-val" }, "—");
  const damNote = h("div", { class: "stat-note" }, "Yükleniyor…");
  const quakeVal = h("div", { class: "stat-val" }, "—");
  const quakeNote = h("div", { class: "stat-note" }, "Yükleniyor…");

  contentBox.appendChild(h("div", { class: "stat-grid cols-4" },
    h("a", { class: "stat-card", href: "#/city" },
      h("div", { class: "stat-label" }, icon("sun"), "Hava"),
      weatherVal, weatherNote,
    ),
    h("a", { class: "stat-card", href: "#/city" },
      h("div", { class: "stat-label" }, icon("traffic"), "Trafik"),
      trafficVal, trafficNote,
    ),
    h("a", { class: "stat-card", href: "#/city" },
      h("div", { class: "stat-label" }, icon("water"), "Barajlar"),
      damVal, damNote,
    ),
    h("a", { class: "stat-card", href: "#/city" },
      h("div", { class: "stat-label" }, icon("quake"), "Son deprem"),
      quakeVal, quakeNote,
    ),
  ));

  const favs = getFavs();
  const favItems = [
    ...(favs.lines || []).slice(0, 3).map((x) => ({ ...x, _t: "line" })),
    ...(favs.stops || []).slice(0, 2).map((x) => ({ ...x, _t: "stop" })),
    ...(favs.transit || []).slice(0, 2).map((x) => ({ ...x, _t: "transit" })),
  ];
  contentBox.appendChild(h("div", { class: "section-head" },
    h("h2", {}, "Favoriler"),
    h("a", { href: "#/fav" }, favItems.length ? "Yönet" : "Keşfet"),
  ));
  if (favItems.length) {
    const stack = h("div", { class: "card-stack" });
    favItems.forEach((it) => {
      if (it._t === "line") {
        stack.appendChild(menuRow({ badge: it.id, title: it.name || it.id, sub: "İETT hattı", href: `#/lines/${encodeURIComponent(it.id)}` }));
      } else if (it._t === "stop") {
        stack.appendChild(menuRow({ iconName: "stop", tone: "neutral", title: it.name || it.id, sub: `Durak · Kod ${it.id}`, href: `#/stops/${encodeURIComponent(it.id)}` }));
      } else {
        stack.appendChild(menuRow({ badge: it.code || it.id, badgeCls: it.m || "f", title: it.name || it.code, sub: it.agency || "Ulaşım hattı", href: `#/transit/${it.m || "f"}/${encodeURIComponent(it.id)}` }));
      }
    });
    contentBox.appendChild(stack);
  } else {
    contentBox.appendChild(menuRow({
      iconName: "star",
      tone: "neutral",
      title: "Henüz favori eklemediniz",
      sub: "Sık kullandığınız hat ve durakları yıldızla kaydedin.",
      href: "#/lines",
    }));
  }

  contentBox.appendChild(h("div", { class: "section-head" }, h("h2", {}, "Hızlı araçlar")));
  contentBox.appendChild(h("div", { class: "card-stack" },
    menuRow({ iconName: "route", title: "Nasıl Giderim?", sub: "İki konum veya durak arasında uygun hatları bulun", href: "#/route" }),
    menuRow({ iconName: "spark", title: "Özetim", sub: "Bu cihazda en sık baktığınız hat ve duraklar", href: "#/wrapped" }),
  ));

  getLive("weather", API.weather, 120000).then(({ data }) => {
    const c = data?.current;
    if (!c) return;
    weatherVal.textContent = `${Math.round(c.temperature_2m)}°`;
    weatherNote.textContent = `${weatherLabel(c.weather_code)} · ${Math.round(c.wind_speed_10m)} km/s`;
  }).catch(() => { weatherNote.textContent = "Erişilemedi"; });

  getTrafficLive().then(({ data }) => {
    if (data && typeof data.TI === "number") {
      trafficVal.textContent = `%${data.TI}`;
      trafficNote.textContent = `Avr %${data.TI_Av ?? "—"} · And %${data.TI_An ?? "—"}`;
    } else if (Array.isArray(data) && data.length) {
      const last = data[0];
      trafficVal.textContent = `%${last.TrafficIndex ?? "—"}`;
      trafficNote.textContent = "İBB TKM";
    }
  }).catch(() => { trafficNote.textContent = "Erişilemedi"; });

  getLive("dams", API.dams, 300000).then(({ data }) => {
    if (data && typeof data.fillRate === "number") {
      damVal.textContent = `%${data.fillRate.toFixed(1).replace(".", ",")}`;
      const d7 = typeof data.delta7d === "number" ? `${data.delta7d > 0 ? "+" : ""}${data.delta7d} puan (7g)` : (data.status || "İstanbul");
      damNote.textContent = d7;
    }
  }).catch(() => { damNote.textContent = "Erişilemedi"; });

  getLive("quakes", API.quakes, 120000).then(({ data }) => {
    const arr = data?.result || [];
    if (!arr.length) return;
    const q = arr[0];
    quakeVal.textContent = `M ${Number(q.mag).toFixed(1)}`;
    quakeNote.textContent = (q.title || "").slice(0, 28);
  }).catch(() => { quakeNote.textContent = "Erişilemedi"; });

  ensureData();
}
