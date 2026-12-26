package com.mmetem55.vardimi.data

data class Hat(val code: String, val name: String, val tarife: String, val km: Double, val minutes: Double) {
    /** Average minutes per km on this line (from the official schedule), clamped to a sane range. */
    val minPerKm: Double get() = if (km > 0.5 && minutes > 0) (minutes / km).coerceIn(2.0, 6.0) else 3.6
}

class StopDb(
    val codes: IntArray, val names: Array<String>, val lat: DoubleArray, val lon: DoubleArray,
    val ilce: Array<String>, val yon: Array<String>, val akilli: BooleanArray, val fiziki: Array<String>,
    val tip: Array<String>, val engelli: Array<String>,
) {
    val size get() = codes.size
    private val byCode = HashMap<Int, Int>().also { m -> codes.forEachIndexed { i, c -> m[c] = i } }
    fun indexOf(code: Int): Int = byCode[code] ?: -1
}

data class RouteStop(val code: Int, val name: String, val lat: Double, val lon: Double, val ilce: String)

/** dirs: "G" (gidiş) / "D" (dönüş) -> ordered stops */
class Route(val hat: String, val dirs: Map<String, List<RouteStop>>) {
    val lat = HashMap<String, DoubleArray>(); val lon = HashMap<String, DoubleArray>()
    init { dirs.forEach { (k, v) -> lat[k] = DoubleArray(v.size) { v[it].lat }; lon[k] = DoubleArray(v.size) { v[it].lon } } }
}

data class Vehicle(
    val door: String, val lat: Double, val lon: Double, val speed: Double /* km/h, -1 = unknown yet */, val time: String,
    val hat: String?, val yon: String?, val nearestStop: Int?, val plate: String?, val operator: String?,
    val dest: String? = null, val heading: Double = 0.0, val ts: Long = 0L, val guzergah: String? = null,
)

data class LiveResult(val vehicles: List<Vehicle>, val ageMs: Long, val throttled: Boolean, val error: String? = null)
data class Announcement(val hat: String, val name: String, val time: String, val msg: String, val tip: String = "")
data class Departure(val guzergah: String, val yon: String, val gunTipi: String, val time: String, val isaret: String = "", val servis: String = "")
data class Eta(val vehicle: Vehicle, val minutes: Int, val scheduleMin: Int, val delayMin: Int, val meters: Int, val trafficBased: Boolean)

/** Where a vehicle is on a route direction: stop index when [atStop], else between [stop] and stop+1. */
data class RoutePos(val stop: Int, val atStop: Boolean)

data class BusAccident(val time: String, val lat: Double, val lon: Double, val type: String)
data class RoughRoad(val id: Int, val door: String, val message: String, val time: String, val lat: Double, val lon: Double)
data class LineServiceInfo(val code: String, val name: String, val fullName: String, val status: String)
data class TopLineUsage(val date: String, val hat: String, val trips: Int)
data class ArchiveTrip(val id: String, val day: String, val hat: String, val routeCode: String, val door: String, val start: String, val end: String, val status: String)
data class FuelTotal(val year: Int, val month: Int, val liters: Double)
