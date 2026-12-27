// Optional Cloudflare Worker template for official same-origin CORS proxy (e.g. api.vardimi.site)
// Browsers block direct requests to iett.istanbul, api.ibb.gov.tr/iett/*, GetAQIStations, and TrafficIndexHistory
// because those servers do not emit Access-Control-Allow-Origin headers.
// Deploying this on your own domain lets the static web app read those public datasets legally with caching.

const ALLOWED_ORIGINS = ["https://vardimi.site", "https://mmetem55.github.io"];

const ROUTES = {
  "/aqi": "https://api.ibb.gov.tr/havakalitesi/OpenDataPortalHandler/GetAQIStations",
  "/traffic-history": "https://api.ibb.gov.tr/tkmservices/api/TrafficData/v1/TrafficIndexHistory/28/H",
};

export default {
  async fetch(request) {
    const url = new URL(request.url);
    const origin = request.headers.get("Origin") || "";
    const allowOrigin = ALLOWED_ORIGINS.includes(origin) ? origin : ALLOWED_ORIGINS[0];
    const target = ROUTES[url.pathname];
    if (!target) {
      return new Response(JSON.stringify({ error: "Not found" }), {
        status: 404,
        headers: { "Content-Type": "application/json", "Access-Control-Allow-Origin": allowOrigin },
      });
    }
    const upstream = await fetch(target, { cf: { cacheTtl: 60, cacheEverything: true } });
    const body = await upstream.text();
    return new Response(body, {
      status: upstream.status,
      headers: {
        "Content-Type": upstream.headers.get("Content-Type") || "application/json",
        "Access-Control-Allow-Origin": allowOrigin,
        "Cache-Control": "public, max-age=60",
      },
    });
  },
};
