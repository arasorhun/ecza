package com.eczadolabi.scan

import com.eczadolabi.search.TurkishSearch
import java.time.LocalDate
import java.util.Locale

/** Eczane etiketinden okunanlar. Yalnız öneridir; kullanıcı onaylamadan bir şey kurulmaz. */
data class LabelInfo(
    val patient: String = "",
    /** Günde kaç kez; 0 ise okunamadı. */
    val perDay: Int = 0,
    /** İlacın başladığı ve biteceği gün (epochDay). */
    val start: Long? = null,
    val end: Long? = null,
    /** "Ağrı oldukça" gibi gerektiğinde kullanım. */
    val asNeeded: Boolean = false,
    /** "ac", "tok", "yemekle", "secmeli" (aç veya tok) */
    val meals: Set<String> = emptySet(),
) {
    val useful get() = perDay > 0 || asNeeded

    /** İlacın kaç günlük olduğu. */
    val days: Int get() = if (start != null && end != null && end > start) (end - start).toInt() else 0

    val conflicting get() = "secmeli" !in meals && "ac" in meals && ("tok" in meals || "yemekle" in meals)

    val mealText: String get() = when {
        conflicting -> ""
        "secmeli" in meals -> "Aç ya da tok karnına"
        "ac" in meals -> "Aç karnına"
        "tok" in meals -> "Tok karnına"
        "yemekle" in meals -> "Yemekle"
        else -> ""
    }
}

object LabelReader {
    private val DATE = Regex("""(?<!\d)(\d{1,2})\s?[./\-]\s?(\d{1,2})\s?[./\-]\s?(20\d{2})(?!\d)""")
    private val END = Regex("""(?<![a-z])(bitis|bts)""")
    private val TIMES = Regex("""gunde\s*(\d|bir|iki|uc|dort)\s*(defa|kez|kere|x)""")
    private val CROSS = Regex("""(?<![\d.,])([1-6])\s?x\s?\d(?![\d.,]*\s?(mg|ml|g))""")
    private val EVERY = Regex("""(\d{1,2})\s*saatte\s*bir""")
    private val AS_NEEDED = Regex("""(agri|ates)[^.]{0,20}oldukca|gerektik|gerektiginde|ihtiyac (halinde|duyuldukca)|lazim oldukca""")
    private val EITHER = Regex("""ac (veya|ya da) tok|tok (veya|ya da) ac""")
    private val HOLLOW = Regex("""(?<![a-z])(eczane|tarih|recete|tablet|kapsul|mg|ml|uyari|problem|agri|sabah|aksam|gunde|film)""")

    fun dates(line: String): List<Long> = DATE.findAll(line).mapNotNull {
        val (d, m, y) = it.destructured
        runCatching { LocalDate.of(y.toInt(), m.toInt(), d.toInt()).toEpochDay() }.getOrNull()
    }.toList()

    private fun perDay(all: String): Int {
        TIMES.find(all)?.let {
            val word = it.groupValues[1]
            return word.toIntOrNull() ?: (listOf("bir", "iki", "uc", "dort").indexOf(word) + 1)
        }
        val meals = listOf("sabah", "ogle", "aksam", "gece").filter { Regex("(?<![a-z])$it(?![a-z])|(?<![a-z])${it}leyin").containsMatchIn(all) }
        if ("sabah" in meals || "aksam" in meals || "gece" in meals) return meals.size
        EVERY.find(all)?.let { val hours = it.groupValues[1].toInt(); if (hours in 4..24) return 24 / hours }
        CROSS.find(all)?.let { return it.groupValues[1].toInt() }
        return 0
    }

    private fun nameCase(text: String): String {
        val turkish = Locale("tr", "TR")
        return text.lowercase(turkish).split(Regex("""\s+""")).filter { it.isNotEmpty() }
            .joinToString(" ") { w -> w.replaceFirstChar { it.toString().uppercase(turkish) } }
    }

    private fun asName(text: String): String {
        val value = DATE.replace(text, " ").trim(' ', ':', '-', '.')
        val words = value.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        val ok = words.size in 2..4 && value.all { it.isLetter() || it == ' ' } &&
            !HOLLOW.containsMatchIn(TurkishSearch.fold(value))
        return if (ok) nameCase(value) else ""
    }

    private fun patient(lines: List<String>): String {
        lines.forEachIndexed { i, line ->
            val folded = TurkishSearch.fold(line)
            val at = folded.indexOf("hasta")
            if (at >= 0 && folded.drop(at + 5).trimStart().startsWith(":")) {
                val same = line.substring(line.indexOf(':', at) + 1)
                asName(same).ifEmpty { asName(lines.getOrElse(i + 1) { "" }) }.let { if (it.isNotEmpty()) return it }
            }
        }
        // "AD SOYAD    25.11.2026" biçimindeki satır.
        return lines.filter { dates(it).isNotEmpty() }.firstNotNullOfOrNull { asName(it).ifEmpty { null } } ?: ""
    }

    /** Karede etiket yoksa boş döner. */
    fun read(lines: List<String>): LabelInfo {
        val folded = lines.map { TurkishSearch.fold(it) }
        val all = folded.joinToString(" ").replace(Regex("""\s*-\s*"""), " ")
        val perDay = perDay(all)
        val asNeeded = AS_NEEDED.containsMatchIn(all)
        val labelled = perDay > 0 || asNeeded || folded.any { END.containsMatchIn(it) || "hasta" in it }
        if (!labelled) return LabelInfo()

        val every = lines.flatMap { dates(it) }
        val marked = folded.indices.firstNotNullOfOrNull { i ->
            val at = END.find(folded[i])?.range?.first ?: return@firstNotNullOfOrNull null
            dates(lines[i].substring(at.coerceAtMost(lines[i].length))).firstOrNull()
        }
        val end = marked ?: every.takeIf { it.distinct().size >= 2 }?.maxOrNull()
        val start = every.filter { end == null || it < end }.minOrNull()

        val meals = mutableSetOf<String>()
        if (EITHER.containsMatchIn(all)) meals += "secmeli"
        if (Regex("""(?<![a-z])ac (karn|veya|ya da)""").containsMatchIn(all)) meals += "ac"
        if (Regex("""(?<![a-z])tok(?![a-z])""").containsMatchIn(all)) meals += "tok"
        if (Regex("""yemek(le|lerle| sirasinda| ile)|yemegin ortasinda""").containsMatchIn(all)) meals += "yemekle"
        return LabelInfo(patient(lines), perDay, start, end, asNeeded, meals)
    }
}

/** Kareler boyunca okunanları birleştirir: her alanda en çok görülen değer. */
class LabelVotes {
    private val patients = HashMap<String, Int>()
    private val perDay = HashMap<Int, Int>()
    private val starts = HashMap<Long, Int>()
    private val ends = HashMap<Long, Int>()
    private var asNeeded = false
    private val meals = mutableSetOf<String>()

    private fun <T> HashMap<T, Int>.count(value: T) { this[value] = (this[value] ?: 0) + 1 }
    private fun <T> HashMap<T, Int>.best(): T? = maxByOrNull { it.value }?.key

    fun add(label: LabelInfo) {
        if (label.patient.isNotEmpty()) patients.count(label.patient)
        if (label.perDay > 0) perDay.count(label.perDay)
        label.start?.let { starts.count(it) }
        label.end?.let { ends.count(it) }
        asNeeded = asNeeded || label.asNeeded
        meals += label.meals
    }

    fun result(): LabelInfo? = LabelInfo(
        patients.best().orEmpty(), perDay.best() ?: 0, starts.best(), ends.best(), asNeeded, meals.toSet(),
    ).takeIf { it.useful }
}
