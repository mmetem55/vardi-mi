import { h, fold, store, istanbulNow, searchBox, rowLink, failNote, ICONS } from "../core.js";
import { loadBus, loadSchedule, loadMeta, iettSoap } from "../data.js";
import { createMap, clearMaps } from "../map.js";

function lineRow(l) {
  return rowLink(
    `#/hat/${encodeURIComponent(l[0])}`,
    l[0],
    l[1],
    `${l[2].toLocaleString("tr-TR")} km · yaklaşık ${l[3]} dk`
  );
}

export function renderLines(view, isCurrent, retry) {
  const savedQ = store("q") || "";
  const { el: searchEl, input } = searchBox("Hat kodu veya güzergah ara", savedQ);
  const examples = h("div", { class: "ex" },
    ["25G", "15F", "34", "11ÜS", "500T", "Kadıköy"].map((s) =>
      h("button", { type: "button", onclick: () => { input.value = s; input.dispatchEvent(new Event("input")); } }, s)
    )
  );
  const favBox = h("div");
  const list = h("ul", { class: "list", "aria-live": "polite" }, h("li", { class: "empty" }, "Hatlar yükleniyor…"));
  view.append(
    h("div", { class: "page-head" }, h("h1", {}, "İETT hatları")),
    h("p", { class: "muted" }, "Kayıtlı hat, güzergah ve sefer saatleri."),
    searchEl,
    examples,
    favBox,
    list
  );

  loadBus().then((d) => {
    if (!isCurrent()) return;
    function draw() {
      const q = fold(input.value.trim());
      store("q", input.value);
      const favs = store("fav") || [];
      favBox.replaceChildren();
      if (!q && favs.length) {
        favBox.append(
          h("h2", {}, "Favoriler"),
          h("ul", { class: "list" }, d.lines.filter((l) => favs.includes(l[0])).map(lineRow)),
          h("h2", {}, "Tüm hatlar")
        );
      }
      const found = d.lines
        .filter((l) => !q || fold(`${l[0]} ${l[1]}`).includes(q))
        .sort((a, b) => (q ? (fold(b[0]).startsWith(q) ? 1 : 0) - (fold(a[0]).startsWith(q) ? 1 : 0) : 0));
      list.replaceChildren(...found.slice(0, 60).map(lineRow));
      if (!found.length) {
        list.append(h("li", { class: "empty" }, "Eşleşen hat bulunamadı."));
      } else if (found.length > 60) {
        list.append(h("li", { class: "empty" }, `${found.length} hattın ilk 60'ı gösteriliyor. Aramayı daraltın.`));
      }
    }
    input.addEventListener("input", draw);
    draw();
  }).catch(() => {
    if (isCurrent()) failNote(list, "Hat verisi yüklenemedi.", retry);
  });
}

let lastLiveAt = 0;

function queryLive(code, box, mapEl) {
  if (Date.now() - lastLiveAt < 15000) {
    box.replaceChildren(h("p", { class: "muted" }, "Yeni sorgu için birkaç saniye bekleyin."));
    return;
  }
  lastLiveAt = Date.now();
  box.replaceChildren(h("p", { class: "muted" }, "Canlı araç konumu sorgulanıyor…"));
  iettSoap("FiloDurum/SeferGerceklesme.asmx", "GetHatOtoKonum_json", { HatKodu: code })
    .then((arr) => {
      if (!Array.isArray(arr)) throw new Error("Beklenmeyen yanıt");
      let count = 0;
      arr.forEach((v) => {
        const o = {};
        for (const k in v) o[k.toLowerCase()] = v[k];
        const la = parseFloat(o.enlem);
        const lo = parseFloat(o.boylam);
        if (!mapEl.map || !isFinite(la) || !isFinite(lo)) return;
        count++;
        L.circleMarker([la, lo], {
          radius: 7,
          color: "#ffffff",
          weight: 2,
          fillColor: "#1d5fd1",
          fillOpacity: 1,
        }).bindTooltip(String(o.kapino || "Araç")).addTo(mapEl.map);
      });
      box.replaceChildren(
        h("p", { class: "muted" }, count ? `${count} canlı araç haritada gösteriliyor.` : "Bu hatta şu an araç görünmüyor.")
      );
    })
    .catch(() => {
      failNote(box, "Tarayıcı güvenlik kısıtlaması (CORS) nedeniyle canlı konum doğrudan alınamadı. Android uygulamasında kullanılabilir.");
    });
}

export function renderLineDetail(view, code, isCurrent, retry) {
  const body = h("div", {}, h("p", { class: "empty" }, "Yükleniyor…"));
  view.append(body);

  loadBus().then((d) => {
    if (!isCurrent()) return;
    const info = d.lines.find((l) => l[0] === code);
    const dirs = d.routes[code] || {};
    const keys = Object.keys(dirs);
    if (!info) {
      failNote(body, "Bu hat bulunamadı.");
      return;
    }

    let dir = keys[0];
    let day = istanbulNow().day;
    const content = h("div");

    const favBtn = h("button", {
      class: "btn",
      type: "button",
      onclick: () => {
        const favs = store("fav") || [];
        const i = favs.indexOf(code);
        if (i > -1) favs.splice(i, 1);
        else favs.push(code);
        store("fav", favs);
        syncFav();
      },
    });
    function syncFav() {
      const on = (store("fav") || []).includes(code);
      favBtn.replaceChildren(ICONS.star(), on ? "Favorilerden çıkar" : "Favorilere ekle");
      favBtn.setAttribute("aria-pressed", String(on));
    }
    syncFav();

    function btnGroup(items, current, onPick) {
      return h("div", { class: "bar" },
        items.map(([k, lbl]) =>
          h("button", {
            class: "btn",
            type: "button",
            "aria-pressed": String(k === current),
            onclick: () => onPick(k),
          }, lbl)
        )
      );
    }

    function draw() {
      clearMaps();
      const pts = (dirs[dir] || [])
        .map((id) => {
          const s = d.stops[id];
          return s ? [s[0], s[1], s[2], id] : null;
        })
        .filter(Boolean);

      const mapEl = createMap(pts, "Hat güzergahı", { drawLine: true });
      const liveBox = h("div");
      const timesBox = h("div", {}, h("p", { class: "muted" }, "Sefer saatleri yükleniyor…"));

      content.replaceChildren(
        keys.length > 1
          ? btnGroup(keys.map((k) => {
              const a = dirs[k];
              const last = d.stops[a[a.length - 1]];
              return [k, `${last ? last[0] : k} yönü`];
            }), dir, (k) => { dir = k; draw(); })
          : null,
        mapEl,
        h("div", { class: "bar" },
          h("button", { class: "btn", type: "button", onclick: () => queryLive(code, liveBox, mapEl) }, "Canlı araçları sorgula")
        ),
        liveBox,
        h("h2", {}, "Planlanan seferler"),
        btnGroup([["I", "Hafta içi"], ["C", "Cumartesi"], ["P", "Pazar"]], day, (k) => { day = k; draw(); }),
        timesBox,
        h("h2", {}, `Duraklar (${pts.length})`),
        h("ul", { class: "list" }, pts.map((p, i) => rowLink(`#/durak/${p[3]}`, String(i + 1), p[0], d.stops[p[3]][3])))
      );

      Promise.all([loadSchedule(code), loadMeta()])
        .then(([sched, meta]) => {
          if (!isCurrent()) return;
          const list = (sched[day] || {})[dir] || [];
          const now = istanbulNow();
          let markedNext = false;
          if (!list.length) {
            timesBox.replaceChildren(h("p", { class: "muted" }, "Bu gün ve yön için kayıtlı sefer yok."));
            return;
          }
          timesBox.replaceChildren(
            h("div", { class: "times" },
              list.map((x) => {
                const m = (+x.slice(0, 2)) * 60 + (+x.slice(3, 5));
                let cls = "";
                if (day === now.day) {
                  if (m < now.min) cls = "past";
                  else if (!markedNext) { cls = "next"; markedNext = true; }
                }
                return h("span", { class: cls }, x);
              })
            ),
            h("p", { class: "muted" },
              `Kayıtlı tarife: ${meta.tarife.split("-").reverse().join(".")}. Saatler ilk duraktan kalkışı gösterir.`
            )
          );
        })
        .catch(() => {
          if (isCurrent()) failNote(timesBox, "Bu hat için kayıtlı sefer saati bulunamadı.");
        });
    }

    body.replaceChildren(
      h("div", { class: "bar", style: "margin-top:0" },
        h("a", { class: "btn", href: "#/hat" }, ICONS.back(), "Hatlar")
      ),
      h("h1", {}, `${code} ${info[1]}`),
      h("p", { class: "meta-row" },
        h("span", {}, `${info[2].toLocaleString("tr-TR")} km`),
        h("span", {}, `yaklaşık ${info[3]} dk`),
        info[4] ? h("span", {}, info[4]) : null
      ),
      h("div", { class: "bar" }, favBtn),
      content
    );
    draw();
  }).catch(() => {
    if (isCurrent()) failNote(body, "Hat verisi yüklenemedi.", retry);
  });
}
