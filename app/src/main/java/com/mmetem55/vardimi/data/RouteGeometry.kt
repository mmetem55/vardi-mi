package com.mmetem55.vardimi.data

import android.content.Context
import kotlin.math.cos
import kotlin.math.sqrt

/** The drawn shape of a journey: rides follow the line's own geometry, walks follow streets. */
object RouteGeometry {
    /** One stretch of the journey; [walk] stretches are drawn dotted. */
    class Part(val points: List<Pair<Double, Double>>, val color: Int, val walk: Boolean)

    fun color(mode: Planner.Mode): Int = when (mode) {
        Planner.Mode.Bus -> 0xFF3D6FE0; Planner.Mode.Metrobus -> 0xFFE53935; Planner.Mode.Minibus -> 0xFFF57C00
        Planner.Mode.Ferry -> 0xFF00897B; Planner.Mode.Rail -> 0xFF7B1FA2
    }.toInt()

    suspend fun of(ctx: Context, from: Pair<Double, Double>, to: Pair<Double, Double>, legs: List<Planner.Leg>): List<Part> {
        val rails = runCatching { Extra.railLines(preferStored = true) }.getOrNull().orEmpty()
        val out = ArrayList<Part>()
        var at = from
        fun walk(next: Pair<Double, Double>) {
            if (metres(at, next) > 12) out.add(Part(WayGraph.route(ctx, WayGraph.ROADS, at, next) ?: listOf(at, next), 0xFF455A64.toInt(), true))
            at = next
        }
        for (leg in legs) {
            if (leg !is Planner.Ride || leg.path.size < 2) continue
            walk(leg.path.first()) // from the start, or the change between two rides
            val rail = leg.pattern.mode == Planner.Mode.Rail
            val own = rails.firstOrNull { it.id.toString() == leg.pattern.key }?.rgb?.let { it or 0xFF000000.toInt() }
            out.add(Part(ride(ctx, leg), own?.takeIf { rail } ?: color(leg.pattern.mode), false))
            at = leg.path.last()
        }
        walk(to)
        return out
    }

    private fun ride(ctx: Context, leg: Planner.Ride): List<Pair<Double, Double>> {
        val key = leg.pattern.key
        val shapes: List<List<Pair<Double, Double>>> = when {
            key.startsWith("t:") -> Transit.routes.firstOrNull { it.id == key.substring(2) }?.dirs.orEmpty().filter { it.poly.isNotBlank() }.map { Transit.decode(it.poly) }
            leg.pattern.mode == Planner.Mode.Bus || leg.pattern.mode == Planner.Mode.Metrobus -> listOf("G", "D").flatMap { Shapes.variants(key, it) }.map { v -> Shapes.points(v).let { (la, lo) -> List(la.size) { la[it] to lo[it] } } }
            else -> emptyList()
        }
        var best: List<Pair<Double, Double>>? = null; var bestError = 90.0 // metres a stop may lie off its own line, on average
        for (shape in shapes) { val cut = cut(shape, leg.path) ?: continue; if (cut.second < bestError) { bestError = cut.second; best = cut.first } }
        best?.let { return it }
        // no usable line geometry: go stop to stop along tracks or streets
        val layer = when (leg.pattern.mode) { Planner.Mode.Ferry -> return leg.path; Planner.Mode.Rail -> WayGraph.RAILS; else -> WayGraph.ROADS }
        val out = ArrayList<Pair<Double, Double>>()
        for ((a, b) in leg.path.zipWithNext()) out.addAll(WayGraph.route(ctx, layer, a, b) ?: listOf(a, b))
        return out
    }

    private fun metres(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val x = (b.second - a.second) * 111_320.0 * cos(Math.toRadians(a.first)); val y = (b.first - a.first) * 110_540.0
        return sqrt(x * x + y * y)
    }

    /**
     * The piece of [shape] that serves [stops] in order, with the average distance of the stops from it.
     * Every place where the shape passes the first stop is tried, so loop lines are cut at the right turn.
     */
    private fun cut(shape: List<Pair<Double, Double>>, stops: List<Pair<Double, Double>>): Pair<List<Pair<Double, Double>>, Double>? {
        if (shape.size < 2) return null
        val first = shape.indices.filter { metres(shape[it], stops.first()) < 120 }
        if (first.isEmpty()) return null
        // one try per pass of the line by the first stop
        val tries = ArrayList<Int>()
        var run = ArrayList<Int>()
        for (i in first) { if (run.isNotEmpty() && i - run.last() > 3) { tries.add(run.minBy { metres(shape[it], stops.first()) }); run = ArrayList() }; run.add(i) }
        tries.add(run.minBy { metres(shape[it], stops.first()) })
        var best: Pair<List<Pair<Double, Double>>, Double>? = null
        for (start in tries) {
            var at = start; var error = metres(shape[start], stops.first())
            for (stop in stops.drop(1)) {
                // forward only; stop looking once the line has clearly moved away again
                var found = at; var d = metres(shape[at], stop); var i = at + 1
                while (i < shape.size) { val m = metres(shape[i], stop); if (m < d) { d = m; found = i } else if (d < 80 && m > d + 250) break; i++ }
                at = found; error += d
            }
            error /= stops.size
            if (at > start && (best == null || error < best.second)) best = shape.subList(start, at + 1) to error
        }
        return best
    }
}
