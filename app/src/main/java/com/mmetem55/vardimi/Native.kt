package com.mmetem55.vardimi

/** C++ helpers (cpp/vardi.cpp): stop grid index, k-nearest, viewport query, along-route distance. */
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
}
