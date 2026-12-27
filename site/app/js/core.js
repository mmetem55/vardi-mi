/* Core DOM, icons, Turkish text folding, time & preferences helpers */

const SVG_NS = "http://www.w3.org/2000/svg";

const ICON_PATHS = {
  home: '<path d="M3 10.5 12 3l9 7.5"/><path d="M5 9.8V20a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1V9.8"/>',
  map: '<path d="M3 6l6-3 6 3 6-3v15l-6 3-6-3-6 3z"/><path d="M9 3v15M15 6v15"/>',
  star: '<path d="m12 3 2.8 5.7 6.2.9-4.5 4.4 1.1 6.2L12 17.3 6.4 20.2l1.1-6.2L3 9.6l6.2-.9z"/>',
  starFill: '<path fill="currentColor" stroke="none" d="m12 2.4 3 6.1 6.7 1-4.8 4.7 1.1 6.7L12 17.7 6 20.9l1.1-6.7L2.3 9.5l6.7-1z"/>',
  news: '<path d="M3 11v2a2 2 0 0 0 2 2h2l5 4V5L7 9H5a2 2 0 0 0-2 2z"/><path d="M16.5 8.5a5 5 0 0 1 0 7M19 6a8.5 8.5 0 0 1 0 12"/>',
  grid: '<rect x="3" y="3" width="7" height="7" rx="2"/><rect x="14" y="3" width="7" height="7" rx="2"/><rect x="3" y="14" width="7" height="7" rx="2"/><rect x="14" y="14" width="7" height="7" rx="2"/>',
  bus: '<rect x="4" y="4" width="16" height="13" rx="3"/><path d="M4 11h16M8 17v2.5M16 17v2.5M8 7.5h8"/><circle cx="8" cy="14" r=".7" fill="currentColor"/><circle cx="16" cy="14" r=".7" fill="currentColor"/>',
  stop: '<rect x="8" y="3" width="8" height="7" rx="2"/><path d="M12 10v11M9 21h6"/>',
  ferry: '<path d="M4 15l1.5-5h13L20 15"/><path d="M9 10V6h6v4M2.5 18c1.5 1.2 3 1.2 4.5 0s3-1.2 4.5 0 3 1.2 4.5 0 3-1.2 4.5 0"/>',
  minibus: '<rect x="3" y="6" width="18" height="10" rx="2.5"/><path d="M3 11h18M7 16v2M17 16v2M13 6v5"/>',
  rail: '<rect x="6" y="3" width="12" height="14" rx="3"/><path d="M6 10h12M9 17l-2 4M15 17l2 4M9.5 13.5h.01M14.5 13.5h.01"/>',
  city: '<path d="M3 21h18M5 21V9l6-3v15M11 21V5l8 3v13M8 11h.01M8 15h.01M15 11h.01M15 15h.01"/>',
  layers: '<path d="m12 3 9 5-9 5-9-5 9-5z"/><path d="m3 12 9 5 9-5M3 16.5l9 5 9-5"/>',
  park: '<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M10 16V8h3.5a2.5 2.5 0 0 1 0 5H10"/>',
  pharmacy: '<path d="M12 6v12M6 12h12"/><rect x="4" y="4" width="16" height="16" rx="4"/>',
  settings: '<circle cx="12" cy="12" r="3"/><path d="M12 3v2M12 19v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M3 12h2M19 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m20 20-3.5-3.5"/>',
  x: '<path d="M6 6l12 12M18 6 6 18"/>',
  back: '<path d="m15 18-6-6 6-6"/>',
  chev: '<path d="m9 18 6-6-6-6"/>',
  locate: '<circle cx="12" cy="12" r="3.5"/><path d="M12 2v3M12 19v3M2 12h3M19 12h3"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/>',
  traffic: '<rect x="7" y="2.5" width="10" height="19" rx="3"/><circle cx="12" cy="7" r="1.4"/><circle cx="12" cy="12" r="1.4"/><circle cx="12" cy="17" r="1.4"/>',
  water: '<path d="M12 3c4 5 7 8.4 7 12a7 7 0 0 1-14 0c0-3.6 3-7 7-12z"/>',
  quake: '<path d="M2 12h4l2.5-6 4 12 3-8 2 2H22"/>',
  info: '<circle cx="12" cy="12" r="9"/><path d="M12 11v5M12 8h.01"/>',
  check: '<path d="m5 12.5 4.5 4.5L19 7.5"/>',
  ext: '<path d="M14 4h6v6M20 4l-9 9M10 6H6a2 2 0 0 0-2 2v10a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-4"/>',
  wind: '<path d="M3 8h11a2.5 2.5 0 1 0-2.5-2.5M3 12h15a2.5 2.5 0 1 1-2.5 2.5M3 16h8"/>',
  pin: '<path d="M12 21s-7-5.7-7-11a7 7 0 0 1 14 0c0 5.3-7 11-7 11z"/><circle cx="12" cy="10" r="2.5"/>',
  refresh: '<path d="M20 11a8 8 0 1 0-2.3 5.7M20 4v7h-7"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  route: '<circle cx="6" cy="18" r="2.5"/><circle cx="18" cy="6" r="2.5"/><path d="M8.5 18H13a3 3 0 0 0 3-3V9a3 3 0 0 1 3-3"/>',
  spark: '<path d="m12 3 1.9 5.3L19 10l-5.1 1.7L12 17l-1.9-5.3L5 10l5.1-1.7z"/>',
  trash: '<path d="M3 6h18M8 6V4h8v2M6 6l1 14h10l1-14"/>',
};

export function icon(name, cls = "") {
  const svg = document.createElementNS(SVG_NS, "svg");
  svg.setAttribute("viewBox", "0 0 24 24");
  svg.setAttribute("fill", "none");
  svg.setAttribute("stroke", "currentColor");
  svg.setAttribute("stroke-width", "1.9");
  svg.setAttribute("stroke-linecap", "round");
  svg.setAttribute("stroke-linejoin", "round");
  svg.setAttribute("aria-hidden", "true");
  if (cls) svg.setAttribute("class", cls);
  svg.innerHTML = ICON_PATHS[name] || ICON_PATHS.info;
  return svg;
}

export function h(tag, attrs = null, ...children) {
  const el = document.createElement(tag);
  if (attrs) {
    for (const [k, v] of Object.entries(attrs)) {
      if (v === null || v === undefined || v === false) continue;
      if (k === "class") el.className = v;
      else if (k === "style" && typeof v === "object") Object.assign(el.style, v);
      else if (k.startsWith("on") && typeof v === "function") el.addEventListener(k.slice(2).toLowerCase(), v);
      else el.setAttribute(k, v === true ? "" : String(v));
    }
  }
  const append = (c) => {
    if (c === null || c === undefined || c === false) return;
    if (Array.isArray(c)) { c.forEach(append); return; }
    el.appendChild(c instanceof Node ? c : document.createTextNode(String(c)));
  };
  children.forEach(append);
  return el;
}

export function clear(el) {
  while (el.firstChild) el.removeChild(el.firstChild);
  return el;
}

export function fold(s) {
  return String(s || "")
    .toLocaleLowerCase("tr-TR")
    .replace(/ğ/g, "g").replace(/ü/g, "u").replace(/ş/g, "s")
    .replace(/ı/g, "i").replace(/ö/g, "o").replace(/ç/g, "c")
    .replace(/â/g, "a").replace(/î/g, "i").replace(/û/g, "u")
    .trim();
}

export function istanbulNow() {
  const now = new Date();
  const parts = new Intl.DateTimeFormat("tr-TR", {
    timeZone: "Europe/Istanbul",
    hour: "2-digit", minute: "2-digit", weekday: "short", hour12: false,
  }).formatToParts(now);
  const map = Object.fromEntries(parts.map((p) => [p.type, p.value]));
  const hour = Number(map.hour) % 24;
  const minute = Number(map.minute);
  const wd = fold(map.weekday || "");
  const dayKey = wd.startsWith("cmt") || wd.startsWith("cumartesi") ? "C" : (wd.startsWith("paz") && !wd.startsWith("pzt") && !wd.startsWith("pazartesi")) ? "P" : "I";
  return { hour, minute, mins: hour * 60 + minute, dayKey };
}

export function kmBetween(lat1, lon1, lat2, lon2) {
  const R = 6371;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLon = ((lon2 - lon1) * Math.PI) / 180;
  const a = Math.sin(dLat / 2) ** 2 + Math.cos((lat1 * Math.PI) / 180) * Math.cos((lat2 * Math.PI) / 180) * Math.sin(dLon / 2) ** 2;
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export function fmtDist(km) {
  if (!Number.isFinite(km)) return "";
  return km < 1 ? `${Math.round(km * 1000)} m` : `${km.toFixed(1).replace(".", ",")} km`;
}

export function fmtDate(iso) {
  if (!iso) return "";
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return String(iso);
  return new Intl.DateTimeFormat("tr-TR", {
    day: "2-digit", month: "short", hour: "2-digit", minute: "2-digit", timeZone: "Europe/Istanbul",
  }).format(d);
}

export function weatherLabel(code) {
  const m = {
    0: "Açık", 1: "Az bulutlu", 2: "Parçalı bulutlu", 3: "Kapalı",
    45: "Sisli", 48: "Kırağılı sis",
    51: "Hafif çisenti", 53: "Çisenti", 55: "Yoğun çisenti",
    61: "Hafif yağmur", 63: "Yağmurlu", 65: "Kuvvetli yağmur",
    71: "Hafif kar", 73: "Kar yağışlı", 75: "Yoğun kar",
    80: "Sağanak yağış", 81: "Kuvvetli sağanak", 82: "Şiddetli sağanak",
    95: "Gök gürültülü sağanak",
  };
  return m[code] || "Değişken";
}

/* Safe localStorage wrapper */
export function getJson(key, fallback) {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : fallback;
  } catch {
    return fallback;
  }
}
export function setJson(key, value) {
  try { localStorage.setItem(key, JSON.stringify(value)); } catch {}
}

/* Favourites store */
const FAV_KEY = "vm_favs_v2";
export function getFavs() {
  return getJson(FAV_KEY, { lines: [], stops: [], transit: [] });
}
export function isFav(type, id) {
  const f = getFavs();
  return (f[type] || []).some((x) => String(x.id) === String(id));
}
export function toggleFav(type, item) {
  const f = getFavs();
  const list = f[type] || [];
  const idx = list.findIndex((x) => String(x.id) === String(item.id));
  let added = false;
  if (idx >= 0) list.splice(idx, 1);
  else { list.unshift(item); added = true; }
  f[type] = list;
  setJson(FAV_KEY, f);
  toast(added ? "Favorilere eklendi." : "Favorilerden çıkarıldı.");
  return added;
}

/* Theme & Accent preferences (matches SettingsScreen.kt) */
export function applyAppearance() {
  const mode = localStorage.getItem("vm_theme_mode") || "dark";
  const amoled = localStorage.getItem("vm_amoled") !== "0";
  const accent = localStorage.getItem("vm_accent") || "amber";
  const dark = mode === "dark" || (mode === "system" && window.matchMedia("(prefers-color-scheme: dark)").matches);
  document.documentElement.dataset.theme = dark ? "dark" : "light";
  document.documentElement.dataset.amoled = amoled ? "1" : "0";
  document.documentElement.dataset.accent = accent;
  const meta = document.getElementById("theme-color-meta");
  if (meta) meta.content = dark ? (amoled ? "#000000" : "#111317") : "#ffffff";
  window.dispatchEvent(new CustomEvent("vm:theme", { detail: { dark, amoled, accent, mode } }));
}

export function toast(msg) {
  const host = document.getElementById("toast-host");
  if (!host) return;
  const el = h("div", { class: "toast" }, msg);
  host.appendChild(el);
  setTimeout(() => el.remove(), 2400);
}

/* Reusable UI builders */
export function pageHead(title, sub = "", right = null) {
  return h("div", { class: "page-head" },
    h("div", {},
      h("h1", { class: "page-title" }, title),
      sub ? h("p", { class: "page-sub" }, sub) : null,
    ),
    right,
  );
}

export function backBtn(label = "Geri", fallbackHash = "#/") {
  return h("button", {
    class: "back-btn",
    type: "button",
    onclick: () => {
      if (history.length > 1) history.back();
      else location.hash = fallbackHash;
    },
  }, icon("back"), h("span", {}, label));
}

export function searchBox(placeholder, value = "", onInput = null, onSubmit = null) {
  const inp = h("input", {
    class: "search-input",
    type: "search",
    placeholder,
    value,
    autocomplete: "off",
    "aria-label": placeholder,
  });
  const clr = h("button", {
    class: "search-clear",
    type: "button",
    "aria-label": "Aramayı temizle",
    style: { display: value ? "inline-flex" : "none" },
    onclick: () => {
      inp.value = "";
      clr.style.display = "none";
      inp.focus();
      if (onInput) onInput("");
    },
  }, icon("x"));
  inp.addEventListener("input", () => {
    clr.style.display = inp.value ? "inline-flex" : "none";
    if (onInput) onInput(inp.value);
  });
  if (onSubmit) {
    inp.addEventListener("keydown", (e) => {
      if (e.key === "Enter") { e.preventDefault(); onSubmit(inp.value); }
    });
  }
  const wrap = h("div", { class: "search-wrap" }, icon("search", "s-icon"), inp, clr);
  return { el: wrap, input: inp };
}

export function menuRow({ iconName, title, sub, href, onclick, badge, badgeCls = "", tone = "" }) {
  const tag = href ? "a" : "button";
  const attrs = href ? { class: "menu-row", href } : { class: "menu-row", type: "button", onclick };
  const leading = badge
    ? h("span", { class: `code-badge ${badgeCls}` }, badge)
    : h("span", { class: `icon-circle ${tone}` }, icon(iconName || "info"));
  return h(tag, attrs,
    leading,
    h("div", { class: "row-body" },
      h("div", { class: "row-title" }, title),
      sub ? h("div", { class: "row-sub" }, sub) : null,
    ),
    h("span", { class: "row-chev" }, icon("chev")),
  );
}

export function emptyState(iconName, title, desc, action = null) {
  return h("div", { class: "empty" },
    icon(iconName),
    h("h3", {}, title),
    desc ? h("p", {}, desc) : null,
    action ? h("div", { style: { marginTop: "14px" } }, action) : null,
  );
}

export function infoNote(text, tone = "") {
  return h("div", { class: `note ${tone}` }, icon("info"), h("span", {}, text));
}

/* Local-only usage counters for Özetim (matches Android Wrapped feature) */
const USAGE_KEY = "vm_usage_v1";
export function isUsageEnabled() {
  return localStorage.getItem("vm_usage_enabled") !== "0";
}
export function trackUsage(type, id, name) {
  if (!isUsageEnabled() || !id) return;
  const u = getJson(USAGE_KEY, { lines: {}, stops: {}, transit: {}, total: 0 });
  const bucket = u[type] || (u[type] = {});
  const cur = bucket[id] || { id, name: name || id, n: 0 };
  cur.n += 1;
  cur.name = name || cur.name;
  cur.at = Date.now();
  bucket[id] = cur;
  u.total = (u.total || 0) + 1;
  setJson(USAGE_KEY, u);
}
export function getUsage() {
  return getJson(USAGE_KEY, { lines: {}, stops: {}, transit: {}, total: 0 });
}
export function clearUsage() {
  try { localStorage.removeItem(USAGE_KEY); } catch {}
}
