export function h(tag, attrs, ...children) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k.startsWith("on") && typeof v === "function") {
      el.addEventListener(k.slice(2), v);
    } else {
      el.setAttribute(k, v === true ? "" : String(v));
    }
  }
  for (const c of children.flat(Infinity)) {
    if (c != null && c !== false) el.append(c);
  }
  return el;
}

export function svgIcon(pathD, viewBox = "0 0 24 24") {
  const ns = "http://www.w3.org/2000/svg";
  const s = document.createElementNS(ns, "svg");
  s.setAttribute("viewBox", viewBox);
  s.setAttribute("aria-hidden", "true");
  for (const d of Array.isArray(pathD) ? pathD : [pathD]) {
    const p = document.createElementNS(ns, "path");
    p.setAttribute("d", d);
    s.appendChild(p);
  }
  return s;
}

export const ICONS = {
  search: () => {
    const ns = "http://www.w3.org/2000/svg";
    const s = document.createElementNS(ns, "svg");
    s.setAttribute("viewBox", "0 0 24 24");
    s.setAttribute("aria-hidden", "true");
    const c = document.createElementNS(ns, "circle");
    c.setAttribute("cx", "11"); c.setAttribute("cy", "11"); c.setAttribute("r", "7");
    const p = document.createElementNS(ns, "path");
    p.setAttribute("d", "M20 20l-4-4");
    s.append(c, p);
    return s;
  },
  chevron: () => svgIcon("M9 6l6 6-6 6"),
  back: () => svgIcon("M15 6l-6 6 6 6"),
  star: () => svgIcon("M12 3l2.7 5.5 6.1.9-4.4 4.3 1 6.1L12 17l-5.4 2.8 1-6.1-4.4-4.3 6.1-.9L12 3z"),
  refresh: () => svgIcon(["M3 12a9 9 0 0 1 15.3-6.4L21 8", "M21 3v5h-5", "M21 12a9 9 0 0 1-15.3 6.4L3 16", "M3 21v-5h5"]),
};

export function fold(s) {
  return String(s || "")
    .replace(/[İIı]/g, "i")
    .toLocaleLowerCase("tr")
    .replace(/ş/g, "s")
    .replace(/ğ/g, "g")
    .replace(/ü/g, "u")
    .replace(/ö/g, "o")
    .replace(/ç/g, "c");
}

export function store(key, val) {
  try {
    if (val === undefined) return JSON.parse(localStorage.getItem(key) || "null");
    localStorage.setItem(key, JSON.stringify(val));
  } catch {
    return null;
  }
}

export function istanbulNow() {
  const parts = {};
  new Intl.DateTimeFormat("en-GB", {
    timeZone: "Europe/Istanbul",
    weekday: "short",
    hour: "2-digit",
    minute: "2-digit",
    hourCycle: "h23",
  }).formatToParts(new Date()).forEach((x) => { parts[x.type] = x.value; });
  return {
    day: parts.weekday === "Sat" ? "C" : parts.weekday === "Sun" ? "P" : "I",
    min: (+parts.hour) * 60 + (+parts.minute),
  };
}

export function kmBetween(lat1, lon1, lat2, lon2) {
  const x = (lon2 - lon1) * Math.PI / 180 * Math.cos((lat1 + lat2) * Math.PI / 360);
  const y = (lat2 - lat1) * Math.PI / 180;
  return Math.sqrt(x * x + y * y) * 6371;
}

export function fmtDist(km) {
  return km < 1 ? `${Math.round(km * 1000)} m` : `${km.toFixed(1).replace(".", ",")} km`;
}

export function fmtHM(min) {
  return `${String(Math.floor(min / 60) % 24).padStart(2, "0")}:${String(min % 60).padStart(2, "0")}`;
}

export function searchBox(placeholder, value, onInput) {
  const input = h("input", {
    class: "search",
    type: "search",
    autocomplete: "off",
    autocapitalize: "off",
    spellcheck: "false",
    placeholder,
    "aria-label": placeholder,
    value: value || "",
  });
  if (onInput) input.addEventListener("input", onInput);
  return { el: h("div", { class: "search-wrap" }, ICONS.search(), input), input };
}

export function rowLink(href, code, title, sub, codeClass = "") {
  return h("li", {},
    h("a", { class: "row", href },
      code ? h("span", { class: `code ${codeClass}`.trim() }, code) : null,
      h("span", { class: "grow" },
        h("b", {}, title),
        sub ? h("span", {}, sub) : null
      ),
      h("span", { class: "chev" }, ICONS.chevron())
    )
  );
}

export function rowStatic(code, title, sub, right = null, codeClass = "") {
  return h("li", {},
    h("div", { class: "row" },
      code ? h("span", { class: `code ${codeClass}`.trim() }, code) : null,
      h("span", { class: "grow" },
        h("b", {}, title),
        sub ? h("span", {}, sub) : null
      ),
      right ? right : null
    )
  );
}

export function failNote(box, msg, retry) {
  box.replaceChildren(
    h("div", { class: "note" },
      h("p", {}, msg),
      retry ? h("button", { class: "btn", type: "button", onclick: retry }, "Yeniden dene") : null
    )
  );
}
