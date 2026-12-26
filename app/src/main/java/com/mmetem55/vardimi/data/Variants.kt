package com.mmetem55.vardimi.data

/**
 * Extra routes of a line, and which live vehicle runs on which of them.
 * Direction comes from the vehicle's `yon`, the route from its `guzergahkodu` (e.g. 142B_G_D6029), the same codes the timetable uses.
 */
object Variants {
    /** [mark] is the short label used next to departure times, [label] the chip text, [dest] where this route ends. */
    class Info(val code: String, val mark: String, val label: String, val name: String, val dest: String, val km: Double, val hasShape: Boolean)

    private val NUMBERED = Regex("-\\d+")

    /** İETT writes the same mark as "(-1) ", "-1", "( I )" …: one form without brackets and spaces. */
    fun cleanMark(raw: String): String = raw.filterNot { it == '(' || it == ')' || it.isWhitespace() }.uppercase(java.util.Locale.forLanguageTag("tr"))

    /**
     * Extra (non-main) routes of one direction, as listed in the timetable. The official mark is used as it is;
     * a route without one is named after where it starts and ends. Many unmarked codes are the main route under another
     * timetable code; those are not listed, so their departures and vehicles count as the main route.
     */
    fun of(plan: List<Departure>, hat: String, dir: String, extra: (Int) -> String): List<Info> {
        val codes = plan.filter { it.yon == dir }.map { it.guzergah }.distinct().filter { !it.endsWith("_D0") }.sortedBy { c -> c.substringAfterLast("_D").toIntOrNull() ?: 0 }
            .filterNot { c -> plan.none { it.guzergah == c && it.isaret.isNotBlank() } && sameAsMain(c, hat, dir) }
        val used = HashSet<String>(); var n = 0
        // two short routes may share both ends; their length tells them apart
        val ends = codes.associateWith { endsOf(Shapes.variant(it)?.name) }
        return codes.map { c ->
            val official = plan.firstOrNull { it.guzergah == c && it.isaret.isNotBlank() }?.isaret?.let { cleanMark(it) }.orEmpty()
            var mark = official.ifBlank { n++; "*$n" }
            if (!used.add(mark)) { var k = 2; while (!used.add("$mark.$k")) k++; mark = "$mark.$k" }
            val label = when {
                official.isBlank() -> ends[c]?.let { e -> if (ends.values.count { it == e } > 1) "$e · ${((Shapes.variant(c)?.length ?: 0) / 1000.0).let { Math.round(it) }} km" else e } ?: extra(n)
                NUMBERED.matches(official) -> hat + mark
                else -> "$hat · $mark"
            }
            val shape = Shapes.variant(c)
            val name = shape?.name?.trim().orEmpty()
            Info(c, mark, label, name, name.substringAfterLast(" - ", "").trim(), (shape?.length ?: 0) / 1000.0, shape != null)
        }
    }

    private fun endsOf(name: String?): String? {
        val parts = name?.split(" - ")?.map { it.trim() }?.filter { it.isNotEmpty() && it != "(null)" }.orEmpty()
        return if (parts.size < 2) null else "${Tr.nice(parts.first())} → ${Tr.nice(parts.last())}"
    }

    private fun sameAsMain(code: String, hat: String, dir: String): Boolean {
        val shape = Shapes.variant(code) ?: return false
        val main = Shapes.variant("${hat}_${dir}_D0") ?: return false
        if (Math.abs(shape.length - main.length) > main.length * 0.02) return false
        val mainEnds = endsOf(main.name)
        return mainEnds == null || mainEnds == endsOf(shape.name)
    }

    /** Vehicles travelling in [dir]; the ones with an unknown direction are kept. */
    fun inDirection(vs: List<Vehicle>, dir: String) = vs.filter { it.yon == null || it.yon == dir }

    /**
     * Vehicles of the chosen route. With [variant] null (the main route) every vehicle that is not on one of the listed
     * extra routes stays, so a vehicle with an unknown or new route code is never lost.
     */
    fun onRoute(vs: List<Vehicle>, variant: String?, extras: List<Info>): List<Vehicle> =
        if (variant != null) vs.filter { it.guzergah == variant }
        else { val codes = extras.mapTo(HashSet()) { it.code }; vs.filter { it.guzergah == null || it.guzergah !in codes } }

    /** Stops of the main route that lie on the extra route's road geometry; all of them when there is no geometry. */
    fun stopsOn(hat: String, dir: String, variant: String?, stops: List<RouteStop>): List<RouteStop> {
        val shape = Shapes.variant(variant)?.takeIf { it.hat == hat && it.dir == dir } ?: return stops
        val (la, lo) = Shapes.points(shape); if (la.size < 2) return stops
        val near = stops.filter { distanceToLine(it.lat, it.lon, la, lo) < 45.0 }
        return if (near.size >= 2) near else stops
    }

    private fun distanceToLine(lat: Double, lon: Double, la: DoubleArray, lo: DoubleArray): Double {
        val kx = 111_320.0 * Math.cos(Math.toRadians(lat)); val ky = 110_540.0
        var best = Double.MAX_VALUE
        for (i in 0 until la.size - 1) {
            val ax = (lo[i] - lon) * kx; val ay = (la[i] - lat) * ky
            val dx = (lo[i + 1] - lo[i]) * kx; val dy = (la[i + 1] - la[i]) * ky
            val len = dx * dx + dy * dy
            val t = if (len == 0.0) 0.0 else (-(ax * dx + ay * dy) / len).coerceIn(0.0, 1.0)
            val x = ax + t * dx; val y = ay + t * dy
            best = minOf(best, x * x + y * y)
        }
        return Math.sqrt(best)
    }

    /** Points each vehicle along the road it is on, so the travel arrow is right from the very first sample. */
    fun headed(vs: List<Vehicle>, la: DoubleArray, lo: DoubleArray): List<Vehicle> {
        if (la.size < 2) return vs
        return vs.map { v ->
            val kx = Math.cos(Math.toRadians(v.lat))
            var best = Double.MAX_VALUE; var at = -1
            for (i in 0 until la.size - 1) {
                val x = ((lo[i] + lo[i + 1]) / 2 - v.lon) * kx; val y = (la[i] + la[i + 1]) / 2 - v.lat
                val d = x * x + y * y; if (d < best) { best = d; at = i }
            }
            if (at < 0 || Math.sqrt(best) * 111_000 > 250) return@map v // off the road (garage, diversion): keep what the samples say
            val from = maxOf(0, at - 1); val to = minOf(la.size - 1, at + 2)
            val h = (Math.toDegrees(Math.atan2((lo[to] - lo[from]) * kx, la[to] - la[from])) + 360) % 360
            v.copy(heading = h)
        }
    }
}
