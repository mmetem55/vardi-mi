/* Şehir durumu, İSPARK otoparklar & Nöbetçi eczaneler (100% browser-verified APIs) */

import { h, clear, icon, fold, pageHead, backBtn, searchBox, weatherLabel, infoNote, emptyState } from "../core.js";
import { API, getLive } from "../data.js";

function trafficSparkline(rows) {
  const vals = rows.slice(0, 24).reverse().map((r) => Number(r.TrafficIndex)).filter(Number.isFinite);
  if (vals.length < 2) return null;
  const w = 320, ht = 72, pad = 6;
  const min = Math.min(...vals, 0);
  const max = Math.max(...vals, 100);
  const pts = vals.map((v, i) => {
    const x = pad + (i / (vals.length - 1)) * (w - pad * 2);
    const y = ht - pad - ((v - min) / (max - min || 1)) * (ht - pad * 2);
    return `${x.toFixed(1)},${y.toFixed(1)}`;
  }).join(" ");
  const svg = document.createElementNS("http://www.w3.org/2000/svg", "svg");
  svg.setAttribute("viewBox", `0 0 ${w} ${ht}`);
  svg.setAttribute("class", "sparkline");
  svg.innerHTML = `<polyline fill="none" stroke="var(--accent-solid)" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" points="${pts}" />`;
  return svg;
}

export function renderCity(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));

  const weatherCard = h("div", { class: "card" }, h("div", { class: "loading-row" }, "Hava durumu yükleniyor…"));
  const trafficCard = h("div", { class: "card" }, h("div", { class: "loading-row" }, "Trafik verisi yükleniyor…"));
  const damCard = h("div", { class: "card" }, h("div", { class: "loading-row" }, "Baraj doluluğu yükleniyor…"));
  const quakeBox = h("div", { class: "card-stack" }, h("div", { class: "loading-row" }, "Son depremler yükleniyor…"));
  const aqiBox = h("div", { class: "card" }, h("div", { class: "loading-row" }, "Hava kalitesi istasyonları yükleniyor…"));

  const loadAll = () => {
    getLive("weather", API.weather, 120000).then(({ data }) => {
      const c = data?.current;
      clear(weatherCard);
      if (!c) { weatherCard.appendChild(infoNote("Hava verisi alınamadı.")); return; }
      weatherCard.appendChild(h("div", { style: { display: "flex", justifyContent: "space-between", alignItems: "center" } },
        h("div", {},
          h("div", { class: "stat-label" }, icon("sun"), "Hava durumu · İstanbul"),
          h("div", { class: "stat-val", style: { marginTop: "6px" } }, `${Math.round(c.temperature_2m)}°C`),
          h("div", { class: "row-sub" }, weatherLabel(c.weather_code)),
        ),
        h("div", { style: { textAlign: "right" } },
          h("div", { class: "row-sub" }, `Hissedilen ${Math.round(c.apparent_temperature)}°`),
          h("div", { class: "row-sub" }, `Nem %${c.relative_humidity_2m}`),
          h("div", { class: "row-sub" }, `Rüzgâr ${Math.round(c.wind_speed_10m)} km/s`),
        ),
      ));
    }).catch(() => { clear(weatherCard); weatherCard.appendChild(infoNote("Hava durumuna erişilemedi.", "err")); });

    getLive("tkmLive", API.tkmLive, 60000).then(({ data }) => {
      clear(trafficCard);
      if (!data || typeof data.TI !== "number") { trafficCard.appendChild(infoNote("Trafik verisine erişilemedi.")); return; }
      const tone = data.TI >= 65 ? "err" : data.TI >= 40 ? "warn" : "ok";
      trafficCard.appendChild(h("div", { style: { display: "flex", justifyContent: "space-between", alignItems: "flex-end", gap: "10px" } },
        h("div", {},
          h("div", { class: "stat-label" }, icon("traffic"), "Trafik yoğunluğu · İBB TKM"),
          h("div", { class: "stat-val", style: { marginTop: "6px" } }, `%${data.TI}`),
        ),
        h("div", { class: "chips" },
          h("span", { class: "pill" }, `Avrupa %${data.TI_Av ?? "—"}`),
          h("span", { class: "pill" }, `Anadolu %${data.TI_An ?? "—"}`),
        ),
      ));
      trafficCard.appendChild(h("div", { class: "bar-track" }, h("div", { class: `bar-fill ${tone}`, style: { width: `${Math.min(100, data.TI)}%` } })));
      getLive("tkmHistory", API.tkmHistory, 120000).then(({ data: hist }) => {
        if (Array.isArray(hist) && hist.length > 2) {
          const sp = trafficSparkline(hist);
          if (sp) {
            trafficCard.appendChild(sp);
            trafficCard.appendChild(h("div", { class: "row-sub" }, "Son 24 saatlik yoğunluk eğrisi"));
          }
        }
      }).catch(() => {});
    }).catch(() => { clear(trafficCard); trafficCard.appendChild(infoNote("Trafik verisine erişilemedi.", "err")); });

    getLive("dams", API.dams, 300000).then(({ data }) => {
      clear(damCard);
      if (!data || typeof data.fillRate !== "number") { damCard.appendChild(infoNote("Baraj verisine erişilemedi.")); return; }
      const pct = Math.max(0, Math.min(100, data.fillRate));
      const tone = pct >= 55 ? "ok" : pct >= 35 ? "warn" : "err";
      damCard.appendChild(h("div", { style: { display: "flex", justifyContent: "space-between", alignItems: "center" } },
        h("div", {},
          h("div", { class: "stat-label" }, icon("water"), "Baraj doluluğu"),
          h("div", { class: "stat-val", style: { marginTop: "6px" } }, `%${pct.toFixed(2).replace(".", ",")}`),
        ),
        h("span", { class: `pill ${tone}` }, data.status || "İstanbul"),
      ));
      damCard.appendChild(h("div", { class: "bar-track" }, h("div", { class: `bar-fill ${tone}`, style: { width: `${pct}%` } })));
      damCard.appendChild(h("div", { class: "row-sub", style: { marginTop: "8px" } },
        [
          typeof data.delta7d === "number" ? `7 günlük değişim: ${data.delta7d > 0 ? "+" : ""}${data.delta7d} puan` : "",
          data.reservoirCount ? `${data.reservoirCount} baraj` : "",
          data.updatedAt || "",
        ].filter(Boolean).join(" · "),
      ));
    }).catch(() => { clear(damCard); damCard.appendChild(infoNote("Baraj verisine erişilemedi.", "err")); });

    getLive("quakes", API.quakes, 120000).then(({ data }) => {
      clear(quakeBox);
      const list = (data?.result || []).slice(0, 12);
      if (!list.length) { quakeBox.appendChild(infoNote("Deprem verisi bulunamadı.")); return; }
      list.forEach((q) => {
        const mag = Number(q.mag) || 0;
        const cls = mag >= 4 ? "err" : mag >= 3 ? "warn" : "neutral";
        quakeBox.appendChild(h("div", { class: "menu-row", style: { cursor: "default", minHeight: "60px" } },
          h("span", { class: `code-badge ${cls}` }, mag.toFixed(1)),
          h("div", { class: "row-body" },
            h("div", { class: "row-title" }, q.title || "Konum"),
            h("div", { class: "row-sub" }, `Derinlik ${q.depth ?? "—"} km · ${q.date_time || ""}`),
          ),
        ));
      });
    }).catch(() => { clear(quakeBox); quakeBox.appendChild(infoNote("Deprem verisine erişilemedi.", "err")); });
  };

  wrap.appendChild(pageHead("Şehir durumu", "İstanbul için canlı hava, trafik, baraj ve deprem bilgileri.",
    h("button", { class: "icon-btn", type: "button", "aria-label": "Yenile", onclick: loadAll }, icon("refresh")),
  ));
  wrap.appendChild(weatherCard);
  wrap.appendChild(trafficCard);
  wrap.appendChild(damCard);
  wrap.appendChild(aqiBox);
  wrap.appendChild(h("div", { class: "section-label" }, "Son depremler (Kandilli Rasathanesi)"));
  wrap.appendChild(quakeBox);
  loadAll();
  getLive("aqiStations", API.aqiStations, 300000).then(({ data }) => {
    clear(aqiBox);
    const arr = Array.isArray(data) ? data : [];
    aqiBox.appendChild(h("div", { class: "stat-label" }, icon("wind"), "Hava kalitesi istasyonları"));
    aqiBox.appendChild(h("div", { class: "row-sub wrap", style: { marginTop: "6px" } }, `${arr.length} aktif istasyon haritada görüntülenebilir.`));
    aqiBox.appendChild(h("div", { style: { marginTop: "10px" } }, h("a", { class: "btn tonal", href: "#/map" }, icon("layers"), "Haritada incele")));
  }).catch(() => { clear(aqiBox); aqiBox.appendChild(infoNote("İstasyon verisine erişilemedi.")); });
}

export function renderParks(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("İSPARK otoparklar", "İlçeye veya ada göre anlık boş kapasite."));

  const listBox = h("div", { class: "card-stack", style: { marginTop: "12px" } });
  let parks = [];
  let onlyOpen = true;

  const draw = (raw = "") => {
    clear(listBox);
    if (!parks.length) { listBox.appendChild(h("div", { class: "loading-row" }, "Otoparklar yükleniyor…")); return; }
    const q = fold(raw);
    const items = parks
      .filter((p) => (!onlyOpen || p.isOpen) && (!q || fold(p.parkName).includes(q) || fold(p.district).includes(q)))
      .slice(0, 60);
    if (!items.length) {
      listBox.appendChild(emptyState("park", "Otopark bulunamadı", "Farklı bir ilçe veya otopark adı deneyin."));
      return;
    }
    items.forEach((p) => {
      const cap = Number(p.capacity) || 1;
      const emp = Math.max(0, Number(p.emptyCapacity) || 0);
      const fillPct = Math.round(((cap - emp) / cap) * 100);
      const tone = !p.isOpen ? "err" : emp > 20 ? "ok" : emp > 0 ? "warn" : "err";
      listBox.appendChild(h("a", {
        class: "card",
        href: `#/map/${p.lat}/${p.lng}/${encodeURIComponent(p.parkName)}`,
        style: { display: "block" },
      },
        h("div", { style: { display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: "10px" } },
          h("div", { style: { minWidth: "0" } },
            h("div", { class: "row-title wrap" }, p.parkName),
            h("div", { class: "row-sub" }, `${p.district || "İstanbul"} · ${p.workHours || ""} · ${p.parkType || ""}`),
          ),
          h("span", { class: `pill ${tone}` }, p.isOpen ? `${emp} boş` : "Kapalı"),
        ),
        h("div", { class: "bar-track" }, h("div", { class: `bar-fill ${tone}`, style: { width: `${Math.min(100, fillPct)}%` } })),
        h("div", { class: "row-sub", style: { marginTop: "6px" } }, `Toplam kapasite: ${cap}${p.freeTime ? ` · ${p.freeTime} dk ücretsiz` : ""}`),
      ));
    });
  };

  const sbox = searchBox("İlçe veya otopark adı ara…", "", (v) => draw(v));
  const openChip = h("button", {
    class: "chip active",
    type: "button",
    onclick: () => {
      onlyOpen = !onlyOpen;
      openChip.classList.toggle("active", onlyOpen);
      draw(sbox.input.value);
    },
  }, "Yalnızca açık olanlar");

  wrap.appendChild(sbox.el);
  wrap.appendChild(h("div", { class: "chips", style: { marginTop: "10px" } }, openChip));
  wrap.appendChild(listBox);

  getLive("ispark", API.ispark, 120000).then(({ data }) => {
    parks = Array.isArray(data) ? data : [];
    draw(sbox.input.value);
  }).catch(() => {
    clear(listBox);
    listBox.appendChild(infoNote("İSPARK verisine erişilemedi.", "err"));
  });
}

export function renderPharmacy(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("Nöbetçi eczaneler", "İstanbul genelinde güncel nöbetçi eczane listesi."));

  const listBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });
  let items = [];

  const draw = (raw = "") => {
    clear(listBox);
    if (!items.length) { listBox.appendChild(h("div", { class: "loading-row" }, "Eczane listesi yükleniyor…")); return; }
    const q = fold(raw);
    const hits = items
      .filter((e) => !q || fold(e.district).includes(q) || fold(e.name).includes(q) || fold(e.address).includes(q))
      .slice(0, 60);
    if (!hits.length) {
      listBox.appendChild(emptyState("pharmacy", "Eczane bulunamadı", "Farklı bir ilçe adı yazarak tekrar deneyin."));
      return;
    }
    hits.forEach((e) => {
      listBox.appendChild(h("div", { class: "card" },
        h("div", { style: { display: "flex", justifyContent: "space-between", alignItems: "flex-start", gap: "8px" } },
          h("div", { style: { minWidth: "0" } },
            h("div", { class: "row-title wrap" }, e.name || "Eczane"),
            h("span", { class: "pill accent", style: { marginTop: "6px" } }, e.district || "İstanbul"),
          ),
          e.phone ? h("a", { class: "btn tonal", href: `tel:${String(e.phone).replace(/[^+\d]/g, "")}`, style: { minHeight: "36px", padding: "0 12px", fontSize: "13px" } }, "Ara") : null,
        ),
        e.address ? h("div", { class: "row-sub wrap", style: { marginTop: "8px" } }, e.address) : null,
      ));
    });
  };

  const sbox = searchBox("İlçe veya eczane adı ara…", "", (v) => draw(v));
  wrap.appendChild(sbox.el);
  wrap.appendChild(listBox);

  getLive("pharmacy", API.pharmacy, 300000).then(({ data }) => {
    items = Array.isArray(data?.sonuc) ? data.sonuc : [];
    draw(sbox.input.value);
  }).catch(() => {
    clear(listBox);
    listBox.appendChild(infoNote("Nöbetçi eczane verisine erişilemedi.", "err"));
  });
}
