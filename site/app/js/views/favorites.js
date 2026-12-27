/* Favoriler — Saved lines, stops & transit routes */

import { h, clear, pageHead, getFavs, toggleFav, menuRow, emptyState, icon } from "../core.js";

export function renderFavorites(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);

  const draw = () => {
    clear(wrap);
    const favs = getFavs();
    const hasAny = (favs.lines?.length || 0) + (favs.stops?.length || 0) + (favs.transit?.length || 0) > 0;
    wrap.appendChild(pageHead("Favoriler", hasAny ? "Bu cihazda saklanan hat ve duraklar." : "Hızlı erişim için hat veya durak kaydedin."));

    if (!hasAny) {
      wrap.appendChild(emptyState(
        "star",
        "Henüz favori yok",
        "Bir hat veya durak detayında yıldız simgesine basarak buraya ekleyebilirsiniz.",
        h("a", { class: "btn primary", href: "#/lines" }, "İETT hatlarına git"),
      ));
      return;
    }

    const addGroup = (label, list, renderItem) => {
      if (!list || !list.length) return;
      wrap.appendChild(h("div", { class: "section-label" }, label));
      const stack = h("div", { class: "card-stack" });
      list.forEach((it) => {
        const row = renderItem(it);
        const rm = h("button", {
          class: "icon-btn",
          type: "button",
          "aria-label": "Favoriden çıkar",
          onclick: (e) => {
            e.preventDefault();
            e.stopPropagation();
            toggleFav(it._type, it);
            draw();
          },
        }, icon("starFill"));
        rm.style.color = "var(--accent)";
        stack.appendChild(h("div", { style: { display: "flex", gap: "8px", alignItems: "center" } },
          h("div", { style: { flex: "1", minWidth: "0" } }, row),
          rm,
        ));
      });
      wrap.appendChild(stack);
    };

    addGroup("İETT Hatları", (favs.lines || []).map((x) => ({ ...x, _type: "lines" })), (it) =>
      menuRow({ badge: it.id, title: it.name || it.id, sub: "Sefer saatleri ve güzergâh", href: `#/lines/${encodeURIComponent(it.id)}` }),
    );
    addGroup("Duraklar", (favs.stops || []).map((x) => ({ ...x, _type: "stops" })), (it) =>
      menuRow({ iconName: "stop", tone: "neutral", title: it.name || it.id, sub: `Kod ${it.id}`, href: `#/stops/${encodeURIComponent(it.id)}` }),
    );
    addGroup("Vapur, Minibüs ve Raylı", (favs.transit || []).map((x) => ({ ...x, _type: "transit" })), (it) =>
      menuRow({ badge: it.code || it.id, badgeCls: it.m || "f", title: it.name || it.code, sub: it.agency || "Ulaşım hattı", href: `#/transit/${it.m || "f"}/${encodeURIComponent(it.id)}` }),
    );
  };

  draw();
}
