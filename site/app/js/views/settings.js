/* Ayarlar — Appearance, usage toggle, full non-SOAP API debug tester & Beta info */

import { h, clear, icon, pageHead, backBtn, applyAppearance, infoNote, toast } from "../core.js";
import { API, loadMeta } from "../data.js";

const ACCENTS = [
  { id: "amber", label: "Kehribar", color: "#F2B05E" },
  { id: "coral", label: "Mercan", color: "#F28B77" },
  { id: "emerald", label: "Zümrüt", color: "#5FD3A2" },
  { id: "sky", label: "Gökyüzü", color: "#73B7F7" },
  { id: "violet", label: "Menekşe", color: "#BCA3FA" },
  { id: "rose", label: "Gül", color: "#F48FB7" },
];

const DEBUG_ENDPOINTS = [
  ["İETT Web", "Hat Durumu (GetLineStatus)", "https://iett.istanbul/tr/RouteStation/GetLineStatus?rcode=15F"],
  ["İETT Web", "Güzergâhlar (GetAllRoute)", "https://iett.istanbul/tr/RouteStation/GetAllRoute?rcode=15F"],
  ["İETT Web", "Güzergâh Çizgisi (GetRoutePinV2)", "https://iett.istanbul/tr/RouteStation/GetRoutePinV2?q=15F_G_D0"],
  ["İETT Web", "Duyurular (Homepage)", "https://iett.istanbul/tr/Announcement/GetAnnouncementForHomepage?langid=1"],
  ["İETT Web", "Durak Varış (GetStationInfo)", "https://iett.istanbul/tr/RouteStation/GetStationInfo?dcode=262541&langid=1"],
  ["İBB REST", "Metro İstanbul Hatlar", API.metroLines],
  ["İBB REST", "Metro İstanbul Sefer Durumu", API.metroStatus],
  ["İBB REST", "Metro İstanbul İstasyonlar", API.metroStations],
  ["İBB REST", "İSPARK Otopark", API.ispark],
  ["İBB REST", "Hava Kalitesi İstasyonları", API.aqiStations],
  ["İBB REST", "TKM Trafik Geçmişi (28/H)", API.tkmHistory],
  ["İBB REST", "TKM Anlık Trafik (Avr/And)", API.tkmLive],
  ["İBB REST", "TKM Trafik Duyuruları", API.tkmAnn],
  ["İBB REST", "İBB Açık Veri (CKAN)", "https://data.ibb.gov.tr/api/3/action/package_search?q=iett&rows=1"],
  ["Diğer", "Nöbetçi Eczane (TeknikZeka)", API.pharmacy],
  ["Diğer", "Deprem Status (Orhan Aydoğdu)", "https://api.orhanaydogdu.com.tr/deprem/status"],
  ["Diğer", "Deprem Veri (limit=5)", "https://api.orhanaydogdu.com.tr/deprem/?limit=5"],
  ["Diğer", "Baraj Doluluk (dolulukorani.com)", API.dams],
  ["Diğer", "Yer Arama (Photon)", `${API.photon}?q=taksim&limit=1`],
  ["Diğer", "Hava Durumu (Open-Meteo)", API.weather],
];

async function probeEndpoint(url, timeoutMs = 10000) {
  const ctrl = new AbortController();
  const timer = setTimeout(() => ctrl.abort(), timeoutMs);
  const t0 = performance.now();
  try {
    const res = await fetch(url, { signal: ctrl.signal, cache: "no-store" });
    const text = await res.text();
    const ms = Math.round(performance.now() - t0);
    const ct = res.headers.get("content-type") || "-";
    const preview = text.replace(/\s+/g, " ").trim().slice(0, 140);
    return { ok: res.ok, status: res.status, ms, bytes: text.length, ct, preview, err: null };
  } catch (e) {
    const ms = Math.round(performance.now() - t0);
    return { ok: false, status: 0, ms, bytes: 0, ct: "-", preview: "", err: `${e.name || "Error"}: ${e.message || String(e)}` };
  } finally {
    clearTimeout(timer);
  }
}

async function copyText(text) {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {}
  try {
    const ta = document.createElement("textarea");
    ta.value = text;
    ta.style.position = "fixed";
    ta.style.left = "-9999px";
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand("copy");
    ta.remove();
    return ok;
  } catch {
    return false;
  }
}

export function renderSettings(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));
  wrap.appendChild(pageHead("Ayarlar", "Görünüm tercihleri, veri kaynakları ve sürüm bilgisi."));

  /* Appearance card */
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

  /* Usage summary toggle */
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

  /* Detailed Data Sources Test & One-Tap Copy Log */
  wrap.appendChild(h("div", { class: "section-label" }, "Veri kaynakları"));
  const metaLine = h("div", { class: "row-sub", style: { marginBottom: "10px" } }, "Tarife bilgisi kontrol ediliyor…");
  loadMeta().then((m) => { metaLine.textContent = m?.tarife ? `Kayıtlı İETT tarife tarihi: ${m.tarife}` : "Kayıtlı veri hazır."; }).catch(() => { metaLine.textContent = ""; });

  const testOut = h("div", { class: "card-stack", style: { marginTop: "12px" } });
  const logBox = h("pre", { class: "debug-log", style: { display: "none" } });
  let lastLogText = "";

  const copyBtn = h("button", {
    class: "btn tonal",
    type: "button",
    style: { display: "none" },
    onclick: async () => {
      const ok = await copyText(lastLogText);
      toast(ok ? "Test günlüğü panoya kopyalandı." : "Kopyalanamadı; metni seçip kopyalayın.");
    },
  }, "Logu kopyala");

  const testBtn = h("button", {
    class: "btn primary",
    type: "button",
    onclick: async () => {
      testBtn.disabled = true;
      copyBtn.style.display = "none";
      logBox.style.display = "block";
      clear(testOut);

      const lines = [
        `Vardı mı? Beta — Tarayıcı Kaynak Testi`,
        `Tarih: ${new Date().toISOString()}`,
        `Tarayıcı: ${navigator.userAgent}`,
        `Ekran: ${window.innerWidth}x${window.innerHeight} (dpr=${window.devicePixelRatio || 1}) | Çevrimiçi: ${navigator.onLine ? "evet" : "hayır"}`,
        `Toplam uç nokta: ${DEBUG_ENDPOINTS.length} (İETT SOAP hariç)`,
        "=".repeat(64),
      ];
      logBox.textContent = lines.join("\n");

      let okCount = 0;
      let errCount = 0;
      for (let i = 0; i < DEBUG_ENDPOINTS.length; i++) {
        const [group, label, url] = DEBUG_ENDPOINTS[i];
        const idx = `${String(i + 1).padStart(2, "0")}/${DEBUG_ENDPOINTS.length}`;
        const row = h("div", { class: "setting-row", style: { padding: "6px 2px", borderBottom: "1px solid var(--outline)" } },
          h("div", { style: { minWidth: "0" } },
            h("div", { style: { fontSize: "14px", fontWeight: "500" } }, label),
            h("div", { class: "row-sub", style: { fontSize: "11px" } }, group),
          ),
          h("span", { class: "pill" }, "Sınanıyor…"),
        );
        testOut.appendChild(row);
        const pill = row.lastChild;

        const r = await probeEndpoint(url);
        if (r.ok) {
          okCount++;
          pill.className = "pill ok";
          pill.textContent = `${r.status} · ${r.ms} ms`;
          lines.push(`[${idx}] OK | ${group} | ${label}`);
          lines.push(`  URL: ${url}`);
          lines.push(`  HTTP: ${r.status} | Süre: ${r.ms} ms | Boyut: ${r.bytes} B | Tip: ${r.ct}`);
          lines.push(`  Önizleme: ${r.preview}`);
        } else {
          errCount++;
          pill.className = "pill err";
          pill.textContent = r.status ? `HTTP ${r.status}` : "Hata";
          lines.push(`[${idx}] HATA | ${group} | ${label}`);
          lines.push(`  URL: ${url}`);
          lines.push(`  HTTP: ${r.status || "-"} | Süre: ${r.ms} ms | Hata: ${r.err}`);
        }
        lastLogText = lines.join("\n");
        logBox.textContent = lastLogText;
        logBox.scrollTop = logBox.scrollHeight;
      }

      lines.push("=".repeat(64));
      lines.push(`ÖZET: ${okCount}/${DEBUG_ENDPOINTS.length} başarılı, ${errCount} hatalı`);
      lastLogText = lines.join("\n");
      logBox.textContent = lastLogText;
      logBox.scrollTop = logBox.scrollHeight;
      copyBtn.style.display = "inline-flex";
      testBtn.disabled = false;
      toast(`Test tamamlandı: ${okCount}/${DEBUG_ENDPOINTS.length} başarılı.`);
    },
  }, icon("refresh"), "Kaynakları sına");

  wrap.appendChild(h("div", { class: "card" },
    metaLine,
    infoNote("İETT canlı araç konum servisi (SOAP) tarayıcıdan erişime kapalıdır. Aşağıdaki test kalan tüm uç noktaları ayrıntılı olarak dener."),
    h("div", { class: "chips", style: { marginTop: "12px" } }, testBtn, copyBtn),
    logBox,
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
