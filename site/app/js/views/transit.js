import { h, fold, store, istanbulNow, fmtHM, searchBox, rowLink, rowStatic, failNote, ICONS } from "../core.js";
import { loadTransit } from "../data.js";
import { createMap, clearMaps } from "../map.js";

const MODES = { f: "Vapur", b: "Minibüs", r: "Banliyö" };

function computeDepartures(dir, day) {
  const bit = day === "C" ? 5 : day === "P" ? 6 : 0;
  const set = new Set();
  (dir.sv || []).forEach((s) => {
    if ((s[0] >> bit) & 1) {
      (s[1] || []).forEach((w) => {
        if (w[2] <= 0) set.add(w[0]);
        else for (let x = w[0]; x <= w[1]; x += w[2]) set.add(x);
      });
    }
  });
  return [...set].sort((a, b) => a - b);
}

export function renderTransitList(view, isCurrent, retry) {
  let mode = store("mode") || "f";
  const bar = h("div", { class: "bar" });
  const { el: searchEl, input } = searchBox("Hat veya bölge ara");
  const list = h("ul", { class: "list" }, h("li", { class: "empty" }, "Yükleniyor…"));

  view.append(
    h("h1", {}, "Vapur, minibüs ve banliyö"),
    h("p", { class: "muted" }, "Kayıtlı sefer tarifeleri ve durak sıraları."),
    bar,
    searchEl,
    list
  );

  loadTransit().then((d) => {
    if (!isCurrent()) return;
    function draw() {
      bar.replaceChildren(...Object.entries(MODES).map(([m, lbl]) =>
        h("button", {
          class: "btn",
          type: "button",
          "aria-pressed": String(m === mode),
          onclick: () => { mode = m; store("mode", m); draw(); },
        }, lbl)
      ));
      const q = fold(input.value.trim());
      const found = d.routes.filter((r) => r.m === mode && (!q || fold(`${r.n} ${r.g || ""} ${r.a || ""}`).includes(q)));
      list.replaceChildren(...found.slice(0, 60).map((r) =>
        rowLink(
          `#/ulasim/${r.id}`,
          mode === "r" ? r.n : null,
          mode === "f" ? (r.g || r.n) : r.n,
          mode === "f" ? r.a : (r.g || "")
        )
      ));
      if (!found.length) list.append(h("li", { class: "empty" }, "Eşleşen hat bulunamadı."));
      else if (found.length > 60) list.append(h("li", { class: "empty" }, `${found.length} hattın ilk 60'ı gösteriliyor.`));
    }
    input.addEventListener("input", draw);
    draw();
  }).catch(() => {
    if (isCurrent()) failNote(list, "Ulaşım verisi yüklenemedi.", retry);
  });
}

export function renderTransitDetail(view, id, isCurrent, retry) {
  const body = h("div", {}, h("p", { class: "empty" }, "Yükleniyor…"));
  view.append(body);

  loadTransit().then((d) => {
    if (!isCurrent()) return;
    const r = d.routes.find((x) => String(x.id) === String(id));
    if (!r) {
      failNote(body, "Hat bulunamadı.");
      return;
    }
    let di = 0;
    let day = istanbulNow().day;

    function btnGroup(items, cur, pick) {
      return h("div", { class: "bar" },
        items.map(([k, lbl]) =>
          h("button", { class: "btn", type: "button", "aria-pressed": String(k === cur), onclick: () => { pick(k); draw(); } }, lbl)
        )
      );
    }

    function draw() {
      clearMaps();
      const dir = r.d[di];
      const now = istanbulNow();
      let markedNext = false;
      const list = computeDepartures(dir, day);
      const pts = dir.s.map((s) => {
        const x = d.stops[s];
        return x ? [x[0], x[1], x[2]] : null;
      });

      body.replaceChildren(
        h("div", { class: "bar", style: "margin-top:0" },
          h("a", { class: "btn", href: "#/ulasim" }, ICONS.back(), "Liste")
        ),
        h("h1", {}, r.m === "f" ? (r.g || r.n) : r.n),
        h("p", { class: "muted" }, r.m === "f" ? r.a : (r.g || "")),
        r.d.length > 1 ? btnGroup(r.d.map((x, i) => [i, `${x.h} yönü`]), di, (v) => { di = v; }) : null,
        btnGroup([["I", "Hafta içi"], ["C", "Cumartesi"], ["P", "Pazar"]], day, (v) => { day = v; }),
        list.length
          ? h("div", { class: "times" },
              list.map((m) => {
                let cls = "";
                if (day === now.day) {
                  if (m < now.min) cls = "past";
                  else if (!markedNext) { cls = "next"; markedNext = true; }
                }
                return h("span", { class: cls }, fmtHM(m));
              })
            )
          : h("p", { class: "muted" }, "Bu gün için kayıtlı sefer yok."),
        createMap(pts.filter(Boolean), "Güzergah durakları", { drawLine: true }),
        h("h2", {}, `Duraklar (${pts.filter(Boolean).length})`),
        h("ul", { class: "list" },
          pts.map((p, i) => (p ? rowStatic(`+${dir.o[i]} dk`, p[0]) : null))
        )
      );
    }
    draw();
  }).catch(() => {
    if (isCurrent()) failNote(body, "Veri yüklenemedi.", retry);
  });
}
