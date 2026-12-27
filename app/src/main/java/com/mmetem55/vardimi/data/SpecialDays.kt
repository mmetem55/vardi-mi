package com.mmetem55.vardimi.data

import android.content.Context
import com.mmetem55.vardimi.system.Notifier
import java.util.Calendar
import java.util.Locale

/**
 * Official holidays, national days, and commemoration days for Türkiye.
 *
 * - Adapts the Home screen hero with rich vector artwork, palette, icon badge, and festive confetti.
 * - Scans already-fetched public announcements (İETT & Metro İstanbul) to check
 *   whether free transit is announced for that day — zero extra servers or scraping.
 * - Sends at most one themed notification per special day when notifications are enabled.
 */
object SpecialDays {
    private const val PREF_KEY_LAST = "special_last_notified"

    enum class FreeStatus { UNKNOWN, FREE, FREE_PERSONALIZED }

    enum class Motif {
        FIREWORKS,
        MONUMENT,
        BALLOONS,
        SOLIDARITY,
        TORCH,
        BRIDGE,
        VICTORY,
        REPUBLIC,
        INFINITY_0905,
        LANTERNS,
        CRESCENT_ARCH,
    }

    data class SpecialDay(
        val id: String,
        val title: String,
        val dateBadge: String,
        val heroGreeting: String,
        val notifBody: String,
        val isCommemoration: Boolean,
        val keywords: List<String>,
        val bgColor: Long,
        val bgColorEnd: Long,
        val accentColor: Long,
        val onBgColor: Long,
        val motif: Motif,
    )

    // First day only of each religious holiday for 13:00 notification dispatch (2025-2030).
    private val RELIGIOUS_FIRST_DAYS: Set<String> = setOf(
        "2025-03-30", "2025-06-06",
        "2026-03-20", "2026-05-27",
        "2027-03-09", "2027-05-16",
        "2028-02-26", "2028-05-05",
        "2029-02-14", "2029-04-24",
        "2030-02-04", "2030-04-13",
    )

    // Exact Gregorian dates for religious holidays (2025-2030, Diyanet calendar).
    private val RELIGIOUS: Map<String, SpecialDay> by lazy {
        val ramazan = SpecialDay(
            id = "ramazan_bayrami",
            title = "Ramazan Bayramı",
            dateBadge = "RAMAZAN BAYRAMI",
            heroGreeting = "Ramazan Bayramınız kutlu olsun",
            notifBody = "Ramazan Bayramınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("ramazan bayrami", "ramazan bayramı"),
            bgColor = 0xFF004D40L,
            bgColorEnd = 0xFF00251AL,
            accentColor = 0xFFFFD54FL,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.LANTERNS,
        )
        val kurban = SpecialDay(
            id = "kurban_bayrami",
            title = "Kurban Bayramı",
            dateBadge = "KURBAN BAYRAMI",
            heroGreeting = "Kurban Bayramınız kutlu olsun",
            notifBody = "Kurban Bayramınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("kurban bayrami", "kurban bayramı"),
            bgColor = 0xFF1B5E20L,
            bgColorEnd = 0xFF0B2E12L,
            accentColor = 0xFFA5D6A7L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.CRESCENT_ARCH,
        )
        buildMap {
            // 2025
            listOf("2025-03-30", "2025-03-31", "2025-04-01").forEach { put(it, ramazan) }
            listOf("2025-06-06", "2025-06-07", "2025-06-08", "2025-06-09").forEach { put(it, kurban) }
            // 2026
            listOf("2026-03-20", "2026-03-21", "2026-03-22").forEach { put(it, ramazan) }
            listOf("2026-05-27", "2026-05-28", "2026-05-29", "2026-05-30").forEach { put(it, kurban) }
            // 2027
            listOf("2027-03-09", "2027-03-10", "2027-03-11").forEach { put(it, ramazan) }
            listOf("2027-05-16", "2027-05-17", "2027-05-18", "2027-05-19").forEach { put(it, kurban) }
            // 2028
            listOf("2028-02-26", "2028-02-27", "2028-02-28").forEach { put(it, ramazan) }
            listOf("2028-05-05", "2028-05-06", "2028-05-07", "2028-05-08").forEach { put(it, kurban) }
            // 2029
            listOf("2029-02-14", "2029-02-15", "2029-02-16").forEach { put(it, ramazan) }
            listOf("2029-04-24", "2029-04-25", "2029-04-26", "2029-04-27").forEach { put(it, kurban) }
            // 2030
            listOf("2030-02-04", "2030-02-05", "2030-02-06").forEach { put(it, ramazan) }
            listOf("2030-04-13", "2030-04-14", "2030-04-15", "2030-04-16").forEach { put(it, kurban) }
        }
    }

    private val FIXED: Map<Pair<Int, Int>, SpecialDay> = mapOf(
        (1 to 1) to SpecialDay(
            id = "yilbasi",
            title = "Yeni Yıl",
            dateBadge = "1 OCAK",
            heroGreeting = "Mutlu ve sağlıklı bir yıl dileriz",
            notifBody = "Yeni yılınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("yilbasi", "yılbaşı", "yeni yil", "1 ocak"),
            bgColor = 0xFF1A237EL,
            bgColorEnd = 0xFF311B92L,
            accentColor = 0xFFFFCA28L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.FIREWORKS,
        ),
        (3 to 18) to SpecialDay(
            id = "18_mart",
            title = "18 Mart Çanakkale Zaferi",
            dateBadge = "18 MART",
            heroGreeting = "Çanakkale şehitlerimizi saygı ve rahmetle anıyoruz",
            notifBody = "18 Mart Çanakkale Zaferi ve Şehitleri Anma Günü. Şehitlerimizi saygı ve rahmetle anıyoruz.",
            isCommemoration = true,
            keywords = listOf("18 mart", "canakkale"),
            bgColor = 0xFF4A2520L,
            bgColorEnd = 0xFF23110FL,
            accentColor = 0xFFEF9A9AL,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.MONUMENT,
        ),
        (4 to 23) to SpecialDay(
            id = "23_nisan",
            title = "23 Nisan Ulusal Egemenlik ve Çocuk Bayramı",
            dateBadge = "23 NİSAN",
            heroGreeting = "Ulusal Egemenlik ve Çocuk Bayramı kutlu olsun",
            notifBody = "23 Nisan Ulusal Egemenlik ve Çocuk Bayramınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("23 nisan", "ulusal egemenlik"),
            bgColor = 0xFFB71C1CL,
            bgColorEnd = 0xFFD84315L,
            accentColor = 0xFFFFE082L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.BALLOONS,
        ),
        (5 to 1) to SpecialDay(
            id = "1_mayis",
            title = "1 Mayıs Emek ve Dayanışma Günü",
            dateBadge = "1 MAYIS",
            heroGreeting = "Emek ve Dayanışma Günü kutlu olsun",
            notifBody = "1 Mayıs Emek ve Dayanışma Günü kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("1 mayis", "emek ve dayanisma"),
            bgColor = 0xFF8E0000L,
            bgColorEnd = 0xFF4A0018L,
            accentColor = 0xFFFFAB91L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.SOLIDARITY,
        ),
        (5 to 19) to SpecialDay(
            id = "19_mayis",
            title = "19 Mayıs Atatürk'ü Anma, Gençlik ve Spor Bayramı",
            dateBadge = "19 MAYIS",
            heroGreeting = "Atatürk'ü Anma, Gençlik ve Spor Bayramı kutlu olsun",
            notifBody = "19 Mayıs Atatürk'ü Anma, Gençlik ve Spor Bayramınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("19 mayis", "genclik ve spor"),
            bgColor = 0xFFC62828L,
            bgColorEnd = 0xFF6E0B14L,
            accentColor = 0xFFFFD54FL,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.TORCH,
        ),
        (7 to 15) to SpecialDay(
            id = "15_temmuz",
            title = "15 Temmuz Demokrasi ve Millî Birlik Günü",
            dateBadge = "15 TEMMUZ",
            heroGreeting = "Şehitlerimizi saygı ve rahmetle anıyoruz",
            notifBody = "15 Temmuz Demokrasi ve Millî Birlik Günü. Şehitlerimizi saygı ve rahmetle anıyoruz.",
            isCommemoration = true,
            keywords = listOf("15 temmuz", "demokrasi ve milli birlik"),
            bgColor = 0xFF6A1414L,
            bgColorEnd = 0xFF280909L,
            accentColor = 0xFFFF8A80L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.BRIDGE,
        ),
        (8 to 30) to SpecialDay(
            id = "30_agustos",
            title = "30 Ağustos Zafer Bayramı",
            dateBadge = "30 AĞUSTOS",
            heroGreeting = "Zafer Bayramımız kutlu olsun",
            notifBody = "30 Ağustos Zafer Bayramınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("30 agustos", "zafer bayrami"),
            bgColor = 0xFF9B111EL,
            bgColorEnd = 0xFF47060CL,
            accentColor = 0xFFFFCA28L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.VICTORY,
        ),
        (10 to 29) to SpecialDay(
            id = "29_ekim",
            title = "29 Ekim Cumhuriyet Bayramı",
            dateBadge = "29 EKİM",
            heroGreeting = "Cumhuriyet Bayramımız kutlu olsun",
            notifBody = "29 Ekim Cumhuriyet Bayramınız kutlu olsun.",
            isCommemoration = false,
            keywords = listOf("29 ekim", "cumhuriyet bayrami"),
            bgColor = 0xFFC62828L,
            bgColorEnd = 0xFF630A10L,
            accentColor = 0xFFFFE082L,
            onBgColor = 0xFFFFFFFFL,
            motif = Motif.REPUBLIC,
        ),
        (11 to 10) to SpecialDay(
            id = "10_kasim",
            title = "10 Kasım Atatürk'ü Anma Günü",
            dateBadge = "10 KASIM · 09:05",
            heroGreeting = "Mustafa Kemal Atatürk'ü saygı ve özlemle anıyoruz",
            notifBody = "10 Kasım — Ulu Önder Mustafa Kemal Atatürk'ü saygı, rahmet ve özlemle anıyoruz.",
            isCommemoration = true,
            keywords = listOf("10 kasim", "ataturk'u anma"),
            bgColor = 0xFF1E1B18L,
            bgColorEnd = 0xFF2C251DL,
            accentColor = 0xFFD9C39EL,
            onBgColor = 0xFFF2F4F7L,
            motif = Motif.INFINITY_0905,
        ),
    )

    fun dateKey(cal: Calendar = Calendar.getInstance(Repo.IST)): String =
        "%04d-%02d-%02d".format(
            Locale.US,
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
        )

    // TEMPORARY PREVIEW OVERRIDE (remove after testing)
    val previewId = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    fun allDays(): List<SpecialDay> = (FIXED.values + RELIGIOUS.values).distinctBy { it.id }

    private fun todayReal(cal: Calendar = Calendar.getInstance(Repo.IST)): SpecialDay? {
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        FIXED[m to d]?.let { return it }
        return RELIGIOUS[dateKey(cal)]
    }

    fun today(cal: Calendar = Calendar.getInstance(Repo.IST)): SpecialDay? {
        previewId.value?.let { id -> allDays().firstOrNull { it.id == id }?.let { return it } }
        return todayReal(cal)
    }

    /**
     * Scans already-fetched İETT & Metro İstanbul announcements to detect free-transit notices.
     */
    fun detectFreeTransit(
        day: SpecialDay,
        iettNews: List<Announcement> = emptyList(),
        railNews: List<Extra.RailNews> = emptyList(),
    ): FreeStatus {
        val texts = buildList {
            iettNews.forEach { add("${it.name} ${it.msg}") }
            railNews.forEach { add("${it.title} ${it.text}") }
        }
        var foundFree = false
        for (raw in texts) {
            val folded = Tr.fold(raw)
            val matchesDay = day.keywords.any { folded.contains(Tr.fold(it)) }
            if (!matchesDay) continue
            val isFree = folded.contains("ucretsiz") || folded.contains("ucret alinma")
            if (isFree) {
                if (folded.contains("kisisellestirilmis")) {
                    return FreeStatus.FREE_PERSONALIZED
                }
                foundFree = true
            }
        }
        return if (foundFree) FreeStatus.FREE else FreeStatus.UNKNOWN
    }

    fun freeTransitNote(status: FreeStatus): String? = when (status) {
        FreeStatus.FREE_PERSONALIZED -> "Kişiselleştirilmiş İstanbulkart ile toplu taşıma ücretsizdir."
        FreeStatus.FREE -> "Bugün toplu taşıma ücretsizdir."
        FreeStatus.UNKNOWN -> null
    }

    fun freeTransitBadge(status: FreeStatus): String? = when (status) {
        FreeStatus.FREE_PERSONALIZED -> "Kişiselleştirilmiş kartla ücretsiz"
        FreeStatus.FREE -> "Toplu taşıma ücretsiz"
        FreeStatus.UNKNOWN -> null
    }

    /** Sends a plain special-day notification once per day at/after 13:00 Istanbul time (first day only for religious holidays). */
    suspend fun checkAndNotify(ctx: Context) {
        if (!Repo.notifyOn.value || !Notifier.allowed(ctx)) return
        val cal = Calendar.getInstance(Repo.IST)
        if (cal.get(Calendar.HOUR_OF_DAY) < 13) return
        val day = todayReal(cal) ?: return
        val key = dateKey(cal)
        if ((day.id == "ramazan_bayrami" || day.id == "kurban_bayrami") && key !in RELIGIOUS_FIRST_DAYS) return
        val prefs = ctx.getSharedPreferences("notif", Context.MODE_PRIVATE)
        if (prefs.getString(PREF_KEY_LAST, null) == key) return

        val iett = runCatching { Repo.announcements() }.getOrDefault(emptyList())
        val rail = runCatching { Extra.railAnnouncements() }.getOrDefault(emptyList())
        val free = detectFreeTransit(day, iett, rail)
        val note = freeTransitNote(free)
        val body = if (note != null) "${day.notifBody} $note" else day.notifBody

        prefs.edit().putString(PREF_KEY_LAST, key).apply()
        Notifier.postSpecialDay(ctx, day.title, body)
    }

    /** TEMPORARY: sends a plain preview notification with real free-transit detection, without affecting daily state. */
    suspend fun previewNotify(ctx: Context, day: SpecialDay): Boolean {
        if (!Notifier.allowed(ctx)) return false
        val iett = runCatching { Repo.announcements() }.getOrDefault(emptyList())
        val rail = runCatching { Extra.railAnnouncements() }.getOrDefault(emptyList())
        val free = detectFreeTransit(day, iett, rail)
        val note = freeTransitNote(free)
        val body = if (note != null) "${day.notifBody} $note" else day.notifBody
        Notifier.postSpecialDay(ctx, day.title, body)
        return true
    }
}
