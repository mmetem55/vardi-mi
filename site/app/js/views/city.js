import { h, fold, kmBetween, searchBox, rowStatic, failNote } from "../core.js";
import { fetchJson, API } from "../data.js";

const WX = ["Açık", "Bulutlu", "Sisli", "Çiseleme", "Yağmurlu", "Karlı", "Sağanak", "Gök gürültülü"];
const wxLabel = (c) => WX[c === 0 ? 0 : c <= 3 ? 1 : c <= 48 ? 2 : c <= 57 ? 3 : c <= 67 ? 4 : c <= 77 ? 5 : c <= 86 ? 6 : 7];

function section(title, source, loader) {
  const box = h("div", {}, h("p", { class: "muted" }, "Yükleniyor…"));
  const el = h("section", { class: "sec-block" },
    h("div", { class: "sec-head" },
      h("h2", {}, title),
      h("span", { class: "src-lbl" }, source)
    ),
    box
  );
  function run() {
    box.replaceChildren(h("p", { class: "muted" }, "Yükleniyor…"));
    loader(box, run);
  }
  run();
  return el;
}

export function renderCity(view, isCurrent) {
  view.append(
    h("h1", {}, "Şehir bilgileri"),
    h("p", { class: "muted" }, "İstanbul için canlı kamu verileri.")
  );

  /* 1. Weather — Open-Meteo */
  view.append(section("Hava durumu", "Open-Meteo", (box, retry) => {
    fetchJson(API.weather).then(({ data }) => {
      if (!isCurrent()) return;
      const c = data.current;
      box.replaceChildren(
        h("div", { class: "metric-pair" },
          h("div", { class: "metric" }, h("b", {}, `${Math.round(c.temperature_2m)}°`), h("span", {}, wxLabel(c.weather_code))),
          h("div", { class: "metric" }, h("b", {}, `${Math.round(c.apparent_temperature)}°`), h("span", {}, "Hissedilen")),
          h("div", { class: "metric" }, h("b", {}, `%${Math.round(c.relative_humidity_2m)}`), h("span", {}, "Nem")),
          h("div", { class: "metric" }, h("b", {}, `${Math.round(c.wind_speed_10m)} km/s`), h("span", {}, "Rüzgâr"))
        )
      );
    }).catch(() => { if (isCurrent()) failNote(box, "Hava durumu alınamadı.", retry); });
  }));

  /* 2. Traffic Live (Europe / Asia) — TKM TrafficIndex_Sc1_Cont with history fallback */
  view.append(section("Anlık trafik yoğunluğu", "İBB TKM", (box, retry) => {
    fetchJson(API.tkmLive)
      .then(({ data }) => {
        if (!isCurrent()) return;
        box.replaceChildren(
          h("div", { class: "metric-pair" },
            h("div", { class: "metric" }, h("b", {}, `%${data.TI}`), h("span", {}, "İstanbul genel")),
            h("div", { class: "metric" }, h("b", {}, `%${data.TI_Av}`), h("span", {}, "Avrupa yakası")),
            h("div", { class: "metric" }, h("b", {}, `%${data.TI_An}`), h("span", {}, "Anadolu yakası"))
          )
        );
      })
      .catch(() => {
        fetchJson(API.tkmHistory)
          .then(({ data }) => {
            if (!isCurrent()) return;
            const list = data.filter((x) => x.TrafficIndex >= 0).sort((a, b) => (a.TrafficIndexDate < b.TrafficIndexDate ? -1 : 1));
            const last = list[list.length - 1];
            box.replaceChildren(
              h("div", { class: "metric-pair" },
                h("div", { class: "metric" }, h("b", {}, `%${last.TrafficIndex}`), h("span", {}, `Saat ${last.TrafficIndexDate.slice(11, 16)}`))
              )
            );
          })
          .catch(() => { if (isCurrent()) failNote(box, "Trafik bilgisi tarayıcıdan alınamadı.", retry); });
      });
  }));

  /* 3. Traffic announcements — TKM CurrentAnnouncement */
  view.append(section("Trafik duyuruları", "İBB TKM", (box, retry) => {
    fetchJson(API.tkmAnn).then(({ data }) => {
      if (!isCurrent()) return;
      const items = Array.isArray(data) ? data.slice(0, 6) : [];
      if (!items.length) {
        box.replaceChildren(h("p", { class: "muted" }, "Aktif trafik duyurusu yok."));
        return;
      }
      box.replaceChildren(
        h("ul", { class: "list" },
          items.map((x) => rowStatic(null, x.Metin || x.MetinIng || "Duyuru"))
        )
      );
    }).catch(() => { if (isCurrent()) failNote(box, "Trafik duyuruları alınamadı.", retry); });
  }));

  /* 4. Metro İstanbul service statuses */
  view.append(section("Metro sefer durumu", "Metro İstanbul", (box, retry) => {
    fetchJson(API.metroStatus).then(({ data }) => {
      if (!isCurrent()) return;
      const rows = (data.Data || []).filter((x) => x.IsActive && x.Description);
      if (!rows.length) {
        box.replaceChildren(h("p", { class: "muted" }, "Tüm hatlarda seferler normal görünüyor."));
        return;
      }
      box.replaceChildren(
        h("ul", { class: "list" },
          rows.slice(0, 8).map((x) => rowStatic(x.LineName || "Hat", x.Description))
        )
      );
    }).catch(() => { if (isCurrent()) failNote(box, "Metro sefer durumu alınamadı.", retry); });
  }));

  /* 5. İSPARK parking search */
  view.append(section("Otopark boş yer", "İSPARK", (box, retry) => {
    fetchJson(API.ispark).then(({ data }) => {
      if (!isCurrent()) return;
      const { el: searchEl, input } = searchBox("İlçe veya otopark adı");
      const ul = h("ul", { class: "list" });
      function draw() {
        const q = fold(input.value);
        const found = data
          .filter((p) => !q || fold(`${p.parkName} ${p.district}`).includes(q))
          .slice(0, 8);
        ul.replaceChildren(...found.map((p) => {
          const free = Number(p.emptyCapacity) || 0;
          const cap = Number(p.capacity) || 1;
          const cls = !p.isOpen ? "err" : free > 20 ? "ok" : free > 0 ? "warn" : "err";
          return rowStatic(
            String(free),
            p.parkName,
            `${p.district} · kapasite ${cap}${p.isOpen ? "" : " · kapalı"}`,
            null,
            cls
          );
        }));
        if (!found.length) ul.append(h("li", { class: "empty" }, "Eşleşen otopark bulunamadı."));
      }
      input.addEventListener("input", draw);
      draw();
      box.replaceChildren(searchEl, ul);
    }).catch(() => { if (isCurrent()) failNote(box, "Otopark bilgisi alınamadı.", retry); });
  }));

  /* 6. Dams — dolulukorani.com */
  view.append(section("Baraj doluluk", "dolulukorani.com", (box, retry) => {
    fetchJson(API.dams).then(({ data }) => {
      if (!isCurrent()) return;
      const dams = (data.dams || []).filter((x) => x.hasData);
      box.replaceChildren(
        h("div", { class: "metric-pair" },
          h("div", { class: "metric" }, h("b", {}, `%${String(data.fillRate).replace(".", ",")}`), h("span", {}, "Genel doluluk")),
          h("div", { class: "metric" }, h("b", {}, `${data.delta7d > 0 ? "+" : ""}${data.delta7d}`), h("span", {}, "7 günlük değişim"))
        ),
        h("ul", { class: "list" },
          dams.map((x) =>
            h("li", {},
              h("div", { class: "row" },
                h("span", { class: "grow" },
                  h("b", {}, x.name),
                  h("div", { class: "prog" }, h("i", { style: `width:${Math.max(0, Math.min(100, x.fillRate))}%` }))
                ),
                h("span", { class: "code" }, `%${String(x.fillRate).replace(".", ",")}`)
              )
            )
          )
        )
      );
    }).catch(() => { if (isCurrent()) failNote(box, "Baraj verisi alınamadı.", retry); });
  }));

  /* 7. Earthquakes — Kandilli Rasathanesi API */
  view.append(section("Son depremler", "Kandilli Rasathanesi API", (box, retry) => {
    fetchJson(API.quakes).then(({ data }) => {
      if (!isCurrent()) return;
      const near = (data.result || [])
        .filter((q) => {
          const c = q.geojson && q.geojson.coordinates;
          return c && q.mag >= 1.5 && kmBetween(41.0136, 28.955, c[1], c[0]) <= 220;
        })
        .slice(0, 8);
      if (!near.length) {
        box.replaceChildren(h("p", { class: "muted" }, "Son kayıtlar içinde İstanbul çevresinde deprem yok."));
        return;
      }
      box.replaceChildren(
        h("ul", { class: "list" },
          near.map((q) => rowStatic(String(q.mag), q.title, `${q.date_time} · ${q.depth} km derinlik`, null, q.mag >= 4 ? "err" : q.mag >= 3 ? "warn" : ""))
        )
      );
    }).catch(() => { if (isCurrent()) failNote(box, "Deprem verisi alınamadı.", retry); });
  }));

  /* 8. Duty pharmacies — TeknikZeka */
  view.append(section("Nöbetçi eczaneler", "TeknikZeka API", (box, retry) => {
    fetchJson(API.pharmacy).then(({ data }) => {
      if (!isCurrent()) return;
      const items = data.sonuc || [];
      const { el: searchEl, input } = searchBox("İlçe veya eczane adı");
      const ul = h("ul", { class: "list" });
      function draw() {
        const q = fold(input.value);
        const found = items
          .filter((p) => !q || fold(`${p.name} ${p.district} ${p.address || ""}`).includes(q))
          .slice(0, 8);
        ul.replaceChildren(...found.map((p) =>
          rowStatic(null, p.name, [p.district, p.address, p.phone].filter(Boolean).join(" · "))
        ));
        if (!found.length) ul.append(h("li", { class: "empty" }, "Eşleşen eczane bulunamadı."));
      }
      input.addEventListener("input", draw);
      draw();
      box.replaceChildren(searchEl, ul);
    }).catch(() => { if (isCurrent()) failNote(box, "Nöbetçi eczane listesi alınamadı.", retry); });
  }));
}
