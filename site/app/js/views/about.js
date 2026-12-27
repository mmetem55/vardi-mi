import { h, rowStatic } from "../core.js";
import { fetchJson, iettSoap, API } from "../data.js";

export function renderAbout(view) {
  const results = h("ul", { class: "list" });

  const checks = [
    ["Hava durumu (Open-Meteo)", () => fetchJson(API.weather)],
    ["TKM Anlık Trafik (Avr/And)", () => fetchJson(API.tkmLive)],
    ["TKM Trafik Duyuruları", () => fetchJson(API.tkmAnn)],
    ["Metro İstanbul Sefer Durumu", () => fetchJson(API.metroStatus)],
    ["İSPARK Otopark", () => fetchJson(API.ispark)],
    ["Baraj Doluluk (dolulukorani.com)", () => fetchJson(API.dams)],
    ["Deprem API (Kandilli)", () => fetchJson(API.quakesStatus)],
    ["Nöbetçi Eczane (TeknikZeka)", () => fetchJson(API.pharmacy)],
    ["Yer Arama (Photon)", () => fetchJson(`${API.photon}?q=taksim&limit=1`)],
    ["Canlı Otobüs (İETT SOAP)", () => iettSoap("FiloDurum/SeferGerceklesme.asmx", "GetHatOtoKonum_json", { HatKodu: "34" })],
  ];

  function runChecks() {
    results.replaceChildren();
    checks.forEach(([name, fn]) => {
      const badge = h("span", { class: "st wait" }, "Sınanıyor…");
      const sub = h("span", {}, "İstek gönderiliyor");
      results.append(
        h("li", {},
          h("div", { class: "row" },
            h("span", { class: "grow" }, h("b", {}, name), sub),
            badge
          )
        )
      );
      const t0 = performance.now();
      fn()
        .then(() => {
          const ms = Math.round(performance.now() - t0);
          badge.className = "st ok";
          badge.textContent = "Erişilebilir";
          sub.textContent = `${ms} ms`;
        })
        .catch(() => {
          const ms = Math.round(performance.now() - t0);
          badge.className = "st err";
          badge.textContent = "Erişilemedi";
          sub.textContent = `${ms} ms · Tarayıcı kısıtlaması (CORS) veya bağlantı hatası`;
        });
    });
  }

  view.append(
    h("h1", {}, "Hakkında"),
    h("p", { class: "muted" }, "Vardı mı? Web uygulaması deneme aşamasındadır. Hat, durak ve sefer saatleri doğrudan kayıtlı verilerden yüklenir; şehir bilgileri canlı kaynaklardan alınır."),
    h("div", { class: "bar" },
      h("a", { class: "btn main", href: "../#indir" }, "Android uygulamasını indir"),
      h("a", { class: "btn", href: "https://github.com/mmetem55/vardi-mi/issues", target: "_blank", rel: "noopener" }, "Sorun bildir")
    ),
    h("section", { class: "sec-block" },
      h("div", { class: "sec-head" },
        h("h2", {}, "Kaynak bağlantı testi"),
        h("span", { class: "src-lbl" }, "Tarayıcıdan canlı kontrol")
      ),
      h("p", { class: "muted" }, "Bazı servisler tarayıcı CORS kısıtlaması nedeniyle yalnızca Android uygulamasında yanıt verir."),
      h("div", { class: "bar" },
        h("button", { class: "btn", type: "button", onclick: runChecks }, "Kaynakları sına")
      ),
      results
    ),
    h("section", { class: "sec-block" },
      h("h2", { style: "margin-top:0" }, "Bilgi"),
      h("p", { class: "muted" }, "Vardı mı? resmî bir İETT, İBB veya Metro İstanbul uygulaması değildir. GNU GPL-3.0-or-later lisansıyla sunulur.")
    )
  );
}
