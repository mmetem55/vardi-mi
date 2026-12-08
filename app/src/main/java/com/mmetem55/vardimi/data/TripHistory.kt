package com.mmetem55.vardimi.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Places and journeys chosen in the journey search. Stored on the device only; not included in Android backup. */
object TripHistory {
    data class Spot(val name: String, val lat: Double, val lon: Double)
    data class Journey(val from: Spot, val to: Spot)

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("trips", Context.MODE_PRIVATE)
    private fun Spot.json() = JSONObject().put("n", name).put("la", lat).put("lo", lon)
    private fun spot(o: JSONObject) = Spot(o.getString("n"), o.getDouble("la"), o.getDouble("lo"))

    fun places(ctx: Context): List<Spot> = runCatching { val a = JSONArray(prefs(ctx).getString("places", "[]")); List(a.length()) { spot(a.getJSONObject(it)) } }.getOrDefault(emptyList())
    fun journeys(ctx: Context): List<Journey> = runCatching {
        val a = JSONArray(prefs(ctx).getString("journeys", "[]"))
        List(a.length()) { i -> a.getJSONObject(i).let { Journey(spot(it.getJSONObject("f")), spot(it.getJSONObject("t"))) } }
    }.getOrDefault(emptyList())

    fun addPlace(ctx: Context, s: Spot) {
        val list = (listOf(s) + places(ctx).filter { it.name != s.name }).take(12)
        prefs(ctx).edit().putString("places", JSONArray(list.map { it.json() }).toString()).apply()
    }

    fun addJourney(ctx: Context, j: Journey) {
        val list = (listOf(j) + journeys(ctx).filter { it.from.name != j.from.name || it.to.name != j.to.name }).take(8)
        prefs(ctx).edit().putString("journeys", JSONArray(list.map { JSONObject().put("f", it.from.json()).put("t", it.to.json()) }).toString()).apply()
    }

    fun clearPlaces(ctx: Context) { prefs(ctx).edit().remove("places").apply() }
    fun clearJourneys(ctx: Context) { prefs(ctx).edit().remove("journeys").apply() }
}
