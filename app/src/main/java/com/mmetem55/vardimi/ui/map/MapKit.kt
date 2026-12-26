package com.mmetem55.vardimi.ui.map

import androidx.compose.ui.graphics.asAndroidPath
import android.content.Context
import android.graphics.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.Icons
import androidx.activity.ComponentActivity
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.mmetem55.vardimi.R
import com.mmetem55.vardimi.data.Route
import com.mmetem55.vardimi.data.Shapes
import com.mmetem55.vardimi.data.Vehicle
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression
import org.maplibre.android.style.layers.*
import org.maplibre.android.style.layers.PropertyFactory.*
import org.maplibre.android.style.sources.GeoJsonSource

/** Shared MapLibre helpers (open data only: OpenStreetMap vector tiles by OpenFreeMap, no key). */
object MapKit {
    const val STYLE_LIGHT = "https://tiles.openfreemap.org/styles/positron"
    const val STYLE_DARK = "https://tiles.openfreemap.org/styles/dark"
    const val FONT = "Noto Sans Regular"
    val ISTANBUL: org.maplibre.android.geometry.LatLngBounds = org.maplibre.android.geometry.LatLngBounds.Builder()
        .include(org.maplibre.android.geometry.LatLng(40.70, 28.00)).include(org.maplibre.android.geometry.LatLng(41.60, 29.95)).build()

    class Colors(val primary: Int, val onPrimary: Int, val surface: Int, val tertiary: Int, val onTertiary: Int, val dark: Boolean)

    fun pt(lat: Double, lon: Double, props: String) = "{\"type\":\"Feature\",\"properties\":{$props},\"geometry\":{\"type\":\"Point\",\"coordinates\":[$lon,$lat]}}"
    /** GeoJSON for the user marker: [acc] metres, [bearing] degrees (NaN = no heading). */
    fun userPoint(lat: Double, lon: Double, acc: Float, bearing: Float): String =
        fc(pt(lat, lon, "\"m\":${acc.coerceIn(3f, 300f)},\"h\":${if (bearing.isNaN()) 0 else 1},\"b\":${if (bearing.isNaN()) 0 else bearing}"))

    fun fc(items: String) = "{\"type\":\"FeatureCollection\",\"features\":[$items]}"
    fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")

    fun vehicleFeature(v: Vehicle, lat: Double, lon: Double, focus: Boolean, selected: Boolean) =
        pt(lat, lon, "\"door\":\"${esc(v.door)}\",\"fleet\":${if (focus) 0 else 1},\"hd\":${v.heading.toInt()},\"mv\":${if (focus || v.speed > 3) 1 else 0},\"img\":\"${if (selected) "bus-sel" else "bus"}\",\"sz\":${if (selected) 1.25 else 1.0},\"label\":\"${esc(v.door)}\"")

    /** The points actually drawn for a line direction (bundled road geometry when present, else the stops) — used to fit the camera. */
    fun routePoints(r: Route?, dir: String, variant: String? = null): List<org.maplibre.android.geometry.LatLng>? {
        val d = if (r?.dirs?.containsKey(dir) == true) dir else r?.dirs?.keys?.firstOrNull() ?: return null
        Shapes.pick(r.hat, d, variant)?.let { sh -> val (la, lo) = Shapes.points(sh); if (la.size > 1) return List(la.size) { org.maplibre.android.geometry.LatLng(la[it], lo[it]) } }
        return r.dirs[d]?.map { org.maplibre.android.geometry.LatLng(it.lat, it.lon) }
    }

    /** Route line along the real roads when geometry is bundled (variant or main), else straight between stops; plus the stop points. */
    fun routeJson(r: Route?, dir: String, variant: String? = null): Pair<String, String> {
        val d = if (r?.dirs?.containsKey(dir) == true) dir else r?.dirs?.keys?.firstOrNull() ?: return fc("") to fc("")
        val list = r.dirs[d]?.let { com.mmetem55.vardimi.data.Variants.stopsOn(r.hat, d, variant, it) } ?: return fc("") to fc("")
        val sh = Shapes.pick(r.hat, d, variant)
        val line = if (sh != null) Shapes.points(sh).let { (la, lo) -> StringBuilder("[").also { sb -> for (k in la.indices) { if (k > 0) sb.append(','); sb.append('[').append(lo[k]).append(',').append(la[k]).append(']') } }.append(']').toString() }
        else list.joinToString(",", "[", "]") { "[${it.lon},${it.lat}]" }
        return fc("{\"type\":\"Feature\",\"properties\":{},\"geometry\":{\"type\":\"LineString\",\"coordinates\":$line}}") to
            fc(list.joinToString(",") { pt(it.lat, it.lon, "\"c\":${it.code}") })
    }


    /** GeoJSON for the clean-map mode. */
    fun poiImageName(kind: String, color: Int, selected: Boolean) = "poi-$kind-${String.format("%06X", color and 0xFFFFFF)}" + if (selected) "-s" else ""

    fun poiJson(set: PoiSet?, selected: String?): Pair<String, String> {
        if (set == null) return fc("") to fc("")
        val pts = set.points.joinToString(",") { p ->
            val sel = p.id == selected
            pt(p.lat, p.lon, "\"id\":\"${esc(p.id)}\",\"t\":\"${esc(p.title)}\",\"img\":\"${poiImageName(p.kind, p.color, sel)}\",\"sz\":${if (sel) 1.25 else 0.9}")
        }
        val line = set.parts?.let { parts ->
            fc(parts.filter { it.points.size > 1 }.joinToString(",") { p ->
                "{\"type\":\"Feature\",\"properties\":{\"c\":\"${String.format("#%06X", p.color and 0xFFFFFF)}\",\"d\":${if (p.walk) 1 else 0}},\"geometry\":{\"type\":\"LineString\",\"coordinates\":${p.points.joinToString(",", "[", "]") { "[${it.second},${it.first}]" }}}}"
            })
        } ?: set.line?.takeIf { it.size > 1 }?.let { l ->
            fc("{\"type\":\"Feature\",\"properties\":{\"c\":\"${String.format("#%06X", (set.lineColor ?: 0x3D6FE0) and 0xFFFFFF)}\"},\"geometry\":{\"type\":\"LineString\",\"coordinates\":${l.joinToString(",", "[", "]") { "[${it.second},${it.first}]" }}}}")
        } ?: fc("")
        return line to fc(pts)
    }

    /** Registers one marker image per (kind, colour, selected) the set needs; ring/background follow the current theme. */
    fun ensurePoiImages(ctx: Context, st: Style, set: PoiSet, c: Colors, density: Float) {
        for ((kind, color) in set.points.map { it.kind to it.color }.distinct()) for (sel in listOf(false, true)) {
            val name = poiImageName(kind, color, sel)
            if (st.getImage(name) == null) st.addImage(name, poiBitmap(ctx, kind, color, if (sel) c.tertiary else c.surface, density))
        }
    }

    private fun readableOn(argb: Int): Int { val l = (0.299 * Color.red(argb) + 0.587 * Color.green(argb) + 0.114 * Color.blue(argb)) / 255; return if (l > .62) 0xFF1B1B1F.toInt() else Color.WHITE }

    private val markers = HashMap<String, android.graphics.Bitmap>()

    /** Marker images of the place layer: image id, kind and a name that selects the glyph. */
    val PLACE_MARKERS: List<Triple<String, String, String>> = (0..20).map { Triple("pl-$it", "osm:$it", "") } +
        Triple("pl-church", "osm:6", "Kilise") + Triple("pl-synagogue", "osm:6", "Sinagog")

    /** A round coloured badge with the white glyph of the category. */
    private fun placeMarker(glyph: androidx.compose.ui.graphics.vector.ImageVector, color: Int, ring: Int, density: Float): android.graphics.Bitmap {
        val size = (20 * density).toInt().coerceAtLeast(20)
        val out = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(out); val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.color = ring; canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        paint.color = color; canvas.drawCircle(size / 2f, size / 2f, size / 2f - 1.2f * density, paint)
        paint.color = android.graphics.Color.WHITE
        val side = size * 0.58f
        canvas.translate((size - side) / 2f, (size - side) / 2f); canvas.scale(side / glyph.viewportWidth, side / glyph.viewportHeight)
        fun draw(node: androidx.compose.ui.graphics.vector.VectorNode) {
            when (node) {
                is androidx.compose.ui.graphics.vector.VectorGroup -> node.forEach { draw(it) }
                is androidx.compose.ui.graphics.vector.VectorPath ->
                    canvas.drawPath(androidx.compose.ui.graphics.vector.PathParser().addPathNodes(node.pathData).toPath().asAndroidPath(), paint)
            }
        }
        draw(glyph.root)
        return out
    }

    /** Compact round marker: ring in the theme surface colour, fill in the place colour, a simple glyph for the kind of place. */
    private fun poiBitmap(ctx: Context, kind: String, fill: Int, ring: Int, dp: Float): Bitmap {
        val s = (32 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val c = s / 2f
        p.color = 0x33000000; cv.drawCircle(c, c + 0.8f * dp, s / 2f - 1f * dp, p) // soft shadow
        p.color = ring; cv.drawCircle(c, c, s / 2f - 1.5f * dp, p)
        p.color = fill; cv.drawCircle(c, c, s / 2f - 4f * dp, p)
        val g = readableOn(fill); p.color = g; p.style = Paint.Style.FILL
        when (kind) {
            "park" -> { p.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD); p.textSize = s * 0.46f; p.textAlign = Paint.Align.CENTER; cv.drawText("P", c, c + p.textSize * 0.35f, p) }
            "garage" -> {
                val w = s * 0.46f; val h = s * 0.34f; val l = c - w / 2; val t = c - h / 2 + s * 0.04f
                cv.drawPath(Path().apply { moveTo(l - 0.03f * s, t + 0.02f * s); lineTo(c, t - 0.14f * s); lineTo(l + w + 0.03f * s, t + 0.02f * s); close() }, p)
                cv.drawRect(l, t + 0.02f * s, l + w, t + h, p); p.color = fill; cv.drawRect(c - 0.09f * s, t + h * 0.42f, c + 0.09f * s, t + h, p)
            }
            "rail" -> {
                // train seen from the front on its track: domed cab, one window, two lamps, spreading rails (unlike the bus glyph)
                val w = s * 0.34f; val l = c - w / 2; val t = s * 0.23f; val b = s * 0.64f
                cv.drawPath(Path().apply { addRoundRect(RectF(l, t, l + w, b), floatArrayOf(w * .5f, w * .5f, w * .5f, w * .5f, w * .16f, w * .16f, w * .16f, w * .16f), Path.Direction.CW) }, p)
                p.color = fill; cv.drawRoundRect(RectF(l + .045f * s, t + .09f * s, l + w - .045f * s, t + .22f * s), .03f * s, .03f * s, p)
                cv.drawCircle(l + .085f * s, b - .075f * s, .033f * s, p); cv.drawCircle(l + w - .085f * s, b - .075f * s, .033f * s, p)
                p.color = g; p.style = Paint.Style.STROKE; p.strokeWidth = .05f * s; p.strokeCap = Paint.Cap.ROUND
                cv.drawLine(l + .08f * s, b + .03f * s, l - .01f * s, s * 0.79f, p); cv.drawLine(l + w - .08f * s, b + .03f * s, l + w + .01f * s, s * 0.79f, p)
                cv.drawLine(l + .05f * s, s * 0.73f, l + w - .05f * s, s * 0.73f, p); p.style = Paint.Style.FILL
            }
            "minibus", "ferry" -> ContextCompat.getDrawable(ctx, if (kind == "ferry") R.drawable.ic_ferry_mono else R.drawable.ic_minibus_mono)?.mutate()?.let { d ->
                d.setTint(g); val gg = (s * 0.52f).toInt(); val o = (s - gg) / 2; d.setBounds(o, o, o + gg, o + gg); d.draw(cv) }
            "stop" -> ContextCompat.getDrawable(ctx, R.drawable.ic_bus_mono)?.mutate()?.let { d -> d.setTint(g); val gg = (s * 1.1f).toInt(); val o = (s - gg) / 2; d.setBounds(o, o, o + gg, o + gg); d.draw(cv) }
            "istanbulkart" -> drawIconVec(cv, Icons.Filled.CreditCard, g, s)
            "wifi" -> drawIconVec(cv, Icons.Filled.Wifi, g, s)
            "ev" -> drawIconVec(cv, Icons.Filled.EvStation, g, s)
            "taxi" -> drawIconVec(cv, Icons.Filled.LocalTaxi, g, s)
            "vehicle" -> drawIconVec(cv, Icons.Filled.DirectionsBus, g, s)
            "pharmacy" -> drawIconVec(cv, Icons.Filled.LocalPharmacy, g, s)
            "air" -> drawIconVec(cv, Icons.Filled.Air, g, s)
            "quake" -> drawIconVec(cv, Icons.Filled.Sensors, g, s)
            "accident" -> drawIconVec(cv, Icons.Filled.CarCrash, g, s)
            "breakdown" -> drawIconVec(cv, Icons.Filled.CarRepair, g, s)
            "work", "rough_road" -> drawIconVec(cv, Icons.Filled.Construction, g, s)
            "notice" -> drawIconVec(cv, Icons.Filled.Warning, g, s)
            else -> cv.drawCircle(c, c, s * 0.12f, p)
        }
        return bmp
    }


    private fun drawIconVec(cv: Canvas, glyph: androidx.compose.ui.graphics.vector.ImageVector, color: Int, size: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        val side = size * 0.52f
        cv.save()
        cv.translate((size - side) / 2f, (size - side) / 2f)
        cv.scale(side / glyph.viewportWidth, side / glyph.viewportHeight)
        fun draw(node: androidx.compose.ui.graphics.vector.VectorNode) {
            when (node) {
                is androidx.compose.ui.graphics.vector.VectorGroup -> node.forEach { draw(it) }
                is androidx.compose.ui.graphics.vector.VectorPath ->
                    cv.drawPath(androidx.compose.ui.graphics.vector.PathParser().addPathNodes(node.pathData).toPath().asAndroidPath(), paint)
            }
        }
        draw(glyph.root)
        cv.restore()
    }

    /** Traffic event glyphs, drawn on a 24 x 24 grid in the middle of the marker. [p] holds the glyph colour. */
    private fun eventGlyph(cv: Canvas, p: Paint, kind: String, fill: Int, s: Int) {
        val g = p.color
        cv.save(); cv.translate(s * 0.19f, s * 0.19f); cv.scale(s * 0.62f / 24f, s * 0.62f / 24f)
        fun shape(vararg xy: Float) = cv.drawPath(Path().apply { moveTo(xy[0], xy[1]); for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1]); close() }, p)
        fun wheel(x: Float, y: Float) { p.color = fill; cv.drawCircle(x, y, 2.9f, p); p.color = g; cv.drawCircle(x, y, 1.9f, p) }
        when (kind) {
            "accident" -> { // two cars hitting head on, with a burst above
                for (side in 0..1) {
                    cv.save(); if (side == 1) cv.scale(-1f, 1f, 12f, 12f); cv.rotate(-9f, 6f, 17f)
                    cv.drawRoundRect(RectF(0.4f, 14f, 11.2f, 18.6f), 1.6f, 1.6f, p); shape(1.8f, 14.4f, 3.6f, 10.6f, 7.8f, 10.6f, 10f, 14.4f)
                    wheel(3.2f, 18.8f); wheel(8.4f, 18.8f); cv.restore()
                }
                shape(12f, 0.6f, 13.3f, 5.2f, 17.2f, 2.8f, 15.2f, 7f, 19.6f, 8f, 14.8f, 9.4f, 12f, 12.6f, 9.2f, 9.4f, 4.4f, 8f, 8.8f, 7f, 6.8f, 2.8f, 10.7f, 5.2f)
            }
            "breakdown" -> { // a car with its bonnet up and smoke
                cv.drawRoundRect(RectF(1f, 13f, 23f, 18f), 2f, 2f, p); shape(3f, 13.4f, 5.4f, 7.6f, 12.4f, 7.6f, 14.6f, 13.4f)
                shape(15f, 12.4f, 21.6f, 6.4f, 23f, 8f, 17.4f, 13.2f)
                cv.drawCircle(17.4f, 5.6f, 1.5f, p); cv.drawCircle(15.4f, 2.4f, 2f, p)
                wheel(6.2f, 18.4f); wheel(17.8f, 18.4f)
            }
            "work" -> { // traffic cone with two bands
                shape(10.2f, 1.5f, 13.8f, 1.5f, 19f, 19f, 5f, 19f); cv.drawRoundRect(RectF(1.5f, 19f, 22.5f, 22.5f), 1.2f, 1.2f, p)
                p.color = fill; shape(8.7f, 6.8f, 15.3f, 6.8f, 16.2f, 9.9f, 7.8f, 9.9f); shape(7f, 13f, 17f, 13f, 17.9f, 16f, 6.1f, 16f)
            }
            else -> { // warning triangle
                p.strokeWidth = 2f; p.strokeJoin = Paint.Join.ROUND; p.style = Paint.Style.FILL_AND_STROKE
                shape(12f, 2f, 23f, 21f, 1f, 21f)
                p.style = Paint.Style.FILL; p.color = fill; cv.drawRoundRect(RectF(10.7f, 8f, 13.3f, 15f), 1.3f, 1.3f, p); cv.drawCircle(12f, 18f, 1.5f, p)
            }
        }
        p.color = g; p.style = Paint.Style.FILL; cv.restore()
    }

    private fun busBitmap(ctx: Context, bg: Int, fg: Int, ring: Int, dp: Float): Bitmap {
        val s = (34 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.color = ring; c.drawCircle(s / 2f, s / 2f, s / 2f, p); p.color = bg; c.drawCircle(s / 2f, s / 2f, s / 2f - 2.5f * dp, p)
        ContextCompat.getDrawable(ctx, R.drawable.ic_bus_mono)?.mutate()?.let { d -> d.setTint(fg); val g = (s * 1.35f).toInt(); val o = (s - g) / 2; d.setBounds(o, o, o + g, o + g); d.draw(c) }
        return bmp
    }

    /** Small chevron drawn repeatedly along the route line so the travel direction is readable. */
    private fun arrowBitmap(color: Int, dp: Float): Bitmap {
        val s = (14 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 2.2f * dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        c.drawPath(Path().apply { moveTo(s * .30f, s * .22f); lineTo(s * .72f, s * .5f); lineTo(s * .30f, s * .78f) }, p); return bmp
    }

    /** Soft viewing cone for the heading of the user's own marker; the tip is at the centre. */
    private fun coneBitmap(dp: Float): Bitmap {
        val s = (120 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val h = s / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(h, h, h, intArrayOf(0x881A73E8.toInt(), 0x001A73E8), floatArrayOf(0.1f, 1f), android.graphics.Shader.TileMode.CLAMP) }
        c.drawPath(Path().apply { moveTo(h, h); arcTo(RectF(0f, 0f, s.toFloat(), s.toFloat()), -125f, 70f); close() }, p); return bmp
    }

    private fun wedgeBitmap(color: Int, dp: Float): Bitmap {
        val s = (60 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val path = Path().apply { moveTo(s / 2f, 1.5f * dp); lineTo(s / 2f + 7 * dp, 13 * dp); lineTo(s / 2f - 7 * dp, 13 * dp); close() }
        c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }); return bmp
    }

    /** OpenFreeMap's dark style is very low-contrast: lift roads, labels, water and parks. */
    private fun improveDark(st: Style) {
        fun line(id: String, c: String) { (st.getLayer(id) as? LineLayer)?.setProperties(lineColor(Color.parseColor(c))) }
        fun fill(id: String, c: String) { (st.getLayer(id) as? FillLayer)?.setProperties(fillColor(Color.parseColor(c))) }
        fill("water", "#0F1D2E"); fill("building", "#17181B"); fill("landuse_park", "#0E1A13"); fill("landcover_wood", "#0C170F"); fill("landuse_residential", "#0F1012")
        line("highway_path", "#2A2C31"); line("highway_minor", "#2E3036"); line("highway_major_inner", "#40434C"); line("highway_major_subtle", "#40434C")
        line("highway_motorway_inner", "#585D69"); line("highway_motorway_subtle", "#585D69"); line("railway_transit", "#5A5F6B"); line("railway", "#4A4E58")
        st.layers.filterIsInstance<SymbolLayer>().filter { it.id.startsWith("place_") || it.id.startsWith("highway_name") || it.id.startsWith("water_name") }
            .forEach { it.setProperties(textColor(Expression.rgb(184, 190, 201)), textHaloColor(Expression.rgb(0, 0, 0)), textHaloWidth(1.3f)) }
    }

    /** Sources + layers used by both the big map and the line-screen mini map. */
    fun install(ctx: Context, st: Style, c: Colors, density: Float, mini: Boolean) {
        if (c.dark) improveDark(st)
        st.addImage("bus", busBitmap(ctx, c.primary, c.onPrimary, c.surface, density))
        st.addImage("bus-sel", busBitmap(ctx, c.tertiary, c.onTertiary, c.surface, density))
        st.addImage("wedge", wedgeBitmap(c.primary, density))
        st.addImage("arrow", arrowBitmap(c.onPrimary, density))
        st.addImage("user-cone", coneBitmap(density))
        val empty = fc("")
        listOf("traffic", "route", "stops", "rstops", "veh", "user", "poi-line", "poi-pt", "place").forEach { st.addSource(GeoJsonSource("$it-src", empty)) }
        fun width(a: Float, b: Float, c: Float) = lineWidth(Expression.interpolate(Expression.exponential(1.5f), Expression.zoom(), Expression.stop(10, a), Expression.stop(14, b), Expression.stop(18, c)))
        st.addLayer(LineLayer("traffic", "traffic-src").withProperties(lineColor(Expression.toColor(Expression.get("color"))), lineCap("round"), lineJoin("round"), lineOpacity(0.9f), width(1.4f, 3f, 8f))
            .withFilter(Expression.eq(Expression.get("k"), 0)))
        st.addLayer(LineLayer("traffic-major", "traffic-src").withProperties(lineColor(Expression.toColor(Expression.get("color"))), lineCap("round"), lineJoin("round"), lineOpacity(0.95f), width(2.6f, 5.2f, 12f))
            .withFilter(Expression.eq(Expression.get("k"), 1)))
        if (!mini) {
            // under every transit layer: routes, stops and vehicles keep their room, places fill what is left
            st.addSource(GeoJsonSource("places-src", empty))
            for ((id, kind, name) in PLACE_MARKERS) st.addImage(id, markers.getOrPut("$id/${c.surface}/$density") { placeMarker(com.mmetem55.vardimi.ui.screens.placeGlyph(kind, name), com.mmetem55.vardimi.ui.screens.placeColor(kind), c.surface, density) })
            st.addLayer(SymbolLayer("places", "places-src").withProperties(
                iconImage(Expression.get("i")), textField(Expression.get("n")), textFont(arrayOf(FONT)), textSize(11f), textMaxWidth(8f), textAnchor("top"), textOffset(arrayOf(0f, 1f)), textOptional(true),
                textColor(Expression.toColor(Expression.get("c"))), textHaloColor(if (c.dark) "#14161A" else "#FFFFFF"), textHaloWidth(1.5f), symbolSortKey(Expression.get("r")),
                iconPadding(9f), textPadding(4f),
            ).also { it.minZoom = 13.8f })
        }
        st.addLayer(LineLayer("route", "route-src").withProperties(lineColor(c.primary), lineWidth(if (mini) 4f else 5f), lineCap("round"), lineJoin("round"), lineOpacity(0.9f)))
        st.addLayer(SymbolLayer("route-arrows", "route-src").withProperties(iconImage("arrow"), symbolPlacement("line"), symbolSpacing(70f), iconAllowOverlap(true), iconIgnorePlacement(true), iconRotationAlignment("map"), iconSize(if (mini) 0.8f else 1f)))
        if (!mini) st.addLayer(CircleLayer("stops", "stops-src").withProperties(circleColor(c.surface), circleStrokeColor(c.tertiary), circleStrokeWidth(2f), circleRadius(5f)).also { it.minZoom = 14.2f })
        // route stops stay visible when zoomed out (they used to vanish below zoom 12.5); size grows with zoom
        st.addLayer(CircleLayer("rstops", "rstops-src").withProperties(
            circleColor(c.surface), circleStrokeColor(c.primary), circleStrokeWidth(2f),
            circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(9, if (mini) 3f else 2.2f), Expression.stop(12, if (mini) 3f else 3.4f), Expression.stop(15, if (mini) 3f else 5f)))))
        st.addLayer(CircleLayer("veh-dot", "veh-src").withProperties(circleColor(c.primary), circleStrokeColor(c.surface), circleStrokeWidth(1f), circleRadius(4f)).withFilter(Expression.eq(Expression.get("fleet"), 1)))
        st.addLayer(SymbolLayer("veh-wedge", "veh-src").withProperties(iconImage("wedge"), iconRotate(Expression.get("hd")), iconRotationAlignment("map"), iconAllowOverlap(true), iconIgnorePlacement(true)).withFilter(Expression.eq(Expression.get("mv"), 1)))
        st.addLayer(SymbolLayer("veh-bus", "veh-src").withProperties(
            iconImage(Expression.get("img")), iconSize(Expression.get("sz")), iconAllowOverlap(true), iconIgnorePlacement(true),
            textField(if (mini) "" else "{label}"), textFont(arrayOf(FONT)), textSize(11f), textOffset(arrayOf(0f, 2.0f)), textAllowOverlap(false),
            textColor(if (c.dark) 0xFFE2E2E6.toInt() else 0xFF1A1C1E.toInt()), textHaloColor(c.surface), textHaloWidth(1.6f),
        ).withFilter(Expression.eq(Expression.get("fleet"), 0)))
        if (!mini) {
            st.addLayer(LineLayer("poi-line", "poi-line-src").withProperties(lineColor(Expression.toColor(Expression.get("c"))), lineWidth(5f), lineCap("round"), lineJoin("round"), lineOpacity(0.95f))
                .withFilter(Expression.neq(Expression.get("d"), 1)))
            st.addLayer(LineLayer("poi-walk", "poi-line-src").withProperties(lineColor(Expression.toColor(Expression.get("c"))), lineWidth(4.5f), lineCap("round"), lineDasharray(arrayOf(0.1f, 1.7f)))
                .withFilter(Expression.eq(Expression.get("d"), 1)))
            st.addLayer(SymbolLayer("poi-pt", "poi-pt-src").withProperties(iconImage(Expression.get("img")), iconSize(Expression.get("sz")), iconAllowOverlap(true), iconIgnorePlacement(true)))
            st.addLayer(SymbolLayer("poi-label", "poi-pt-src").withProperties(
                textField("{t}"), textFont(arrayOf(FONT)), textSize(11f), textOffset(arrayOf(0f, 1.5f)), textAnchor("top"), textOptional(true),
                textColor(if (c.dark) 0xFFE2E2E6.toInt() else 0xFF1A1C1E.toInt()), textHaloColor(c.surface), textHaloWidth(1.6f)).also { it.minZoom = 12f })
        }
        if (!mini) {
            st.addLayer(CircleLayer("place-dot", "place-src").withProperties(circleColor(c.tertiary), circleStrokeColor(0xFFFFFFFF.toInt()), circleStrokeWidth(3f), circleRadius(9f)))
            st.addLayer(SymbolLayer("place-label", "place-src").withProperties(textField("{t}"), textFont(arrayOf(FONT)), textSize(12f), textOffset(arrayOf(0f, 1.4f)), textAnchor("top"), textAllowOverlap(true),
                textColor(if (c.dark) 0xFFE2E2E6.toInt() else 0xFF1A1C1E.toInt()), textHaloColor(c.surface), textHaloWidth(1.6f)))
        }
        val blue = 0xFF1A73E8.toInt()
        // accuracy ring (metres -> pixels via the zoom-dependent metres per pixel at Istanbul's latitude)
        st.addLayer(CircleLayer("user-acc", "user-src").withProperties(circleColor(blue), circleOpacity(0.14f), circleStrokeColor(blue), circleStrokeOpacity(0.3f), circleStrokeWidth(1f),
            circleRadius(Expression.interpolate(Expression.exponential(2f), Expression.zoom(), Expression.stop(10, Expression.division(Expression.get("m"), Expression.literal(115.3f))), Expression.stop(20, Expression.division(Expression.get("m"), Expression.literal(0.1126f)))))))
        st.addLayer(SymbolLayer("user-dir", "user-src").withProperties(iconImage("user-cone"), iconRotate(Expression.get("b")), iconRotationAlignment("map"), iconAllowOverlap(true), iconIgnorePlacement(true)).withFilter(Expression.eq(Expression.get("h"), 1)))
        st.addLayer(CircleLayer("user", "user-src").withProperties(circleColor(blue), circleStrokeColor(0xFFFFFFFF.toInt()), circleStrokeWidth(3f), circleRadius(8f)))
    }
}

fun Style.src(id: String) = getSourceAs<GeoJsonSource>("$id-src")

/** MapView whose lifecycle follows the host activity; textureMode lets it live inside scrolling/clipped Compose layouts. */
@Composable
fun rememberMapView(textureMode: Boolean = false): MapView {
    val ctx = LocalContext.current
    val lifecycle = (ctx as ComponentActivity).lifecycle
    val mv = remember { MapView(ctx, MapLibreMapOptions.createFromAttributes(ctx).textureMode(textureMode)) }
    DisposableEffect(mv) {
        mv.onCreate(null)
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> mv.onStart(); Lifecycle.Event.ON_RESUME -> mv.onResume()
                Lifecycle.Event.ON_PAUSE -> mv.onPause(); Lifecycle.Event.ON_STOP -> mv.onStop()
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) mv.onStart()
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) mv.onResume()
        onDispose { lifecycle.removeObserver(obs); mv.onPause(); mv.onStop(); mv.onDestroy() }
    }
    return mv
}

@Composable
fun mapColors(dark: Boolean): MapKit.Colors {
    val cs = androidx.compose.material3.MaterialTheme.colorScheme
    return MapKit.Colors(cs.primary.toArgb(), cs.onPrimary.toArgb(), cs.surface.toArgb(), cs.tertiary.toArgb(), cs.onTertiary.toArgb(), dark)
}
