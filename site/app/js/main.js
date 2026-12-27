/* Vardı mı? Beta — Hash router & navigation shell */

import { applyAppearance, clear, icon, h } from "./core.js";
import { renderHome } from "./views/home.js";
import { renderMapView } from "./views/map.js";
import { renderFavorites } from "./views/favorites.js";
import { renderNews } from "./views/news.js";
import { renderMore } from "./views/more.js";
import { renderLines, renderLineDetail } from "./views/lines.js";
import { renderStops, renderStopDetail } from "./views/stops.js";
import { renderTransit } from "./views/transit.js";
import { renderCity, renderParks, renderPharmacy } from "./views/city.js";
import { renderSettings } from "./views/settings.js";
import { renderRoute } from "./views/route.js";
import { renderWrapped } from "./views/wrapped.js";

const NAV_ITEMS = [
  { id: "home", label: "Ana sayfa", icon: "home", href: "#/" },
  { id: "map", label: "Harita", icon: "map", href: "#/map" },
  { id: "fav", label: "Favoriler", icon: "star", href: "#/fav" },
  { id: "news", label: "Duyurular", icon: "news", href: "#/news" },
  { id: "more", label: "Daha fazla", icon: "grid", href: "#/more" },
];

function initBrandMarks() {
  document.querySelectorAll(".brand-mark").forEach((el) => {
    clear(el);
    el.appendChild(icon("bus"));
  });
}

function initNav() {
  const rail = document.getElementById("rail-nav");
  const bottom = document.getElementById("bottom-nav");
  clear(rail);
  clear(bottom);
  NAV_ITEMS.forEach((it) => {
    rail.appendChild(
      h("a", { class: "rail-item", href: it.href, "data-nav": it.id },
        icon(it.icon),
        h("span", {}, it.label),
      ),
    );
    bottom.appendChild(
      h("a", { class: "bnav-item", href: it.href, "data-nav": it.id },
        h("span", { class: "nav-pill" }, icon(it.icon)),
        h("span", { class: "label" }, it.label),
      ),
    );
  });
}

function activeNavFor(path) {
  if (path === "/" || path === "") return "home";
  if (path.startsWith("/map")) return "map";
  if (path.startsWith("/fav")) return "fav";
  if (path.startsWith("/news")) return "news";
  return "more";
}

function syncNav(path) {
  const id = activeNavFor(path);
  document.querySelectorAll("[data-nav]").forEach((el) => {
    const active = el.getAttribute("data-nav") === id;
    el.classList.toggle("active", active);
    if (active) el.setAttribute("aria-current", "page");
    else el.removeAttribute("aria-current");
  });
}

function syncTopbarActions(path) {
  const box = document.getElementById("topbar-actions");
  if (!box) return;
  clear(box);
  if (path !== "/settings") {
    box.appendChild(
      h("a", { class: "icon-btn", href: "#/settings", "aria-label": "Ayarlar" }, icon("settings")),
    );
  }
}

let cleanup = null;

function route() {
  if (cleanup) {
    try { cleanup(); } catch {}
    cleanup = null;
  }
  const raw = location.hash.slice(1) || "/";
  const path = raw.startsWith("/") ? raw : `/${raw}`;
  const parts = path.split("/").filter(Boolean).map(decodeURIComponent);
  const main = document.getElementById("main");
  const isMap = parts[0] === "map";
  document.body.classList.toggle("is-map", isMap);
  syncNav(path);
  syncTopbarActions(path);

  clear(main);
  if (!isMap) window.scrollTo(0, 0);

  let ret = null;
  if (parts.length === 0) {
    ret = renderHome(main);
  } else if (parts[0] === "map") {
    ret = renderMapView(main, parts.slice(1));
  } else if (parts[0] === "fav") {
    ret = renderFavorites(main);
  } else if (parts[0] === "news") {
    ret = renderNews(main);
  } else if (parts[0] === "more") {
    ret = renderMore(main);
  } else if (parts[0] === "lines" && parts[1]) {
    ret = renderLineDetail(main, parts[1]);
  } else if (parts[0] === "lines") {
    ret = renderLines(main);
  } else if (parts[0] === "stops" && parts[1]) {
    ret = renderStopDetail(main, parts[1]);
  } else if (parts[0] === "stops") {
    ret = renderStops(main);
  } else if (parts[0] === "transit") {
    ret = renderTransit(main, parts[1] || "f", parts[2] || null);
  } else if (parts[0] === "city") {
    ret = renderCity(main);
  } else if (parts[0] === "parks") {
    ret = renderParks(main);
  } else if (parts[0] === "pharmacy") {
    ret = renderPharmacy(main);
  } else if (parts[0] === "route") {
    ret = renderRoute(main);
  } else if (parts[0] === "wrapped") {
    ret = renderWrapped(main);
  } else if (parts[0] === "settings") {
    ret = renderSettings(main);
  } else {
    ret = renderHome(main);
  }
  if (typeof ret === "function") cleanup = ret;
}

initNav();
applyAppearance();
window.addEventListener("hashchange", route);
window.matchMedia("(prefers-color-scheme: dark)").addEventListener("change", () => {
  if ((localStorage.getItem("vm_theme_mode") || "dark") === "system") applyAppearance();
});
route();
