/* Duyurular — Live İETT + TKM Traffic + Metro Istanbul statuses */

import { h, clear, pageHead, icon, emptyState, fmtDate } from "../core.js";
import { API, getLive } from "../data.js";

export function renderNews(root) {
  const wrap = h("div", { class: "view-enter" });
  root.appendChild(wrap);

  let filter = "all";
  let iettItems = [];
  let trafficItems = [];
  let metroItems = [];
  let metroLinesMap = new Map();
  let loading = true;

  const listBox = h("div", { class: "card-stack", style: { marginTop: "14px" } });

  const renderList = () => {
    clear(listBox);
    if (loading) {
      listBox.appendChild(h("div", { class: "loading-row" }, "Duyurular yükleniyor…"));
      return;
    }

    const items = [];
    if (filter === "all" || filter === "iett") {
      iettItems.slice(0, 30).forEach((d) => {
        const hat = d.HATKODU || d.HAT || "";
        items.push(h("div", { class: "card" },
          h("div", { style: { display: "flex", alignItems: "center", justifyContent: "space-between", gap: "8px", marginBottom: "8px" } },
            h("span", { class: "pill accent" }, hat ? `İETT · ${hat}` : "İETT"),
            d.GUNCELLEME_SAATI ? h("span", { class: "row-sub", style: { margin: 0 } }, d.GUNCELLEME_SAATI) : null,
          ),
          h("div", { class: "row-sub wrap", style: { color: "var(--ink)", fontSize: "14px" } }, d.MESAJ || ""),
        ));
      });
    }

    if (filter === "all" || filter === "metro") {
      metroItems.forEach((m) => {
        const lineName = metroLinesMap.get(m.LineId) || `Hat ${m.LineId}`;
        items.push(h("div", { class: "card" },
          h("div", { style: { display: "flex", alignItems: "center", justifyContent: "space-between", gap: "8px", marginBottom: "8px" } },
            h("span", { class: "pill err" }, `Raylı · ${lineName}`),
            m.UpdateDate ? h("span", { class: "row-sub", style: { margin: 0 } }, fmtDate(m.UpdateDate)) : null,
          ),
          h("div", { class: "row-sub wrap", style: { color: "var(--ink)", fontSize: "14px" } }, m.Description || ""),
        ));
      });
    }

    if (filter === "all" || filter === "traffic") {
      trafficItems.forEach((t) => {
        items.push(h("div", { class: "card" },
          h("div", { style: { display: "flex", alignItems: "center", justifyContent: "space-between", gap: "8px", marginBottom: "8px" } },
            h("span", { class: "pill warn" }, "Trafik · TKM"),
            t.EklemeTarihi ? h("span", { class: "row-sub", style: { margin: 0 } }, fmtDate(t.EklemeTarihi)) : null,
          ),
          h("div", { class: "row-sub wrap", style: { color: "var(--ink)", fontSize: "14px" } }, t.Metin || ""),
        ));
      });
    }

    if (!items.length) {
      listBox.appendChild(emptyState("news", "Aktif duyuru yok", "Bu kategori için şu anda yayınlanmış bir bildirim bulunmuyor."));
      return;
    }
    items.forEach((el) => listBox.appendChild(el));
  };

  const segBtns = [];
  const seg = h("div", { class: "segmented" },
    ...[
      ["all", "Tümü"],
      ["iett", "İETT"],
      ["traffic", "Trafik"],
      ["metro", "Raylı"],
    ].map(([id, label]) => {
      const b = h("button", {
        type: "button",
        class: filter === id ? "active" : "",
        onclick: () => {
          filter = id;
          segBtns.forEach((x) => x.el.classList.toggle("active", x.id === filter));
          renderList();
        },
      }, label);
      segBtns.push({ id, el: b });
      return b;
    }),
  );

  const loadAll = async () => {
    loading = true;
    renderList();
    const [iRes, tRes, mRes, lRes] = await Promise.allSettled([
      getLive("iettAnn", API.iettAnn, 90000),
      getLive("tkmAnn", API.tkmAnn, 60000),
      getLive("metroStatus", API.metroStatus, 60000),
      getLive("metroLines", API.metroLines, 600000),
    ]);
    if (lRes.status === "fulfilled" && Array.isArray(lRes.value.data?.Data)) {
      metroLinesMap = new Map(lRes.value.data.Data.map((x) => [x.Id, x.Name]));
    }
    iettItems = iRes.status === "fulfilled" && Array.isArray(iRes.value.data) ? iRes.value.data : [];
    trafficItems = tRes.status === "fulfilled" && Array.isArray(tRes.value.data) ? tRes.value.data : [];
    metroItems = mRes.status === "fulfilled" && Array.isArray(mRes.value.data?.Data)
      ? mRes.value.data.Data.filter((x) => x.IsActive && x.Description)
      : [];
    loading = false;
    renderList();
  };

  wrap.appendChild(pageHead("Duyurular", "İETT, İBB TKM ve Metro İstanbul canlı duyuruları.",
    h("button", { class: "icon-btn", type: "button", "aria-label": "Yenile", onclick: loadAll }, icon("refresh")),
  ));
  wrap.appendChild(seg);
  wrap.appendChild(listBox);
  loadAll();
}
