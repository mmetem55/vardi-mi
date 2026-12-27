import { h, kmBetween, fmtDist, searchBox, rowLink, failNote, ICONS } from "../core.js";
import { loadBus, fetchJson, API } from "../data.js";
import { createMap } from "../map.js";

export function renderStopDetail(view, id, isCurrent, retry) {
  const body = h("div", {}, h("p", { class: "empty" }, "Yükleniyor…"));
  view.append(body);

  loadBus().then((d) => {
    if (!isCurrent()) return;
    const s = d.stops[id];
    if (!s) {
      failNote(body, "Durak bulunamadı.");
      return;
    }
    const passing = Object.keys(d.routes).filter((c) =>
      Object.keys(d.routes[c]).some((k) => d.routes[c][k].includes(id))
    );

    body.replaceChildren(
      h("div", { class: "bar", style: "margin-top:0" },
        h("a", { class: "btn", href: "#/yakin" }, ICONS.back(), "Yakınımda")
      ),
      h("h1", {}, s[0]),
      h("p", { class: "muted" }, [s[3], s[4] ? `${s[4]} yönü` : ""].filter(Boolean).join(" · ")),
      createMap([[s[0], s[1], s[2]]], "Durağın konumu"),
      h("div", { class: "bar" },
        h("a", {
          class: "btn main",
          href: `https://www.google.com/maps/dir/?api=1&travelmode=walking&destination=${s[1]},${s[2]}`,
          target: "_blank",
          rel: "noopener",
        }, "Yürüyüş tarifi al")
      ),
      h("h2", {}, `Bu duraktan geçen hatlar (${passing.length})`),
      h("ul", { class: "list" },
        d.lines
          .filter((l) => passing.includes(l[0]))
          .map((l) => rowLink(`#/hat/${encodeURIComponent(l[0])}`, l[0], l[1], `${l[2].toLocaleString("tr-TR")} km · yaklaşık ${l[3]} dk`))
      )
    );
  }).catch(() => {
    if (isCurrent()) failNote(body, "Durak verisi yüklenemedi.", retry);
  });
}

export function renderNearby(view, isCurrent) {
  const out = h("div");
  const placeOut = h("ul", { class: "list" });

  let timer = null;
  const { el: searchEl, input } = searchBox("Yer veya semt ara (Photon)");
  input.addEventListener("input", () => {
    clearTimeout(timer);
    const q = input.value.trim();
    if (q.length < 2) { placeOut.replaceChildren(); return; }
    timer = setTimeout(() => {
      placeOut.replaceChildren(h("li", { class: "empty" }, "Aranıyor…"));
      const url = `${API.photon}?q=${encodeURIComponent(q + " Istanbul")}&limit=6`;
      fetchJson(url).then(({ data }) => {
        if (!isCurrent()) return;
        const feats = data.features || [];
        if (!feats.length) {
          placeOut.replaceChildren(h("li", { class: "empty" }, "Eşleşen yer bulunamadı."));
          return;
        }
        placeOut.replaceChildren(...feats.map((f) => {
          const p = f.properties || {};
          const [lo, la] = f.geometry.coordinates;
          const label = p.name || p.street || "Konum";
          const sub = [p.district, p.city || p.county].filter(Boolean).join(", ");
          return h("li", {},
            h("button", {
              class: "row",
              type: "button",
              onclick: () => showNearestAt(la, lo, label),
            },
              h("span", { class: "grow" }, h("b", {}, label), sub ? h("span", {}, sub) : null),
              h("span", { class: "chev" }, ICONS.chevron())
            )
          );
        }));
      }).catch(() => {
        if (isCurrent()) failNote(placeOut, "Yer arama şu an yanıt vermiyor.");
      });
    }, 280);
  });

  function showNearestAt(la, lo, title) {
    out.replaceChildren(h("p", { class: "empty" }, "En yakın duraklar hesaplanıyor…"));
    loadBus().then((d) => {
      if (!isCurrent()) return;
      const near = Object.keys(d.stops)
        .map((id) => {
          const s = d.stops[id];
          return { id, s, k: kmBetween(la, lo, s[1], s[2]) };
        })
        .sort((a, b) => a.k - b.k)
        .slice(0, 15);
      out.replaceChildren(
        h("h2", {}, `${title} çevresindeki duraklar`),
        createMap(near.map((x) => [x.s[0], x.s[1], x.s[2]]), "Yakındaki duraklar"),
        h("ul", { class: "list" },
          near.map((x) => rowLink(`#/durak/${x.id}`, fmtDist(x.k), x.s[0], x.s[4] ? `${x.s[4]} yönü` : x.s[3]))
        )
      );
    }).catch(() => {
      if (isCurrent()) failNote(out, "Durak verisi yüklenemedi.");
    });
  }

  function locateMe() {
    out.replaceChildren(h("p", { class: "empty" }, "Konum alınıyor…"));
    if (!navigator.geolocation) {
      failNote(out, "Tarayıcınız konum özelliğini desteklemiyor.");
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (pos) => showNearestAt(pos.coords.latitude, pos.coords.longitude, "Konumunuz"),
      () => failNote(out, "Konum alınamadı. Tarayıcı izinlerini kontrol edin veya yukarıdan yer arayın.", locateMe),
      { enableHighAccuracy: true, timeout: 12000 }
    );
  }

  view.append(
    h("h1", {}, "Yakınımda"),
    h("p", { class: "muted" }, "Konumunuz yalnızca tarayıcınızda işlenir. İsterseniz yer arayarak çevredeki durakları listeleyebilirsiniz."),
    h("div", { class: "bar" },
      h("button", { class: "btn main", type: "button", onclick: locateMe }, "Konumumu kullan")
    ),
    searchEl,
    placeOut,
    out
  );
}
