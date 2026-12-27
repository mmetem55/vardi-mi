/* Daha fazla — Exact grouping matching Android MoreScreen.kt */

import { h, pageHead, menuRow } from "../core.js";

export function renderMore(root) {
  const wrap = h("div", { class: "view-enter" });
  wrap.appendChild(pageHead("Daha fazla", "Tüm ulaşım türleri, şehir bilgileri ve ayarlar."));

  wrap.appendChild(h("div", { class: "section-label" }, "Ulaşım"));
  wrap.appendChild(h("div", { class: "card-stack" },
    menuRow({ iconName: "route", title: "Nasıl Giderim?", sub: "Başlangıç ve varış arasında uygun hatları bulun", href: "#/route" }),
    menuRow({ iconName: "bus", title: "İETT Hatları", sub: "Hat arama, sefer saatleri ve durak sırası", href: "#/lines" }),
    menuRow({ iconName: "stop", title: "Duraklar", sub: "Durak arama, geçen hatlar ve yakın duraklar", href: "#/stops" }),
    menuRow({ iconName: "minibus", title: "Minibüs", sub: "İstanbul minibüs hatları ve güzergâhlar", href: "#/transit/b" }),
    menuRow({ iconName: "ferry", title: "Vapur", sub: "Şehir Hatları ve deniz ulaşımı", href: "#/transit/f" }),
    menuRow({ iconName: "rail", title: "Raylı sistemler", sub: "Metro, tramvay, füniküler ve banliyö", href: "#/transit/r" }),
  ));

  wrap.appendChild(h("div", { class: "section-label" }, "Şehir"));
  wrap.appendChild(h("div", { class: "card-stack" },
    menuRow({ iconName: "city", title: "Şehir durumu", sub: "Hava, trafik, barajlar, depremler ve hava kalitesi", href: "#/city" }),
    menuRow({ iconName: "park", title: "İSPARK otoparklar", sub: "İlçeye göre boş kapasite ve çalışma saatleri", href: "#/parks" }),
    menuRow({ iconName: "pharmacy", title: "Nöbetçi eczaneler", sub: "İlçeye göre güncel nöbetçi eczane listesi", href: "#/pharmacy" }),
  ));

  wrap.appendChild(h("div", { class: "section-label" }, "Uygulama"));
  wrap.appendChild(h("div", { class: "card-stack" },
    menuRow({ iconName: "spark", title: "Özetim", sub: "Yalnızca bu cihazda tutulan kullanım istatistikleri", href: "#/wrapped" }),
    menuRow({ iconName: "settings", title: "Ayarlar", sub: "Tema, vurgu rengi, kaynak durumu ve Beta bilgisi", href: "#/settings" }),
  ));

  root.appendChild(wrap);
}
