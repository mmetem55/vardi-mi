/* Ayarlar — Mirrors Android SettingsScreen.kt (Appearance, data check & Beta info) */

import { h, clear, icon, pageHead, backBtn, applyAppearance, infoNote } from "../core.js";
import { API, fetchJson, loadMeta } from "../data.js";

const ACCENTS = [
  { id: "amber", label: "Kehribar", color: "#F2B05E" },
  { id: "coral", label: "Mercan", color: "#F28B77" },
  { id: "emerald", label: "Zümrüt", color: "#5FD3A2" },
  { id: "sky", label: "Gökyüzü", color: "#73B7F7" },
  { id: "violet", label: "Menekşe", color: "#BCA3FA" },
  { id: "rose", label: "Gül", color: "#F48FB7" },
];

export function renderSettings(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("Ayarlar", "Görünüm tercihleri, veri kaynakları ve sürüm bilgisi."));

  /* Appearance card (matches SettingsScreen.kt) */
  wrap.appendChild(h("div", { class: "section-label" }, "Görünüm"));
  const mode = localStorage.getItem("vm_theme_mode") || "dark";
  const amoled = localStorage.getItem("vm_amoled") !== "0";
  const accent = localStorage.getItem("vm_accent") || "amber";

  const modeBtns = [];
  const modeSeg = h("div", { class: "segmented" },
    [["system", "Sistem"], ["light", "Açık"], ["dark", "Koyu"]].map(([val, lbl]) => {
      const b = h("button", {
        type: "button",
        class: mode === val ? "active" : "",
        onclick: () => {
          localStorage.setItem("vm_theme_mode", val);
          modeBtns.forEach((x) => x.el.classList.toggle("active", x.val === val));
          applyAppearance();
        },
      }, lbl);
      modeBtns.push({ val, el: b });
      return b;
    }),
  );

  const amoledSwitch = h("button", {
    class: "switch",
    type: "button",
    role: "switch",
    "aria-checked": amoled ? "true" : "false",
    "aria-label": "AMOLED siyah",
    onclick: () => {
      const next = amoledSwitch.getAttribute("aria-checked") !== "true";
      amoledSwitch.setAttribute("aria-checked", next ? "true" : "false");
      localStorage.setItem("vm_amoled", next ? "1" : "0");
      applyAppearance();
    },
  });

  const swBtns = [];
  const swatches = h("div", { class: "swatches" },
    ACCENTS.map((a) => {
      const b = h("button", {
        class: `swatch ${accent === a.id ? "active" : ""}`,
        type: "button",
        "aria-label": a.label,
        title: a.label,
        style: { background: a.color },
        onclick: () => {
          localStorage.setItem("vm_accent", a.id);
          swBtns.forEach((x) => x.el.classList.toggle("active", x.id === a.id));
          applyAppearance();
        },
      });
      swBtns.push({ id: a.id, el: b });
      return b;
    }),
  );

  wrap.appendChild(h("div", { class: "card" },
    h("div", { style: { fontWeight: "600", marginBottom: "8px" } }, "Tema"),
    modeSeg,
    h("div", { class: "setting-row", style: { marginTop: "14px" } },
      h("div", {},
        h("div", { style: { fontWeight: "600" } }, "AMOLED siyah"),
        h("div", { class: "row-sub" }, "Koyu temada tam siyah arka plan kullanır."),
      ),
      amoledSwitch,
    ),
    h("div", { style: { marginTop: "14px" } },
      h("div", { style: { fontWeight: "600" } }, "Vurgu rengi"),
      swatches,
    ),
  ));

  /* Usage summary toggle (matches SettingsScreen.kt) */
  wrap.appendChild(h("div", { class: "section-label" }, "Özet"));
  const usageOn = localStorage.getItem("vm_usage_enabled") !== "0";
  const usageSwitch = h("button", {
    class: "switch",
    type: "button",
    role: "switch",
    "aria-checked": usageOn ? "true" : "false",
    "aria-label": "Özetim sayacı",
    onclick: () => {
      const next = usageSwitch.getAttribute("aria-checked") !== "true";
      usageSwitch.setAttribute("aria-checked", next ? "true" : "false");
      localStorage.setItem("vm_usage_enabled", next ? "1" : "0");
    },
  });
  wrap.appendChild(h("div", { class: "card" },
    h("div", { class: "setting-row" },
      h("div", {},
        h("div", { style: { fontWeight: "600" } }, "Aylık ve yıllık özetler"),
        h("div", { class: "row-sub" }, "Hat ve durak kullanımını yalnızca bu cihazda sayar."),
      ),
      usageSwitch,
    ),
  ));

  /* Live Data Sources check */
  wrap.appendChild(h("div", { class: "section-label" }, "Veri kaynakları"));
  const metaLine = h("div", { class: "row-sub", style: { marginBottom: "10px" } }, "Tarife bilgisi kontrol ediliyor…");
  loadMeta().then((m) => { metaLine.textContent = m?.tarife ? `Kayıtlı İETT tarife tarihi: ${m.tarife}` : "Kayıtlı veri hazır."; }).catch(() => { metaLine.textContent = ""; });

  const testOut = h("div", { class: "card-stack", style: { marginTop: "12px" } });
  const testBtn = h("button", {
    class: "btn primary",
    type: "button",
    onclick: async () => {
      testBtn.disabled = true;
      clear(testOut);
      const checks = [
        ["Hava durumu", API.weather],
        ["TKM anlık trafik", API.tkmLive],
        ["TKM trafik duyuruları", API.tkmAnn],
        ["Metro İstanbul sefer durumu", API.metroStatus],
        ["İSPARK otoparklar", API.ispark],
        ["Hava kalitesi istasyonları", API.aqiStations],
        ["Baraj doluluğu", API.dams],
        ["Kandilli deprem verisi", API.quakes],
        ["Nöbetçi eczaneler", API.pharmacy],
        ["Yer arama", `${API.photon}?q=taksim&limit=1`],
      ];
      for (const [label, url] of checks) {
        const row = h("div", { class: "setting-row", style: { padding: "6px 2px", borderBottom: "1px solid var(--outline)" } },
          h("span", { style: { fontSize: "14px" } }, label),
          h("span", { class: "pill" }, "Sınanıyor…"),
        );
        testOut.appendChild(row);
        const pill = row.lastChild;
        try {
          const r = await fetchJson(url, 8000);
          pill.className = "pill ok";
          pill.textContent = `${r.ms} ms`;
        } catch {
          pill.className = "pill err";
          pill.textContent = "Hata";
        }
      }
      testBtn.disabled = false;
    },
  }, icon("refresh"), "Kaynakları sına");

  wrap.appendChild(h("div", { class: "card" },
    metaLine,
    infoNote("İETT canlı araç konum servisi tarayıcılardan doğrudan erişime kapalıdır. Hat güzergâhları ve sefer saatleri güncel kayıttan sunulur."),
    h("div", { style: { marginTop: "12px" } }, testBtn),
    testOut,
  ));

  /* About card */
  wrap.appendChild(h("div", { class: "section-label" }, "Hakkında"));
  wrap.appendChild(h("div", { class: "card" },
    h("div", { style: { display: "flex", alignItems: "center", gap: "10px", marginBottom: "8px" } },
      h("strong", { style: { fontSize: "18px" } }, "Vardı mı?"),
      h("span", { class: "beta-pill" }, "Beta"),
    ),
    h("div", { class: "row-sub wrap" }, "İstanbul toplu taşıma hatları, durakları, sefer saatleri ve canlı şehir bilgileri için açık kaynaklı arayüz. Favoriler ve görünüm tercihleri yalnızca bu cihazda saklanır."),
    h("div", { class: "chips", style: { marginTop: "14px" } },
      h("a", { class: "btn tonal", href: "https://github.com/mmetem55/vardi-mi", target: "_blank", rel: "noopener" }, icon("ext"), "GitHub"),
      h("a", { class: "btn", href: "../privacy/" }, "Gizlilik"),
      h("a", { class: "btn", href: "../terms/" }, "Kullanım şartları"),
    ),
  ));
}
