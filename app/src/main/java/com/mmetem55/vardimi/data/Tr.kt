package com.mmetem55.vardimi.data

import java.util.Locale

/** The İETT stop service often drops Turkish letters ("Beyoglu", "MECIDIYEKÖY", "Uygun Degil"). */
object Tr {
    val TR: Locale = Locale.forLanguageTag("tr-TR")
    private val NON_LETTER = Regex("[^\\p{L}]+")
    private val LETTER_WORD = Regex("\\p{L}+")
    private val lex = HashMap<String, String>()
    private val districts: Map<String, String> = listOf(
        "Adalar", "Arnavutköy", "Ataşehir", "Avcılar", "Bağcılar", "Bahçelievler", "Bakırköy", "Başakşehir", "Bayrampaşa", "Beşiktaş", "Beykoz", "Beylikdüzü", "Beyoğlu",
        "Büyükçekmece", "Çatalca", "Çekmeköy", "Esenler", "Esenyurt", "Eyüpsultan", "Fatih", "Gaziosmanpaşa", "Güngören", "Kadıköy", "Kağıthane", "Kartal", "Küçükçekmece",
        "Maltepe", "Pendik", "Sancaktepe", "Sarıyer", "Silivri", "Sultanbeyli", "Sultangazi", "Şile", "Şişli", "Tuzla", "Ümraniye", "Üsküdar", "Zeytinburnu",
    ).associateBy { fold(it) }

    fun fold(s: String): String {
        val sb = StringBuilder(s.length)
        for (c in s) sb.append(when (c) { 'İ', 'I', 'ı' -> 'i'; 'Ş', 'ş' -> 's'; 'Ğ', 'ğ' -> 'g'; 'Ü', 'ü' -> 'u'; 'Ö', 'ö' -> 'o'; 'Ç', 'ç' -> 'c'; else -> c.lowercaseChar() })
        return sb.toString()
    }
    private fun marks(s: String) = s.count { it in "İıŞşĞğÜüÖöÇç" }
    private fun words(s: String) = s.split(NON_LETTER).filter { it.length >= 3 }

    /** Learns correctly spelled words from the stop names. */
    fun learn(names: Array<String>) {
        for (n in names) for (w in words(n)) {
            val up = w.uppercase(TR); val k = fold(up)
            val cur = lex[k]
            if (cur == null || marks(up) > marks(cur)) lex[k] = up
        }
    }

    fun fix(s: String): String {
        if (s.isBlank()) return s
        districts[fold(s)]?.let { return it }
        return LETTER_WORD.replace(s) { m ->
            val w = m.value
            val best = lex[fold(w)] ?: return@replace w
            if (marks(best) <= marks(w)) w
            else when {
                w == w.uppercase(TR) -> best
                else -> best.lowercase(TR).replaceFirstChar { it.titlecase(TR) }
            }
        }
    }

    /** Shelter type of a stop ("FIZIKI" field): 0 unknown, 1 open, 2 semi-enclosed, 3 enclosed, 4 fully enclosed. */
    fun shelter(raw: String): Int = when (fold(raw).trim()) {
        "" -> 0; "acik" -> 1; "yari kapali" -> 2; "kapali" -> 3; "full kapali", "tam kapali" -> 4; else -> 0
    }
    /** Wheelchair access ("ENGELLIKULLANIM"): 1 suitable, 2 not suitable, 0 unknown. */
    fun access(raw: String): Int = when (fold(raw).trim()) { "uygun" -> 1; "uygun degil" -> 2; else -> 0 }

    /** Display capitalisation for upper- or lower-case names: "ÜMRANİYE - kazım karabekir" -> "Ümraniye - Kazım Karabekir". */
    fun nice(s: String): String = LETTER_WORD.replace(s) { m ->
        val w = m.value
        if (w == "TCDD") return@replace w // an acronym, not a shouted word
        val allUp = w == w.uppercase(TR) && w.length > 1
        val base = if (allUp || w == w.lowercase(TR)) w.lowercase(TR) else w
        base.replaceFirstChar { it.titlecase(TR) }
    }
    fun lower(s: String) = s.lowercase(TR)
    fun title(s: String) = s.lowercase(TR).replaceFirstChar { it.titlecase(TR) }
}
