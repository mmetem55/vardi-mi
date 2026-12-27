/* Özetim — Local-only usage summary matching Android Wrapped */

import { h, clear, pageHead, backBtn, getUsage, clearUsage, menuRow, emptyState, toast, icon } from "../core.js";

export function renderWrapped(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);
  wrap.appendChild(backBtn("Daha fazla", "#/more"));

  const draw = () => {
    clear(wrap);
    wrap.appendChild(backBtn("Daha fazla", "#/more"));
    const u = getUsage();
    const lines = Object.values(u.lines || {}).sort((a, b) => b.n - a.n);
    const stops = Object.values(u.stops || {}).sort((a, b) => b.n - a.n);
    const transit = Object.values(u.transit || {}).sort((a, b) => b.n - a.n);

    wrap.appendChild(pageHead("Özetim", "Yalnızca bu cihazda tutulan kullanım istatistikleri.",
      u.total ? h("button", {
        class: "icon-btn",
        type: "button",
        "aria-label": "Özeti sıfırla",
        onclick: () => { clearUsage(); toast("Özet verileri sıfırlandı."); draw(); },
      }, icon("trash")) : null,
    ));

    if (!u.total) {
      wrap.appendChild(emptyState(
        "spark",
        "Henüz yeterli kayıt yok",
        "Hat, durak ve güzergâhları inceledikçe kişisel özetiniz burada oluşur. Veriler yalnızca cihazınızda tutulur.",
        h("a", { class: "btn primary", href: "#/lines" }, "Hatları keşfet"),
      ));
      return;
    }

    wrap.appendChild(h("div", { class: "wrapped-hero" },
      h("h2", {}, `${u.total} inceleme`),
      h("p", {}, `${lines.length} farklı İETT hattı, ${stops.length} durak ve ${transit.length} diğer ulaşım hattı görüntülendi.`),
    ));

    if (lines.length) {
      wrap.appendChild(h("div", { class: "section-label" }, "En çok bakılan İETT hatları"));
      const stack = h("div", { class: "card-stack" });
      lines.slice(0, 5).forEach((l) => {
        stack.appendChild(menuRow({ badge: l.id, title: l.name, sub: `${l.n} kez görüntülendi`, href: `#/lines/${encodeURIComponent(l.id)}` }));
      });
      wrap.appendChild(stack);
    }

    if (stops.length) {
      wrap.appendChild(h("div", { class: "section-label" }, "En çok bakılan duraklar"));
      const stack = h("div", { class: "card-stack" });
      stops.slice(0, 5).forEach((s) => {
        stack.appendChild(menuRow({ iconName: "stop", title: s.name, sub: `Kod ${s.id} · ${s.n} kez`, href: `#/stops/${encodeURIComponent(s.id)}` }));
      });
      wrap.appendChild(stack);
    }

    if (transit.length) {
      wrap.appendChild(h("div", { class: "section-label" }, "Diğer ulaşım hatları"));
      const stack = h("div", { class: "card-stack" });
      transit.slice(0, 5).forEach((t) => {
        stack.appendChild(menuRow({ iconName: "rail", tone: "neutral", title: t.name, sub: `${t.n} kez görüntülendi` }));
      });
      wrap.appendChild(stack);
    }
  };

  draw();
}
