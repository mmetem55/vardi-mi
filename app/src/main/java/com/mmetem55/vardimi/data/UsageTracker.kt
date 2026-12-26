package com.mmetem55.vardimi.data

import android.app.backup.BackupManager
import android.content.Context
import android.content.SharedPreferences
import com.mmetem55.vardimi.system.Notifier
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale

/**
 * Lightweight, privacy-first local monthly & yearly usage tracker ("Wrapped").
 *
 * - Stores aggregate counts for opened lines and stops across all transit modes
 *   (bus, metrobus, rail, minibus, ferry, stop) plus hour/weekday distributions.
 * - Keeps past months (`m_YYYY_MM`) and past years (`y_YYYY`) locally.
 * - No personal data, no network calls, no encryption needed.
 * - Stored in the "usage" SharedPreferences file and backed up alongside favourites
 *   by [com.mmetem55.vardimi.system.VardiBackupAgent].
 * - Enabled by default; toggleable in Settings below favourite-line announcements.
 */
object UsageTracker {
    private const val PREF_NAME = "usage"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_LABELS = "labels"
    private const val KEY_LAST_NOTIFIED = "last_notified_period"
    private const val MAX_ITEMS = 200
    private const val MAX_LABELS = 400
    private const val DEDUPE_MS = 2_000L
    private const val BACKUP_THROTTLE_MS = 15 * 60_000L

    private val MONTH_NAMES = arrayOf(
        "Ocak", "Şubat", "Mart", "Nisan", "Mayıs", "Haziran",
        "Temmuz", "Ağustos", "Eylül", "Ekim", "Kasım", "Aralık",
    )

    val enabled = MutableStateFlow(true)

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var appCtx: Context? = null
    @Volatile private var lastKey = ""
    @Volatile private var lastAt = 0L
    @Volatile private var lastBackupPing = 0L

    fun monthName(month1To12: Int): String = MONTH_NAMES.getOrElse(month1To12 - 1) { "$month1To12" }

    fun init(ctx: Context) {
        val c = ctx.applicationContext
        appCtx = c
        prefs = c.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        reload()
    }

    fun reload() {
        val p = prefs ?: return
        enabled.value = p.getBoolean(KEY_ENABLED, true)
    }

    fun setEnabled(on: Boolean) {
        enabled.value = on
        prefs?.edit()?.putBoolean(KEY_ENABLED, on)?.apply()
        pingBackup(force = true)
    }

    fun clear() {
        prefs?.edit()?.clear()?.putBoolean(KEY_ENABLED, enabled.value)?.apply()
        pingBackup(force = true)
    }

    /** Records opening a transit line of mode: "bus", "metrobus", "rail", "minibus", or "ferry". */
    fun recordLine(mode: String, id: String, label: String = id) {
        val cleanId = id.trim()
        if (cleanId.isEmpty()) return
        val cleanMode = mode.trim().lowercase(Locale.ROOT).ifEmpty { "bus" }
        record(bucket = "lines", mode = cleanMode, key = "$cleanMode:$cleanId", label = label.trim().ifEmpty { cleanId })
    }

    /** Records opening a stop by its code. */
    fun recordStop(code: Int, name: String = "") {
        if (code <= 0) return
        record(bucket = "stops", mode = "stop", key = code.toString(), label = name.trim().ifEmpty { code.toString() })
    }

    private fun monthKey(year: Int, month: Int): String = "m_%04d_%02d".format(Locale.US, year, month)
    private fun yearKey(year: Int): String = "y_%04d".format(Locale.US, year)

    private fun updateBucket(
        p: SharedPreferences,
        storeKey: String,
        bucket: String,
        mode: String,
        itemKey: String,
        hour: Int,
        dow: Int,
    ): String {
        val root = runCatching { JSONObject(p.getString(storeKey, null) ?: "{}") }.getOrDefault(JSONObject())

        val map = root.optJSONObject(bucket) ?: JSONObject().also { root.put(bucket, it) }
        map.put(itemKey, map.optInt(itemKey, 0) + 1)
        trimMapIfNeeded(map, MAX_ITEMS)

        val modes = root.optJSONObject("modes") ?: JSONObject().also { root.put("modes", it) }
        modes.put(mode, modes.optInt(mode, 0) + 1)

        val hours = root.optJSONArray("hours") ?: JSONArray().also { arr ->
            repeat(24) { arr.put(0) }
            root.put("hours", arr)
        }
        while (hours.length() < 24) hours.put(0)
        hours.put(hour, hours.optInt(hour, 0) + 1)

        val days = root.optJSONArray("days") ?: JSONArray().also { arr ->
            repeat(7) { arr.put(0) }
            root.put("days", arr)
        }
        while (days.length() < 7) days.put(0)
        days.put(dow, days.optInt(dow, 0) + 1)

        root.put("total", root.optInt("total", 0) + 1)
        return root.toString()
    }

    private fun record(bucket: String, mode: String, key: String, label: String) {
        if (!enabled.value) return
        val p = prefs ?: return
        val now = System.currentTimeMillis()
        val dedupeKey = "$bucket|$key"
        synchronized(this) {
            if (dedupeKey == lastKey && now - lastAt < DEDUPE_MS) return
            lastKey = dedupeKey
            lastAt = now

            val cal = Calendar.getInstance(Repo.IST)
            cal.timeInMillis = now
            val year = cal.get(Calendar.YEAR)
            val month = cal.get(Calendar.MONTH) + 1
            val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
            val dow = when (cal.get(Calendar.DAY_OF_WEEK)) {
                Calendar.MONDAY -> 0
                Calendar.TUESDAY -> 1
                Calendar.WEDNESDAY -> 2
                Calendar.THURSDAY -> 3
                Calendar.FRIDAY -> 4
                Calendar.SATURDAY -> 5
                else -> 6
            }

            val yKey = yearKey(year)
            val mKey = monthKey(year, month)
            val yJson = updateBucket(p, yKey, bucket, mode, key, hour, dow)
            val mJson = updateBucket(p, mKey, bucket, mode, key, hour, dow)

            val editor = p.edit()
                .putString(yKey, yJson)
                .putString(mKey, mJson)

            if (label.isNotEmpty()) {
                val labels = runCatching { JSONObject(p.getString(KEY_LABELS, null) ?: "{}") }.getOrDefault(JSONObject())
                val lKey = if (bucket == "stops") "s:$key" else key
                if (labels.optString(lKey) != label) {
                    labels.put(lKey, label.take(64))
                    if (labels.length() > MAX_LABELS) {
                        val first = labels.keys().next()
                        labels.remove(first)
                    }
                    editor.putString(KEY_LABELS, labels.toString())
                }
            }
            editor.apply()
        }
        pingBackup(force = false)
    }

    private fun trimMapIfNeeded(obj: JSONObject, max: Int) {
        if (obj.length() <= max) return
        val entries = ArrayList<Pair<String, Int>>(obj.length())
        val it = obj.keys()
        while (it.hasNext()) {
            val k = it.next()
            entries.add(k to obj.optInt(k, 0))
        }
        entries.sortBy { it.second }
        val drop = obj.length() - max
        for (i in 0 until drop) {
            obj.remove(entries[i].first)
        }
    }

    private fun pingBackup(force: Boolean) {
        val c = appCtx ?: return
        val now = System.currentTimeMillis()
        if (!force && now - lastBackupPing < BACKUP_THROTTLE_MS) return
        lastBackupPing = now
        runCatching { BackupManager.dataChanged(c.packageName) }.let {}
    }

    /**
     * Checks whether a finished month or year summary is ready and sends at most ONE notification:
     * - When January starts (December ended): sends ONLY "<year> yılı özetin hazır!" (no duplicate monthly alert).
     * - On any other month start (Feb..Dec): sends "<month> ayı özetin hazır!".
     */
    fun checkAndNotify(ctx: Context) {
        if (prefs == null) init(ctx)
        if (!Repo.notifyOn.value || !enabled.value || !Notifier.allowed(ctx)) return
        val p = prefs ?: return

        val cal = Calendar.getInstance(Repo.IST)
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH) + 1 // 1..12

        val periodKey: String
        val title: String
        val body: String
        val total: Int

        if (curMonth == 1) {
            val prevYear = curYear - 1
            periodKey = yearKey(prevYear)
            total = readTotal(p, periodKey)
            title = "$prevYear yılı özetin hazır!"
            body = "Yıl boyunca en çok kullandığın hatları ve durakları görmek için dokun."
        } else {
            val prevMonth = curMonth - 1
            periodKey = monthKey(curYear, prevMonth)
            total = readTotal(p, periodKey)
            title = "${monthName(prevMonth)} ayı özetin hazır!"
            body = "Geçen ay en çok açtığın hatları ve durakları incelemek için dokun."
        }

        if (total <= 0) return
        if (p.getString(KEY_LAST_NOTIFIED, null) == periodKey) return

        p.edit().putString(KEY_LAST_NOTIFIED, periodKey).apply()
        Notifier.postWrappedReady(ctx, title, body)
    }

    private fun readTotal(p: SharedPreferences, storeKey: String): Int {
        val raw = p.getString(storeKey, null) ?: return 0
        return runCatching { JSONObject(raw).optInt("total", 0) }.getOrDefault(0)
    }

    data class ItemStat(val key: String, val label: String, val count: Int)
    data class MonthRef(val year: Int, val month: Int) {
        val label: String get() = "${monthName(month)} $year"
        val shortLabel: String get() = "${monthName(month).take(3)} $year"
    }
    data class PeriodSummary(
        val title: String,
        val total: Int,
        val topLines: List<ItemStat>,
        val topStops: List<ItemStat>,
        val modes: Map<String, Int>,
        val hours: IntArray,
        val days: IntArray,
    )

    fun availableYears(): List<Int> {
        val cal = Calendar.getInstance(Repo.IST)
        val curYear = cal.get(Calendar.YEAR)
        val set = linkedSetOf(curYear)
        prefs?.all?.keys?.forEach { k ->
            if (k.startsWith("y_") && k.length == 6) {
                k.substring(2).toIntOrNull()?.let { set.add(it) }
            }
        }
        return set.sortedDescending()
    }

    fun availableMonths(): List<MonthRef> {
        val cal = Calendar.getInstance(Repo.IST)
        val curYear = cal.get(Calendar.YEAR)
        val curMonth = cal.get(Calendar.MONTH) + 1
        val set = linkedSetOf(MonthRef(curYear, curMonth))
        prefs?.all?.keys?.forEach { k ->
            if (k.startsWith("m_") && k.length == 9) {
                val y = k.substring(2, 6).toIntOrNull()
                val m = k.substring(7, 9).toIntOrNull()
                if (y != null && m != null && m in 1..12) set.add(MonthRef(y, m))
            }
        }
        return set.sortedWith(compareByDescending<MonthRef> { it.year }.thenByDescending { it.month })
    }

    fun summaryYear(year: Int): PeriodSummary = readSummary(yearKey(year), "$year Yılı Özeti")

    fun summaryMonth(year: Int, month: Int): PeriodSummary =
        readSummary(monthKey(year, month), "${monthName(month)} $year Özeti")

    private fun readSummary(storeKey: String, title: String): PeriodSummary {
        val p = prefs ?: return PeriodSummary(title, 0, emptyList(), emptyList(), emptyMap(), IntArray(24), IntArray(7))
        val root = runCatching { JSONObject(p.getString(storeKey, null) ?: "{}") }.getOrDefault(JSONObject())
        val labels = runCatching { JSONObject(p.getString(KEY_LABELS, null) ?: "{}") }.getOrDefault(JSONObject())

        fun topOf(bucket: String, prefix: String): List<ItemStat> {
            val o = root.optJSONObject(bucket) ?: return emptyList()
            val list = ArrayList<ItemStat>(o.length())
            val it = o.keys()
            while (it.hasNext()) {
                val k = it.next()
                val lbl = labels.optString("$prefix$k").ifEmpty { k.substringAfter(':') }
                list.add(ItemStat(k, lbl, o.optInt(k, 0)))
            }
            list.sortByDescending { it.count }
            return list
        }

        val modes = LinkedHashMap<String, Int>()
        root.optJSONObject("modes")?.let { mo ->
            val it = mo.keys()
            while (it.hasNext()) {
                val k = it.next()
                modes[k] = mo.optInt(k, 0)
            }
        }

        val hours = IntArray(24)
        root.optJSONArray("hours")?.let { arr ->
            for (i in 0 until minOf(24, arr.length())) hours[i] = arr.optInt(i, 0)
        }
        val days = IntArray(7)
        root.optJSONArray("days")?.let { arr ->
            for (i in 0 until minOf(7, arr.length())) days[i] = arr.optInt(i, 0)
        }

        return PeriodSummary(
            title = title,
            total = root.optInt("total", 0),
            topLines = topOf("lines", ""),
            topStops = topOf("stops", "s:"),
            modes = modes,
            hours = hours,
            days = days,
        )
    }
}
