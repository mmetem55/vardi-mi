package com.mmetem55.vardimi

/** Native Rust core (app/src/main/rust/src/geo.rs): stop grid index, k-nearest, viewport query, along-route distance. */
object Native {
    init { System.loadLibrary("vardi") }
    external fun initStops(lat: DoubleArray, lon: DoubleArray)
    external fun nearest(lat: Double, lon: Double, k: Int): IntArray
    external fun inBox(south: Double, west: Double, north: Double, east: Double, max: Int): IntArray
    external fun routeDistance(rLat: DoubleArray, rLon: DoubleArray, target: Int, bLat: Double, bLon: Double, hint: Int): Double
    external fun initSegments(ids: IntArray, offs: IntArray, lat: FloatArray, lon: FloatArray)
    external fun segmentsInBox(south: Double, west: Double, north: Double, east: Double, max: Int): IntArray
    /** out = {metres, scheduleMin, trafficMin, coverage}; returns -1 if the vehicle already passed the stop. */
    external fun etaTraffic(rLat: DoubleArray, rLon: DoubleArray, target: Int, bLat: Double, bLon: Double, hint: Int, speeds: FloatArray?, schedMinPerKm: Double, out: DoubleArray): Int
    /** Leg + fraction of the vehicle along the stop polyline (4.3 = 30 % between stop 4 and 5). */
    external fun locateOnRoute(rLat: DoubleArray, rLon: DoubleArray, bLat: Double, bLon: Double, hint: Int): Double
    /** Journey planner (app/src/main/rust/src/router.rs): patterns = stop sequences with minutes from the start, expected wait and line group. */
    external fun routerBuild(lat: DoubleArray, lon: DoubleArray, patOff: IntArray, patStops: IntArray, patTime: FloatArray, patWait: FloatArray, patMode: IntArray, patLine: IntArray)
    /** [count, per journey: totalMinX10, legs, per leg: kind(0 walk, 1 ride), a, b, c, minX10, waitX10]. */
    external fun routerQuery(oLat: Double, oLon: Double, dLat: Double, dLon: Double, maxAlt: Int): IntArray
    external fun routerQueryFiltered(oLat: Double, oLon: Double, dLat: Double, dLon: Double, maxAlt: Int, bannedModeMask: Int): IntArray
    /** Builds the full MapLibre FeatureCollection JSON for all stops in one pre-allocated Rust buffer. */
    external fun stopsGeoJson(lat: DoubleArray, lon: DoubleArray, codes: IntArray): String
    /** Decodes a shapes.bin zigzag-varint route segment into interleaved [lat0, lon0, ...] in Rust. */
    external fun decodeShape(buf: ByteArray, off: Int, len: Int): DoubleArray?
    /** Loads OSM place metadata + UTF-8 names into compact native Rust memory. */
    external fun placesInit(lat: IntArray, lon: IntArray, types: ByteArray, offsets: IntArray, utf8Names: ByteArray)
    /** Fast native Turkish-folded single-query place search returning matching indices. */
    external fun placesSearch(query: String, hasNear: Boolean, nearLat: Double, nearLon: Double, limit: Int): IntArray
    /** Fast native viewport place filter for map icons returning ranked indices. */
    external fun placesInView(south: Double, west: Double, north: Double, east: Double, topRank: Int, limit: Int): IntArray
    /** Builds the viewport traffic GeoJSON directly inside Rust using native segment geometry (no JVM duplication). */
    external fun trafficGeoJson(south: Double, west: Double, north: Double, east: Double, zoom: Double, cong: ByteArray, major: ByteArray): String
    /** Decodes inflated ways.bin cell buffers, builds the local graph, and runs A* natively in Rust. */
    external fun wayRoute(cellsData: ByteArray, cellLens: IntArray, layer: Int, fromLat: Double, fromLon: Double, toLat: Double, toLon: Double): DoubleArray?
    /** Extracts and XML-unescapes <{method}Result>...</{method}Result> natively in Rust. */
    external fun extractSoapResult(xml: String, method: String): String
    /** Parses live İETT vehicle JSON, tracks speed/heading with stale eviction, and returns compact \x1e/\x1f records. */
    external fun parseVehicles(json: String, hatFilter: String, nowMs: Long): String
    /** Stores shapes.bin once in native Rust memory so route decoding never copies 6 MB over JNI. */
    external fun shapesInit(buf: ByteArray)
    /** Zero-copy decode directly from the resident native shapes.bin buffer. */
    external fun decodeShapeAt(off: Int, len: Int): DoubleArray?
    /** Lightweight authenticated encryption (ChaCha20 + HMAC-SHA256) in Rust for on-device storage. */
    external fun vaultSeal(key: ByteArray, nonce: ByteArray, plain: ByteArray): ByteArray?
    /** Verifies HMAC-SHA256 tag in constant time before decrypting; returns null if invalid or tampered. */
    external fun vaultOpen(key: ByteArray, sealed: ByteArray): ByteArray?
}
