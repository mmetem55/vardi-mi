import { clearMaps } from "./map.js";
import { renderLines, renderLineDetail } from "./views/lines.js";
import { renderStopDetail, renderNearby } from "./views/stops.js";
import { renderTransitList, renderTransitDetail } from "./views/transit.js";
import { renderCity } from "./views/city.js";
import { renderAbout } from "./views/about.js";

const view = document.getElementById("view");
let token = 0;

function toggleTheme() {
  const root = document.documentElement;
  const cur = root.getAttribute("data-theme");
  const prefersDark = matchMedia("(prefers-color-scheme: dark)").matches;
  const next = cur ? (cur === "dark" ? "light" : "dark") : (prefersDark ? "light" : "dark");
  root.setAttribute("data-theme", next);
  try { localStorage.setItem("vm-theme", next); } catch { /* noop */ }
}

const themeBtn = document.getElementById("theme-toggle");
if (themeBtn) themeBtn.addEventListener("click", toggleTheme);

function route() {
  token++;
  const currentToken = token;
  const isCurrent = () => currentToken === token;
  clearMaps();

  const parts = location.hash.replace(/^#\/?/, "").split("/");
  const section = parts[0] || "hat";
  let arg = null;
  try { arg = parts[1] ? decodeURIComponent(parts[1]) : null; } catch { arg = null; }

  view.replaceChildren();
  view.style.animation = "none";
  void view.offsetWidth;
  view.style.animation = "";

  if (section === "hat") {
    arg ? renderLineDetail(view, arg, isCurrent, route) : renderLines(view, isCurrent, route);
  } else if (section === "durak" && arg) {
    renderStopDetail(view, arg, isCurrent, route);
  } else if (section === "yakin") {
    renderNearby(view, isCurrent);
  } else if (section === "ulasim") {
    arg ? renderTransitDetail(view, arg, isCurrent, route) : renderTransitList(view, isCurrent, route);
  } else if (section === "sehir") {
    renderCity(view, isCurrent);
  } else if (section === "hakkinda") {
    renderAbout(view);
  } else {
    renderLines(view, isCurrent, route);
  }

  const activeNav = section === "durak" ? "hat" : section;
  document.querySelectorAll(".nav a").forEach((a) => {
    if (a.getAttribute("href") === `#/${activeNav}`) a.setAttribute("aria-current", "page");
    else a.removeAttribute("aria-current");
  });

  window.scrollTo(0, 0);
}

addEventListener("hashchange", route);
route();
