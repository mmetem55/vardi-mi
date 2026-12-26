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
        pt(lat, lon, "\"door\":\"${esc(v.door)}\",\"fleet\":${if (focus) 0 else 1},\"hd\":${v.heading.toInt()},\"mv\":${if (focus || v.speed > 3) 1 else 0},\"img\":\"${if (selected) "vm-bus-sel" else "vm-bus"}\",\"sz\":${if (selected) 1.25 else 1.0},\"label\":\"${esc(v.door)}\"")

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
        val compact = kind in setOf("stop", "ferry", "minibus", "rail")
        val sizeDp = if (compact) 28f else 32f
        val s = (sizeDp * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val cv = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG); val c = s / 2f
        p.color = 0x4D000000; cv.drawCircle(c, c + 0.8f * dp, c - 0.9f * dp, p) // crisp depth shadow
        p.color = if (ring == 0xFFFFFFFF.toInt() || !compact) ring else 0xFFFFFFFF.toInt()
        cv.drawCircle(c, c, c - 1.3f * dp, p)
        p.color = fill; cv.drawCircle(c, c, c - 3.3f * dp, p)
        val g = readableOn(fill); p.color = g; p.style = Paint.Style.FILL
        when (kind) {
            "park" -> drawIconVec(cv, Icons.Filled.LocalParking, g, s)
            "garage" -> drawIconVec(cv, Icons.Filled.Warehouse, g, s)
            "rail" -> drawIconVec(cv, Icons.Filled.Train, g, s)
            "minibus" -> drawIconVec(cv, Icons.Filled.AirportShuttle, g, s)
            "ferry" -> drawIconVec(cv, Icons.Filled.DirectionsBoat, g, s)
            "stop" -> drawIconVec(cv, Icons.Filled.DirectionsBus, g, s, ratio = 0.56f)
            "origin" -> drawIconVec(cv, Icons.Filled.MyLocation, g, s, ratio = 0.56f)
            "dest" -> drawIconVec(cv, Icons.Filled.Flag, g, s, ratio = 0.56f)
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


    private fun drawIconVec(cv: Canvas, glyph: androidx.compose.ui.graphics.vector.ImageVector, color: Int, size: Int, ratio: Float = 0.54f) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.FILL }
        val side = size * ratio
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

    /** Modern high-contrast circular transit marker with the detailed bus silhouette (ic_bus_mono). */
    private fun busBitmap(ctx: Context, bg: Int, fg: Int, ring: Int, dp: Float, selected: Boolean = false): Bitmap {
        val s = (34 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val mid = s / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        if (selected) {
            p.color = (bg and 0x00FFFFFF) or 0x44000000 // soft selection glow
            c.drawCircle(mid, mid, mid, p)
        } else {
            p.color = 0x55000000 // soft depth shadow
            c.drawCircle(mid, mid + 0.9f * dp, mid - 1.2f * dp, p)
        }
        val ringR = if (selected) mid - 1.8f * dp else mid - 1.6f * dp
        p.color = ring; c.drawCircle(mid, mid, ringR, p)
        val fillR = ringR - (if (selected) 2.2f else 2.0f) * dp
        p.color = bg; c.drawCircle(mid, mid, fillR, p)
        ContextCompat.getDrawable(ctx, R.drawable.ic_bus_mono)?.mutate()?.let { d ->
            d.setTint(fg)
            val g = (s * 1.24f).toInt()
            val o = (s - g) / 2
            d.setBounds(o, o, o + g, o + g)
            d.draw(c)
        }
        return bmp
    }

    /** Small rounded chevron drawn repeatedly along the route line so the travel direction is readable. */
    private fun arrowBitmap(color: Int, dp: Float): Bitmap {
        val s = (13 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 2.0f * dp; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
        c.drawPath(Path().apply { moveTo(s * .32f, s * .24f); lineTo(s * .70f, s * .50f); lineTo(s * .32f, s * .76f) }, p); return bmp
    }

    /** Soft viewing cone for the heading of the user's own marker; the tip is at the centre. */
    private fun coneBitmap(dp: Float): Bitmap {
        val s = (120 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp); val h = s / 2f
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(h, h, h, intArrayOf(0x881A73E8.toInt(), 0x001A73E8), floatArrayOf(0.1f, 1f), android.graphics.Shader.TileMode.CLAMP) }
        c.drawPath(Path().apply { moveTo(h, h); arcTo(RectF(0f, 0f, s.toFloat(), s.toFloat()), -125f, 70f); close() }, p); return bmp
    }

    /** Tight rounded direction pointer emerging cleanly from the circular vehicle badge (drawn below veh-bus). */
    private fun wedgeBitmap(fill: Int, outline: Int, dp: Float): Bitmap {
        val s = (56 * dp).toInt(); val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888); val c = Canvas(bmp)
        val cx = s / 2f
        val path = Path().apply {
            moveTo(cx, 3.8f * dp)
            lineTo(cx + 6.4f * dp, 14.5f * dp)
            lineTo(cx - 6.4f * dp, 14.5f * dp)
            close()
        }
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = outline
            style = Paint.Style.STROKE
            strokeWidth = 3.0f * dp
            strokeJoin = Paint.Join.ROUND
            strokeCap = Paint.Cap.ROUND
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fill
            style = Paint.Style.FILL
        }
        c.drawPath(path, stroke)
        c.drawPath(path, body)
        return bmp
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
        val busBlue = if (c.dark) 0xFF2563EB.toInt() else 0xFF1D4ED8.toInt()
        val ringWhite = 0xFFFFFFFF.toInt()
        val wedgeOutline = if (c.dark) 0xCC0F172A.toInt() else 0x55000000
        st.addImage("vm-bus", busBitmap(ctx, busBlue, 0xFFFFFFFF.toInt(), ringWhite, density, selected = false))
        st.addImage("vm-bus-sel", busBitmap(ctx, c.tertiary, c.onTertiary, ringWhite, density, selected = true))
        st.addImage("vm-wedge", wedgeBitmap(ringWhite, wedgeOutline, density))
        st.addImage("vm-arrow", arrowBitmap(c.onPrimary, density))
        st.addImage("vm-user-cone", coneBitmap(density))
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
        st.addLayer(SymbolLayer("route-arrows", "route-src").withProperties(iconImage("vm-arrow"), symbolPlacement("line"), symbolSpacing(70f), iconAllowOverlap(true), iconIgnorePlacement(true), iconRotationAlignment("map"), iconSize(if (mini) 0.8f else 1f)))
        if (!mini) st.addLayer(CircleLayer("stops", "stops-src").withProperties(circleColor(c.surface), circleStrokeColor(c.tertiary), circleStrokeWidth(2f), circleRadius(5f)).also { it.minZoom = 14.2f })
        // route stops stay visible when zoomed out (they used to vanish below zoom 12.5); size grows with zoom
        st.addLayer(CircleLayer("rstops", "rstops-src").withProperties(
            circleColor(c.surface), circleStrokeColor(c.primary), circleStrokeWidth(2f),
            circleRadius(Expression.interpolate(Expression.linear(), Expression.zoom(), Expression.stop(9, if (mini) 3f else 2.2f), Expression.stop(12, if (mini) 3f else 3.4f), Expression.stop(15, if (mini) 3f else 5f)))))
        st.addLayer(CircleLayer("veh-dot", "veh-src").withProperties(circleColor(c.primary), circleStrokeColor(c.surface), circleStrokeWidth(1f), circleRadius(4f)).withFilter(Expression.eq(Expression.get("fleet"), 1)))
        st.addLayer(SymbolLayer("veh-wedge", "veh-src").withProperties(iconImage("vm-wedge"), iconRotate(Expression.get("hd")), iconRotationAlignment("map"), iconAllowOverlap(true), iconIgnorePlacement(true)).withFilter(Expression.eq(Expression.get("mv"), 1)))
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
        st.addLayer(SymbolLayer("user-dir", "user-src").withProperties(iconImage("vm-user-cone"), iconRotate(Expression.get("b")), iconRotationAlignment("map"), iconAllowOverlap(true), iconIgnorePlacement(true)).withFilter(Expression.eq(Expression.get("h"), 1)))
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
