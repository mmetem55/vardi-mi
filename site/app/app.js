(function(){
"use strict";
var view=document.getElementById("view"),cache={},token=0,maps=[];

function h(tag,attrs){
  var e=document.createElement(tag);
  for(var k in attrs||{}){var v=attrs[k];if(v==null||v===false)continue;if(k.slice(0,2)==="on")e.addEventListener(k.slice(2),v);else e.setAttribute(k,v===true?"":v)}
  for(var i=2;i<arguments.length;i++)[].concat(arguments[i]).forEach(function(c){if(c!=null&&c!==false)e.append(c)});
  return e;
}
function load(url){return cache[url]||(cache[url]=fetch(url).then(function(r){if(!r.ok)throw new Error(r.status);return r.json()}).catch(function(e){delete cache[url];throw e}))}
function get(url,opts){
  var c=new AbortController(),t=setTimeout(function(){c.abort()},12000);
  return fetch(url,Object.assign({signal:c.signal},opts||{})).then(function(r){if(!r.ok)throw new Error(r.status);return r.text()}).finally(function(){clearTimeout(t)});
}
function fold(s){return s.replace(/[İIı]/g,"i").toLocaleLowerCase("tr").replace(/ş/g,"s").replace(/ğ/g,"g").replace(/ü/g,"u").replace(/ö/g,"o").replace(/ç/g,"c")}
function store(k,v){try{if(v===undefined)return JSON.parse(localStorage.getItem(k)||"null");localStorage.setItem(k,JSON.stringify(v))}catch(e){return null}}
function now(){var p={};new Intl.DateTimeFormat("en-GB",{timeZone:"Europe/Istanbul",weekday:"short",hour:"2-digit",minute:"2-digit",hourCycle:"h23"}).formatToParts(new Date()).forEach(function(x){p[x.type]=x.value});return{day:p.weekday==="Sat"?"C":p.weekday==="Sun"?"P":"I",min:(+p.hour)*60+(+p.minute)}}
function km(a,b,c,d){var x=(d-b)*Math.PI/180*Math.cos((a+c)*Math.PI/360),y=(c-a)*Math.PI/180;return Math.sqrt(x*x+y*y)*6371}
function dist(k){return k<1?Math.round(k*1000)+" m":k.toFixed(1).replace(".",",")+" km"}
function row(href,code,title,sub){return h("li",{},h("a",{class:"row",href:href},code?h("span",{class:"code"},code):null,h("span",{class:"grow"},h("b",{},title),sub?h("span",{},sub):null)))}
function fail(box,msg,retry){box.replaceChildren(h("div",{class:"note"},h("p",{},msg),retry?h("button",{class:"btn",onclick:retry},"Yeniden dene"):null))}

function makeMap(points,label){
  var el=h("div",{class:"map",role:"region","aria-label":label});
  requestAnimationFrame(function(){
    if(!el.isConnected||!window.L||!points.length)return;
    var m=L.map(el,{scrollWheelZoom:false});maps.push(m);
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png",{maxZoom:19,attribution:"© OpenStreetMap katkıcıları"}).addTo(m);
    var ll=points.map(function(p){return[p[1],p[2]]});
    points.forEach(function(p){L.circleMarker([p[1],p[2]],{radius:5,color:"#bd430f",weight:2,fillColor:"#fff",fillOpacity:1}).bindTooltip(h("span",{},p[0])).addTo(m)});
    m.fitBounds(ll,{padding:[20,20],maxZoom:16});el.map=m;
  });
  return el;
}

/* İETT lines */
function lines(){
  var input=h("input",{class:"search",type:"search",placeholder:"Hat kodu veya adı","aria-label":"Hat ara",value:store("q")||""});
  var fav=h("div"),list=h("ul",{class:"list","aria-live":"polite"},h("li",{class:"muted"},"Hatlar yükleniyor…"));
  view.append(h("h1",{},"İETT hatları"),input,fav,list);
  var t=token;
  load("data/bus.json").then(function(d){
    if(t!==token)return;
    function draw(){
      var q=fold(input.value.trim());store("q",input.value);
      var favs=store("fav")||[];
      fav.replaceChildren();
      if(!q&&favs.length)fav.append(h("h2",{},"Favoriler"),h("ul",{class:"list"},d.lines.filter(function(l){return favs.indexOf(l[0])>-1}).map(lineRow)),h("h2",{},"Tüm hatlar"));
      var found=d.lines.filter(function(l){return !q||fold(l[0]+" "+l[1]).indexOf(q)>-1}).sort(function(a,b){return q?(fold(b[0]).indexOf(q)===0)-(fold(a[0]).indexOf(q)===0):0});
      list.replaceChildren.apply(list,found.slice(0,60).map(lineRow));
      if(!found.length)list.append(h("li",{class:"muted"},"Eşleşen hat bulunamadı."));
      else if(found.length>60)list.append(h("li",{class:"muted"},found.length+" hattın ilk 60'ı gösteriliyor. Aramayı daraltın."));
    }
    input.addEventListener("input",draw);draw();
  }).catch(function(){if(t===token)fail(list,"Hat verisi yüklenemedi.",route)});
}
function lineRow(l){return row("#/hat/"+encodeURIComponent(l[0]),l[0],l[1],l[2].toLocaleString("tr-TR")+" km, yaklaşık "+l[3]+" dk")}

function line(code){
  var t=token,body=h("div",{},h("p",{class:"muted"},"Yükleniyor…"));view.append(body);
  load("data/bus.json").then(function(d){
    if(t!==token)return;
    var info=d.lines.filter(function(l){return l[0]===code})[0],dirs=d.routes[code]||{},keys=Object.keys(dirs);
    if(!info){fail(body,"Bu hat bulunamadı.");return}
    var dir=keys[0],day=now().day,content=h("div");
    var favBtn=h("button",{class:"btn",onclick:function(){var f=store("fav")||[],i=f.indexOf(code);if(i>-1)f.splice(i,1);else f.push(code);store("fav",f);mark()}});
    function mark(){var on=(store("fav")||[]).indexOf(code)>-1;favBtn.textContent=on?"Favorilerden çıkar":"Favorilere ekle"}
    mark();
    function group(items,current,pick){return h("div",{class:"bar"},items.map(function(i){return h("button",{class:"btn","aria-pressed":String(i[0]===current),onclick:function(){pick(i[0])}},i[1])}))}
    function draw(){
      var pts=(dirs[dir]||[]).map(function(id){var s=d.stops[id];return s?[s[0],s[1],s[2],id]:null}).filter(Boolean);
      var times=h("div",{},h("p",{class:"muted"},"Sefer saatleri yükleniyor…")),live=h("div");
      var map=makeMap(pts,"Hat güzergahındaki duraklar");
      maps.splice(0).forEach(function(m){m.remove()});
      content.replaceChildren(
        group(keys.map(function(k){var a=dirs[k],s=d.stops[a[a.length-1]];return[k,(s?s[0]:k)+" yönü"]}),dir,function(k){dir=k;draw()}),
        map,
        h("button",{class:"btn",onclick:function(){showLive(code,live,map)}},"Canlı araçları göster"),live,
        h("h2",{},"Planlanan seferler"),
        group([["I","Hafta içi"],["C","Cumartesi"],["P","Pazar"]],day,function(k){day=k;draw()}),times,
        h("h2",{},"Duraklar ("+pts.length+")"),
        h("ul",{class:"list"},pts.map(function(p,i){return row("#/durak/"+p[3],String(i+1),p[0],d.stops[p[3]][3])})));
      var file=encodeURIComponent(code).replace(/%20/g,"+").replace(/%/g,"_");
      Promise.all([load("data/saat/"+file+".json"),load("data/meta.json")]).then(function(r){
        var list=(r[0][day]||{})[dir]||[],n=now(),next=false;
        if(!list.length){times.replaceChildren(h("p",{class:"muted"},"Bu gün ve yön için kayıtlı sefer yok."));return}
        times.replaceChildren(h("div",{class:"times"},list.map(function(x){var m=(+x.slice(0,2))*60+(+x.slice(3,5)),c="";if(day===n.day){if(m<n.min)c="past";else if(!next){c="next";next=true}}return h("span",{class:c},x)})),
          h("p",{class:"muted"},"Kayıtlı tarife tarihi: "+r[1].tarife.split("-").reverse().join(".")+". Saatler ilk duraktan kalkışı gösterir. * işareti ek güzergah seferidir. Resmî tatillerde saatler farklı olabilir."));
      }).catch(function(){fail(times,"Bu hat için kayıtlı sefer saati bulunamadı.")});
    }
    body.replaceChildren(h("h1",{},code+" "+info[1]),h("p",{class:"muted"},info[2].toLocaleString("tr-TR")+" km, yaklaşık "+info[3]+" dk"),h("div",{class:"bar"},favBtn),content);
    draw();
  }).catch(function(){if(t===token)fail(body,"Hat verisi yüklenemedi.",route)});
}

/* IETT SOAP: only works if the service allows browser requests */
var IETT="https://api.ibb.gov.tr/iett/";
function soap(path,method,params){
  var body='<?xml version="1.0" encoding="utf-8"?><soap:Envelope xmlns:soap="http://schemas.xmlsoap.org/soap/envelope/"><soap:Body><'+method+' xmlns="http://tempuri.org/">'+Object.keys(params).map(function(k){return"<"+k+">"+String(params[k]).replace(/[<>&]/g,"")+"</"+k+">"}).join("")+"</"+method+"></soap:Body></soap:Envelope>";
  return get(IETT+path,{method:"POST",headers:{"Content-Type":"text/xml; charset=utf-8",SOAPAction:'"http://tempuri.org/'+method+'"'},body:body}).then(function(t){
    var r=new DOMParser().parseFromString(t,"text/xml").getElementsByTagName(method+"Result")[0];return JSON.parse(r.textContent);
  });
}
var lastLive=0;
function showLive(code,box,mapEl){
  if(Date.now()-lastLive<20000){box.replaceChildren(h("p",{class:"muted"},"Yeni sorgu için 20 saniye bekleyin."));return}
  lastLive=Date.now();box.replaceChildren(h("p",{class:"muted"},"Canlı konum sorgulanıyor…"));
  soap("FiloDurum/SeferGerceklesme.asmx","GetHatOtoKonum_json",{HatKodu:code}).then(function(a){
    var n=0;a.forEach(function(v){var o={};for(var k in v)o[k.toLowerCase()]=v[k];var la=parseFloat(o.enlem),lo=parseFloat(o.boylam);if(!mapEl.map||!isFinite(la)||!isFinite(lo))return;n++;L.circleMarker([la,lo],{radius:8,color:"#fff",weight:2,fillColor:"#1d5fd1",fillOpacity:1}).bindTooltip(h("span",{},String(o.kapino||"Araç"))).addTo(mapEl.map)});
    box.replaceChildren(h("p",{class:"muted"},n?n+" araç haritada gösteriliyor.":"Bu hatta şu an araç görünmüyor."));
  }).catch(function(){fail(box,"Canlı konum bu tarayıcıdan alınamadı. Canlı takip Android uygulamasında kullanılabilir.")});
}

/* Stops */
function stop(id){
  var t=token,body=h("div",{},h("p",{class:"muted"},"Yükleniyor…"));view.append(body);
  load("data/bus.json").then(function(d){
    if(t!==token)return;var s=d.stops[id];if(!s){fail(body,"Durak bulunamadı.");return}
    var codes=Object.keys(d.routes).filter(function(c){return Object.keys(d.routes[c]).some(function(k){return d.routes[c][k].indexOf(id)>-1})});
    body.replaceChildren(h("h1",{},s[0]),h("p",{class:"muted"},[s[3],s[4]?s[4]+" yönü":""].filter(Boolean).join(", ")),makeMap([[s[0],s[1],s[2]]],"Durağın konumu"),
      h("div",{class:"bar"},h("a",{class:"btn",href:"https://www.google.com/maps/dir/?api=1&travelmode=walking&destination="+s[1]+","+s[2],target:"_blank",rel:"noopener"},"Yol tarifi al")),
      h("h2",{},"Bu duraktan geçen hatlar"),
      h("ul",{class:"list"},d.lines.filter(function(l){return codes.indexOf(l[0])>-1}).map(lineRow)));
  }).catch(function(){if(t===token)fail(body,"Durak verisi yüklenemedi.",route)});
}
function nearby(){
  var out=h("div");
  view.append(h("h1",{},"Yakındaki duraklar"),h("p",{class:"muted"},"Konumunuz yalnızca tarayıcınızda işlenir. Harita karoları OpenStreetMap sunucularından yüklenir."),
    h("div",{class:"bar"},h("button",{class:"btn main",onclick:find},"Konumumu kullan")),out);
  function find(){
    var t=token;out.replaceChildren(h("p",{class:"muted"},"Konum alınıyor…"));
    if(!navigator.geolocation){fail(out,"Tarayıcınız konum özelliğini desteklemiyor.");return}
    navigator.geolocation.getCurrentPosition(function(p){
      load("data/bus.json").then(function(d){
        if(t!==token)return;var la=p.coords.latitude,lo=p.coords.longitude;
        var near=Object.keys(d.stops).map(function(id){var s=d.stops[id];return{id:id,s:s,k:km(la,lo,s[1],s[2])}}).sort(function(a,b){return a.k-b.k}).slice(0,15);
        out.replaceChildren(makeMap(near.map(function(x){return[x.s[0],x.s[1],x.s[2]]}),"Yakındaki duraklar"),h("ul",{class:"list"},near.map(function(x){return row("#/durak/"+x.id,dist(x.k),x.s[0],x.s[4]?x.s[4]+" yönü":x.s[3])})));
      }).catch(function(){fail(out,"Durak verisi yüklenemedi.",find)});
    },function(){fail(out,"Konum alınamadı. Tarayıcı izinlerini kontrol edin.",find)},{enableHighAccuracy:true,timeout:15000});
  }
}

/* Ferry, minibus and suburban rail (bundled timetables) */
var MODES={f:"Vapur",b:"Minibüs",r:"Banliyö"};
function transit(){
  var t=token,mode=store("mode")||"f",bar=h("div",{class:"bar"}),input=h("input",{class:"search",type:"search",placeholder:"Hat veya bölge","aria-label":"Hat ara"}),list=h("ul",{class:"list"},h("li",{class:"muted"},"Yükleniyor…"));
  view.append(h("h1",{},"Vapur, minibüs ve banliyö"),bar,input,list);
  load("data/transit.json").then(function(d){
    if(t!==token)return;
    function draw(){
      bar.replaceChildren.apply(bar,Object.keys(MODES).map(function(m){return h("button",{class:"btn","aria-pressed":String(m===mode),onclick:function(){mode=m;store("mode",m);draw()}},MODES[m])}));
      var q=fold(input.value.trim()),found=d.routes.filter(function(r){return r.m===mode&&(!q||fold(r.n+" "+(r.g||"")).indexOf(q)>-1)});
      list.replaceChildren.apply(list,found.slice(0,60).map(function(r){return row("#/ulasim/"+r.id,mode==="r"?r.n:null,mode==="f"?(r.g||r.n):r.n,mode==="f"?r.a:(r.g||""))}));
      if(!found.length)list.append(h("li",{class:"muted"},"Eşleşen hat bulunamadı."));
      else if(found.length>60)list.append(h("li",{class:"muted"},"İlk 60 hat gösteriliyor. Aramayı daraltın."));
    }
    input.addEventListener("input",draw);draw();
  }).catch(function(){if(t===token)fail(list,"Veri yüklenemedi.",route)});
}
function departures(dir,day){
  var bit=day==="C"?5:day==="P"?6:0,set={};
  dir.sv.forEach(function(s){if((s[0]>>bit)&1)s[1].forEach(function(w){if(w[2]<=0)set[w[0]]=1;else for(var x=w[0];x<=w[1];x+=w[2])set[x]=1})});
  return Object.keys(set).map(Number).sort(function(a,b){return a-b});
}
function hm(m){return String(Math.floor(m/60)%24).padStart(2,"0")+":"+String(m%60).padStart(2,"0")}
function trip(id){
  var t=token,body=h("div",{},h("p",{class:"muted"},"Yükleniyor…"));view.append(body);
  load("data/transit.json").then(function(d){
    if(t!==token)return;var r=d.routes.filter(function(x){return x.id===id})[0];if(!r){fail(body,"Hat bulunamadı.");return}
    var di=0,day=now().day;
    function draw(){
      var dir=r.d[di],n=now(),next=false,list=departures(dir,day);
      var pts=dir.s.map(function(s){var x=d.stops[s];return x?[x[0],x[1],x[2]]:null});
      maps.splice(0).forEach(function(m){m.remove()});
      function group(items,cur,pick){return h("div",{class:"bar"},items.map(function(i){return h("button",{class:"btn","aria-pressed":String(i[0]===cur),onclick:function(){pick(i[0]);draw()}},i[1])}))}
      body.replaceChildren(h("h1",{},r.m==="f"?(r.g||r.n):r.n),h("p",{class:"muted"},r.m==="f"?r.a:(r.g||"")),
        group(r.d.map(function(x,i){return[i,x.h+" yönü"]}),di,function(v){di=v}),
        group([["I","Hafta içi"],["C","Cumartesi"],["P","Pazar"]],day,function(v){day=v}),
        list.length?h("div",{class:"times"},list.map(function(m){var c="";if(day===n.day){if(m<n.min)c="past";else if(!next){c="next";next=true}}return h("span",{class:c},hm(m))})):h("p",{class:"muted"},"Bu gün için sefer görünmüyor."),
        h("p",{class:"muted"},"Kalkış saatleri uygulamadaki kayıtlı tarifeden alınır; güncel olmayabilir."),
        makeMap(pts.filter(Boolean),"Duraklar"),h("h2",{},"Duraklar"),
        h("ul",{class:"list"},pts.map(function(p,i){return p?h("li",{},h("div",{class:"row"},h("span",{class:"code"},"+"+dir.o[i]+" dk"),h("span",{class:"grow"},h("b",{},p[0])))):null})));
    }
    draw();
  }).catch(function(){if(t===token)fail(body,"Veri yüklenemedi.",route)});
}

/* City: live public services. Each card fails on its own. */
var WX=["Açık","Bulutlu","Sisli","Çiseleme","Yağmurlu","Karlı","Sağanak","Gök gürültülü"];
function wx(c){return WX[c===0?0:c<=3?1:c<=48?2:c<=57?3:c<=67?4:c<=77?5:c<=86?6:7]}
var SOURCES=[
 {name:"Hava durumu",by:"Open-Meteo (CC BY 4.0)",url:"https://api.open-meteo.com/v1/forecast?latitude=41.01&longitude=28.97&current=temperature_2m,weather_code&timezone=Europe%2FIstanbul",
  show:function(j){return[h("p",{class:"big"},Math.round(j.current.temperature_2m)+"°"),h("p",{},wx(j.current.weather_code)+", İstanbul")]}},
 {name:"Trafik yoğunluğu",by:"İBB Trafik Yönetim Merkezi",url:"https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/28/H",
  show:function(j){var a=j.filter(function(x){return x.TrafficIndex>=0}).sort(function(a,b){return a.TrafficIndexDate<b.TrafficIndexDate?-1:1});var x=a[a.length-1];return[h("p",{class:"big"},"%"+x.TrafficIndex),h("p",{},"Saat "+x.TrafficIndexDate.slice(11,16))]}},
 {name:"Otopark boş yer",by:"İSPARK",url:"https://api.ibb.gov.tr/ispark/Park",
  show:function(j){var input=h("input",{class:"search",placeholder:"İlçe veya otopark adı","aria-label":"Otopark ara"}),ul=h("ul",{class:"list"});function draw(){var q=fold(input.value);ul.replaceChildren.apply(ul,j.filter(function(p){return fold(p.parkName+" "+p.district).indexOf(q)>-1}).slice(0,8).map(function(p){return h("li",{},h("div",{class:"row"},h("span",{class:"code"},String(p.emptyCapacity)),h("span",{class:"grow"},h("b",{},p.parkName),h("span",{},p.district+", kapasite "+p.capacity+(p.isOpen?"":", kapalı")))))}))}input.addEventListener("input",draw);draw();return[input,ul]}},
 {name:"Baraj doluluk",by:"dolulukorani.com (CC BY 4.0)",url:"https://www.dolulukorani.com/api/v1/provinces/istanbul",
  show:function(j){return[h("p",{class:"big"},"%"+String(j.fillRate).replace(".",",")),h("ul",{class:"list"},j.dams.filter(function(x){return x.hasData}).map(function(x){return h("li",{},h("div",{class:"row"},h("span",{class:"grow"},x.name),h("span",{},"%"+String(x.fillRate).replace(".",","))))}))]}},
 {name:"Son depremler",by:"Kandilli Rasathanesi API",url:"https://api.orhanaydogdu.com.tr/deprem/?limit=100",
  show:function(j){var a=j.result.filter(function(q){var c=q.geojson.coordinates;return q.mag>=1.5&&km(41.0136,28.955,c[1],c[0])<=220}).slice(0,8);return[a.length?h("ul",{class:"list"},a.map(function(q){return h("li",{},h("div",{class:"row"},h("span",{class:"code"},String(q.mag)),h("span",{class:"grow"},h("b",{},q.title),h("span",{},q.date_time+", "+q.depth+" km derinlik"))))})):h("p",{class:"muted"},"Son kayıtlar içinde İstanbul çevresinde deprem yok.")]}}
];
function city(){
  view.append(h("h1",{},"Şehir bilgileri"),h("p",{class:"muted"},"Veriler kaynaklardan doğrudan alınır. Tarayıcıya izin vermeyen kaynaklar gösterilemez."));
  var t=token;
  SOURCES.forEach(function(s){
    var box=h("div",{},h("p",{class:"muted"},"Yükleniyor…"));
    view.append(h("h2",{},s.name),box,h("p",{class:"muted"},"Kaynak: "+s.by));
    (function run(){get(s.url).then(function(x){if(t===token)box.replaceChildren.apply(box,s.show(JSON.parse(x)))}).catch(function(){if(t===token)fail(box,"Bu veri şu an tarayıcıdan alınamadı.",run)})})();
  });
}

function about(){
  var out=h("ul",{class:"list"});
  view.append(h("h1",{},"Beta sürüm hakkında"),
    h("p",{},"Bu web uygulaması deneme aşamasındadır. Android uygulamasındaki özelliklerin bir bölümünü içerir ve hatalar görülebilir."),
    h("p",{},"Nasıl giderim, yer arama, duyurular, bildirimler, metro tarifeleri ve nöbetçi eczaneler henüz web sürümünde yoktur."),
    h("div",{class:"bar"},h("a",{class:"btn main",href:"../#indir"},"Android uygulamasını indir"),h("a",{class:"btn",href:"https://github.com/mmetem55/vardi-mi/issues",target:"_blank",rel:"noopener"},"Sorun bildir")),
    h("h2",{},"Ana ekrana ekleme"),h("p",{class:"muted"},"Tarayıcı menüsünden “Ana ekrana ekle” seçeneğini kullanın. İnternet bağlantısı gerekir."),
    h("h2",{},"Veri durumu"),h("p",{class:"muted"},"Canlı kaynaklara bu tarayıcıdan erişilip erişilemediğini sınayın."),
    h("div",{class:"bar"},h("button",{class:"btn",onclick:test},"Kaynakları sına")),out,
    h("p",{class:"muted"},"Resmî bir İETT, İBB veya Metro İstanbul uygulaması değildir."));
  function test(){
    out.replaceChildren();
    SOURCES.map(function(s){return[s.name,function(){return get(s.url).then(JSON.parse)}]}).concat([["Canlı otobüs konumu (İETT)",function(){return soap("FiloDurum/SeferGerceklesme.asmx","GetHatOtoKonum_json",{HatKodu:"34"})}]]).forEach(function(x){
      var state=h("span",{},"Sınanıyor…");out.append(h("li",{},h("div",{class:"row"},h("span",{class:"grow"},h("b",{},x[0]),state))));
      x[1]().then(function(){state.textContent="Erişilebiliyor"}).catch(function(){state.textContent="Erişilemiyor"});
    });
  }
}

function route(){
  token++;maps.splice(0).forEach(function(m){m.remove()});
  var p=location.hash.replace(/^#\/?/,"").split("/"),a=p[0]||"hat",b;
  try{b=p[1]&&decodeURIComponent(p[1])}catch(e){}
  view.replaceChildren();view.style.animation="none";void view.offsetWidth;view.style.animation="";
  if(a==="hat")b?line(b):lines();else if(a==="durak"&&b)stop(b);else if(a==="yakin")nearby();else if(a==="ulasim")b?trip(b):transit();else if(a==="sehir")city();else if(a==="hakkinda")about();else lines();
  var tab=a==="durak"?"hat":a;
  document.querySelectorAll(".tabs a").forEach(function(l){if(l.getAttribute("href")==="#/"+tab)l.setAttribute("aria-current","page");else l.removeAttribute("aria-current")});
  scrollTo(0,0);
}
addEventListener("hashchange",route);route();
})();
