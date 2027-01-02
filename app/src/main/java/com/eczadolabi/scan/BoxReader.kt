package com.eczadolabi.scan

import com.eczadolabi.search.TurkishSearch
import kotlin.math.abs
import kotlin.math.hypot

/** Karedeki bir yazı satırı (dik tutulmuş görüntü koordinatlarında). */
data class TextLine(
    val text: String,
    val left: Int, val top: Int, val right: Int, val bottom: Int,
    val angle: Float, val confidence: Float,
    /** Yandan bakış ölçüsü: 0 karşıdan, büyüdükçe eğik. */
    val skew: Float = 0f,
)

data class ScanInfo(
    val name: String = "",
    val ingredient: String = "",
    val alternatives: List<String> = emptyList(),
    val strength: String = "",
    val form: String = "",
    /** "AA/YYYY" */
    val expiry: String = "",
    /** Karekod ya da çizgili barkoddan. */
    val barcode: String = "",
    val serial: String = "",
    val manufacturer: String = "",
    /** Aynı ad en az 3 karede okundu. */
    val stable: Boolean = false,
    /** Kutuya yapıştırılmış eczane etiketi. */
    val label: LabelInfo? = null,
    /** Kutunun üstünde yazan adet; okunamadıysa 0. */
    val count: Int = 0,
)

object BoxText {
    /** Bileşik dozlar bütün alınır: "120 mg/2,5 mg", "500/30/1.25 mg", "250 mg/5 ml". */
    private val STRENGTH = Regex("""\b\d+([.,]\d+)?(\s?/\s?\d+([.,]\d+)?)*\s?(mg|mcg|µg|g|ml|iu)(\s?/\s?(\d+([.,]\d+)?)?\s?(mg|mcg|µg|g|ml|iu|doz))*(?![\p{L}])""", RegexOption.IGNORE_CASE)
    private val DATE = Regex("""(?<!\d)(0[1-9]|1[0-2])\s?[/.\-]\s?(20[2-4]\d)(?!\d)""")
    /** Lens ve tıbbi cihaz kutuları: "EXP 2028-05-31". */
    private val ISO_DATE = Regex("""(?<!\d)(20[2-4]\d)\s?[/.\-]\s?(0[1-9]|1[0-2])\s?[/.\-]\s?(0[1-9]|[12]\d|3[01])(?!\d)""")
    /** Karekodun yazıyla basılı hali: "(17) 280531" (yıl, ay, gün). */
    private val GS1_DATE = Regex("""\(\s?17\s?\)\s?:?\s?([2-4]\d)(0[1-9]|1[0-2])[0-3]\d(?!\d)""")
    /** Tarih, parti ve fiyat satırları ilaç adı olamaz. */
    private val NOT_NAME = Regex("""(?<![a-z])(s\.?k\.?t|son kul|exp|mfg|u\.?r\.?t|uretim|lot|parti no|seri no|p\.?s\.?f|karekod|gtin)(?![a-z])""")
    /** Eczane etiketindeki kullanım tarifi de ad değildir. */
    private val DOSING = Regex("""(?<![a-z])((sabah|ogle|aksam|yemekten|eczane)[a-z]*|gunde|kez|defa|tok|ac karn[a-z]*|hasta)(?![a-z])""")
    private val LABEL_DATE = Regex("""(?<![a-z])(bitis|bts|r\. ?tarih|hasta)""")
    private val FULL_DATE = Regex("""(?<!\d)\d{1,2}\s?[/.\-]\s?\d{1,2}\s?[/.\-]\s?20\d{2}(?!\d)""")
    private val SHORT_DATE = Regex("""(?<!\d)\d{1,2}\s?[/.\-]\s?(20)?\d{2}(?!\d)""")

    private val SKIP = setOf(
        "tablet", "tabletler", "kapsul", "film", "kapli", "surup", "damla", "krem", "sprey", "jel", "merhem",
        "mg", "ml", "mcg", "skt", "exp", "lot", "parti", "seri", "urt", "recete", "receteyle", "satilir",
        "kullanim", "agizdan", "alinir", "etkin", "madde", "adet", "cocuk", "yetiskin", "ilac", "oral", "cozelti",
    )

    private val INGREDIENTS = listOf(
        "Hiyosin-N-butilbromür", "Parasetamol", "İbuprofen", "Amoksisilin", "Klavulanik asit", "Diklofenak",
        "Naproksen", "Flurbiprofen", "Deksketoprofen", "Asetilsalisilik asit", "Metamizol", "Pantoprazol",
        "Lansoprazol", "Esomeprazol", "Omeprazol", "Rabeprazol", "Famotidin", "Domperidon", "Metoklopramid",
        "Trimebutin", "Simetikon", "Loperamid", "Levosetirizin", "Setirizin", "Desloratadin", "Loratadin",
        "Klorfeniramin", "Feniramin", "Psödoefedrin", "Fenilefrin", "Dekstrometorfan", "Guaifenesin",
        "Ambroksol", "Asetilsistein", "Bromheksin", "Salbutamol", "Montelukast", "Budesonid", "Metformin",
        "Gliklazid", "Amlodipin", "Ramipril", "Perindopril", "Valsartan", "Losartan", "Kandesartan",
        "Metoprolol", "Nebivolol", "Bisoprolol", "Hidroklorotiyazid", "İndapamid", "Furosemid",
        "Atorvastatin", "Rosuvastatin", "Klopidogrel", "Levotiroksin", "Metilprednizolon", "Prednizolon",
        "Sefuroksim", "Sefiksim", "Azitromisin", "Klaritromisin", "Siprofloksasin", "Levofloksasin",
        "Fosfomisin", "Metronidazol", "Nitrofurantoin", "Flukonazol", "Asiklovir", "Sertralin",
        "Essitalopram", "Fluoksetin", "Tiyokolşikosid", "Tizanidin", "Benzidamin", "Klorheksidin",
        "Ksilometazolin", "Oksimetazolin", "Kafein", "Kolekalsiferol", "Siyanokobalamin", "Folik asit",
    )
    private val LABEL = Regex("""et[kd](in|en)\s+madde(si|ler|leri)?\s*[:\-]\s*(.+)""")

    /** Bilinen etken madde adlarını, yoksa "Etkin madde:" etiketinin yanındakini döner. */
    fun ingredients(lines: List<String>): List<String> {
        val all = key(lines.joinToString(" "))
        val known = INGREDIENTS.filter { key(it) in all }
        // "Setirizin", "Levosetirizin" içinde de geçer; uzun olan kalır.
        val distinct = known.filter { a -> known.none { b -> b != a && key(a) in key(b) } }
        if (distinct.isNotEmpty()) return distinct.take(3)
        return lines.mapNotNull { line ->
            val match = LABEL.find(TurkishSearch.fold(line)) ?: return@mapNotNull null
            val value = line.substring(match.groups[3]!!.range.first).trim()
            value.takeIf { it.count(Char::isLetter) >= 4 }
        }.take(1)
    }

    /** Satır ilaç adı olabilecekse temizlenmiş adı, değilse null döner. */
    fun nameIn(text: String): String? {
        val folded = TurkishSearch.fold(text)
        if (NOT_NAME.containsMatchIn(folded) || DOSING.containsMatchIn(folded) || SHORT_DATE.containsMatchIn(text)) return null
        val cleaned = STRENGTH.replace(text, " ").replace(Regex("""[®™©*]"""), "")
            .split(Regex("""\s+""")).filter { it.isNotBlank() }
        val words = cleaned.filter { w -> TurkishSearch.fold(w).filter(Char::isLetter) !in SKIP }
        val name = words.joinToString(" ").trim(' ', '-', '.', ',', ':')
        val letters = name.count(Char::isLetter)
        return if (letters >= 3 && letters * 2 >= name.length && name.length <= 40) name else null
    }

    fun key(name: String) = TurkishSearch.fold(name).filter(Char::isLetterOrDigit)

    /** Karede eczane etiketi mi var? Öyleyse kutu resmi alınmaz. */
    fun isLabel(lines: List<String>): Boolean = lines.any { DOSING.containsMatchIn(TurkishSearch.fold(it)) }

    /** Büyük, düz, ortada, kesilmemiş ve net yazı yüksek puan alır. */
    fun score(line: TextLine, width: Int, height: Int, sharpness: Float): Float {
        val size = (line.bottom - line.top).toFloat() / height
        val straight = (1f - abs(line.angle) / 45f).coerceIn(0.1f, 1f)
        val dx = abs((line.left + line.right) / 2f - width / 2f) / width
        val dy = abs((line.top + line.bottom) / 2f - height / 2f) / height
        val centered = (1f - dx - dy).coerceIn(0.2f, 1f)
        val cut = line.left <= 2 || line.right >= width - 2 || line.top <= 2 || line.bottom >= height - 2
        val whole = if (cut) 0.3f else 1f
        val sharp = (sharpness / 400f).coerceIn(0.1f, 1f)
        return size * straight * centered * whole * sharp * line.confidence.coerceIn(0.1f, 1f)
    }

    /** Yazıyı saran dörtgen dikdörtgenden ne kadar uzak? Köşeler: sol üst, sağ üst, sağ alt, sol alt. */
    fun skew(x: IntArray, y: IntArray): Float {
        if (x.size != 4 || y.size != 4) return 0f
        fun length(a: Int, b: Int) = hypot((x[a] - x[b]).toFloat(), (y[a] - y[b]).toFloat())
        val left = length(0, 3)
        val right = length(1, 2)
        val top = length(0, 1)
        if (left <= 0f || right <= 0f || top <= 0f) return 0f
        val narrowing = abs(left - right) / maxOf(left, right)
        val cos = ((x[1] - x[0]) * (x[3] - x[0]) + (y[1] - y[0]) * (y[3] - y[0])) / (top * left)
        return maxOf(narrowing, abs(cos))
    }

    /** Kutu resmi için puan: karşıdan, dik ve net kare öne geçer. */
    fun pictureScore(line: TextLine, width: Int, height: Int, sharpness: Float): Float {
        val facing = 1f - (line.skew * 2.5f).coerceIn(0f, 0.85f)
        val upright = (1f - abs(line.angle) / 45f).coerceIn(0.1f, 1f)
        val clear = (sharpness / 400f).coerceIn(0.1f, 1f)
        return score(line, width, height, sharpness) * facing * facing * upright * clear
    }

    /** Eldeki resim yalnız belirgin biçimde daha iyisi gelirse değişir. */
    fun betterPicture(value: Float, best: Float) = value > best * 1.3f

    fun strength(lines: List<String>): String = lines.firstNotNullOfOrNull { STRENGTH.find(it)?.value } ?: ""

    /** İlaç olmayan dolap malzemesi. */
    const val SUPPLY = "Malzeme"
    const val LENS = "Lens"
    private val SUPPLIES = Regex("""(?<![a-z])(tibbi flaster|yara bandi|bandaj|sargi bezi|gazli bez|surgical tape|termometre|tibbi maske)""")

    private val LENS_BRANDS = Regex("""(?<![a-z])(biofinity|acuvue|air ?optix|dailies|proclear|purevision|soflens|avaira|myday|clariti)""")
    /** Lens kutusundaki ölçüler: taban eğrisi (BC) ve çap (DIA). */
    private fun lensSizes(all: String) =
        Regex("""(?<![a-z])bc(?![a-z])""").containsMatchIn(all) && Regex("""(?<![a-z])dia(?![a-z])""").containsMatchIn(all)

    private val COUNT = Regex("""(?<![\d.,])(\d{1,3})\s?(film kapli |film |enterik kapli |kapli |efervesan |cigneme |yumusak |sert )?(tablet|kapsul|draje|sase|adet|lens)""")
    private val LENS_COUNT = Regex("""\(\s?(3|6|30|90)\s?\)""")

    /** "20 film kaplı tablet", "Biofinity (6)" → kutudaki adet; yoksa 0. */
    fun count(lines: List<String>): Int {
        val folded = lines.map { TurkishSearch.fold(it) }
        if (form(lines) == LENS) {
            folded.filter { LENS_BRANDS.containsMatchIn(it) }
                .firstNotNullOfOrNull { LENS_COUNT.find(it) }?.let { return it.groupValues[1].toInt() }
        }
        // Eczane etiketindeki "1 tablet" gibi tarifler kutu adedi değildir.
        return folded.filterNot { DOSING.containsMatchIn(it) }
            .firstNotNullOfOrNull { line -> COUNT.find(line)?.groupValues?.get(1)?.toInt()?.takeIf { it >= 4 } } ?: 0
    }

    private val POWER = Regex("""(?<![\d.,])([+\-–−])\s?(\d{1,2})[.,](\d{2})(?!\d)""")
    private val BASE_CURVE = Regex("""(?<![\d.,+\-–−])([789])[.,](\d)(?!\d)""")
    private val DIAMETER = Regex("""(?<![\d.,+\-–−])(1[345])[.,](\d)(?!\d)""")
    private val AXIS = Regex("""(?<![a-z])ax(is)?\s?:?\s?(\d{1,3})(?!\d)""")

    /** Lens kutusundaki numaralar: PWR (derece), torik lenste CYL ve AXIS, BC, DIA (çap). */
    fun lensSpecs(lines: List<String>): Map<String, String> {
        val all = lines.joinToString("\n")
        val folded = TurkishSearch.fold(all)
        val powers = POWER.findAll(all)
            .map { (if (it.groupValues[1] == "+") "+" else "-") + it.groupValues[2] + "." + it.groupValues[3] }.toList()
        val specs = LinkedHashMap<String, String>()
        powers.firstOrNull()?.let { specs["PWR"] = it }
        if ("cyl" in folded) {
            powers.getOrNull(1)?.let { specs["CYL"] = it }
            AXIS.find(folded)?.let { specs["AXIS"] = it.groupValues[2] }
        }
        BASE_CURVE.find(all)?.let { specs["BC"] = it.groupValues[1] + "." + it.groupValues[2] }
        DIAMETER.find(all)?.let { specs["DIA"] = it.groupValues[1] + "." + it.groupValues[2] }
        return specs
    }

    /** Yeni okunan numaralar eskilerin üstüne yazılır, okunamayanlar kalır. */
    fun mergeSpecs(old: String, new: String): String {
        fun parse(text: String) = text.split(" · ").mapNotNull {
            val parts = it.trim().split(" ")
            if (parts.size == 2) parts[0] to parts[1] else null
        }.toMap()
        val read = parse(new)
        return if (read.isEmpty()) old else specText(parse(old) + read)
    }

    fun specText(specs: Map<String, String>): String =
        listOf("PWR", "CYL", "AXIS", "BC", "DIA").mapNotNull { key -> specs[key]?.let { "$key $it" } }.joinToString(" · ")

    fun form(lines: List<String>): String {
        val all = TurkishSearch.fold(lines.joinToString(" "))
        if (LENS_BRANDS.containsMatchIn(all) || lensSizes(all)) return LENS
        // İlaçlı bantlarda doz ya da "transdermal" yazar; onlar malzeme sayılmaz.
        if (SUPPLIES.containsMatchIn(all) && "transdermal" !in all && strength(lines).isEmpty()) return SUPPLY
        return listOf(
            "tablet" to "Tablet", "kapsul" to "Kapsül", "surup" to "Şurup", "damla" to "Damla",
            "krem" to "Krem", "sprey" to "Sprey",
        ).firstOrNull { it.first in all }?.second ?: ""
    }

    /** Üretim tarihi satırlarını atlar; birden çok tarih varsa en ileri olanı seçer. */
    fun expiry(lines: List<String>): String = lines
        // Eczane etiketindeki reçete ve bitiş tarihleri son kullanma değildir.
        .let { all ->
            val label = isLabel(all) || all.any { LABEL_DATE.containsMatchIn(TurkishSearch.fold(it)) }
            if (label) all.map { FULL_DATE.replace(it, " ") } else all
        }
        .filterNot { line ->
            val f = TurkishSearch.fold(line)
            ("urt" in f || "uretim" in f || "mfg" in f) && "skt" !in f && "exp" !in f
        }
        .flatMap { line ->
            DATE.findAll(line).map { it.groupValues[2] + it.groupValues[1] }.toList() +
                ISO_DATE.findAll(line).map { it.groupValues[1] + it.groupValues[2] } +
                GS1_DATE.findAll(line).map { "20" + it.groupValues[1] + it.groupValues[2] }
        }
        .maxOrNull()
        ?.let { it.substring(4) + "/" + it.substring(0, 4) } ?: ""

    /** Laplace değişintisi: bulanık görüntüde küçük çıkar. */
    fun sharpness(gray: IntArray, width: Int, height: Int): Float {
        if (width < 3 || height < 3) return 0f
        var sum = 0.0
        var squares = 0.0
        for (y in 1 until height - 1) for (x in 1 until width - 1) {
            val i = y * width + x
            val v = (4 * gray[i] - gray[i - 1] - gray[i + 1] - gray[i - width] - gray[i + width]).toDouble()
            sum += v
            squares += v * v
        }
        val n = (width - 2) * (height - 2)
        return (squares / n - (sum / n) * (sum / n)).toFloat()
    }
}

/** Kareler boyunca okunanları biriktirir. Tek iş parçacığından çağrılır. */
class ScanSession(private val isListed: (String) -> Boolean = { false }) {
    private class Candidate(var name: String, val listed: Boolean) {
        var total = 0f
        var best = 0f
        var seen = 0
    }

    private val candidates = LinkedHashMap<String, Candidate>()
    private var strength = ""
    private val ingredients = LinkedHashSet<String>()
    private var form = ""
    private var count = 0
    private val specs = HashMap<String, HashMap<String, Int>>()
    private val dates = HashMap<String, Int>()
    private val labels = LabelVotes()

    /** Bu karede en iyi görüntüsü yenilenen adların anahtarlarını döner. */
    fun add(lines: List<TextLine>, width: Int, height: Int, sharpness: (TextLine) -> Float): Set<String> {
        val texts = lines.map { it.text }
        labels.add(LabelReader.read(lines.sortedBy { it.top }.map { it.text }))
        BoxText.expiry(texts).let { if (it.isNotEmpty()) dates[it] = (dates[it] ?: 0) + 1 }
        if (strength.isEmpty()) strength = BoxText.strength(texts)
        if (form.isEmpty()) form = BoxText.form(texts)
        // Lens kutusunun bir yüzünde "salin solüsyonu" gibi yazılar olsa da lens sayılır.
        if (BoxText.form(texts) == BoxText.LENS) form = BoxText.LENS
        ingredients += BoxText.ingredients(texts)
        if (count == 0) count = BoxText.count(texts)
        if (BoxText.form(texts) == BoxText.LENS) BoxText.lensSpecs(texts).forEach { (key, value) ->
            val votes = specs.getOrPut(key) { HashMap() }
            votes[value] = (votes[value] ?: 0) + 1
        }

        val improved = mutableSetOf<String>()
        // Kutuda ad genellikle en büyük yazıdır.
        lines.sortedByDescending { it.bottom - it.top }
            .mapNotNull { line -> BoxText.nameIn(line.text)?.let { line to it } }
            .take(3)
            .forEach { (line, name) ->
                val score = BoxText.score(line, width, height, sharpness(line))
                val key = BoxText.key(name)
                val c = candidates.getOrPut(key) { Candidate(name, isListed(name)) }
                c.seen++
                c.total += score
                if (score > c.best) {
                    c.best = score
                    c.name = name
                    improved += key
                }
            }
        return improved
    }

    /** İlaç listesinde markası olan ad, etiketteki yazılardan önce gelir. */
    private fun ranked() = candidates.entries.sortedWith(
        compareByDescending<MutableMap.MutableEntry<String, Candidate>> { it.value.listed && it.value.seen >= 2 }
            .thenByDescending { it.value.total }
    )

    /** Üretim tarihi SKT'nin önüne geçmesin: en ileri tarih; tek karelik yanlış okuma elenir. */
    private fun expiry(): String {
        val repeated = dates.filterValues { it >= 2 }.keys
        return repeated.ifEmpty { dates.keys }.maxByOrNull { it.substring(3) + it.substring(0, 2) } ?: ""
    }

    fun bestKeys(): List<String> = ranked().take(4).map { it.key }

    fun info(): ScanInfo {
        // Etken madde satırı ad seçeneği olarak sunulmaz (başka aday varsa).
        val seen = ranked().filter { it.value.seen >= 2 }.map { it.value }
        val brands = seen.filterNot { c -> ingredients.any { BoxText.key(it) in BoxText.key(c.name) } }
        val top = brands.ifEmpty { seen }.take(4)
        val first = top.firstOrNull()
        return ScanInfo(
            name = first?.name ?: "",
            ingredient = ingredients.take(3).joinToString(" + "),
            alternatives = top.drop(1).map { it.name },
            // Lenste "doz" yerine numaralar; her biri en çok okunan değer.
            strength = if (form == BoxText.LENS) {
                BoxText.specText(specs.mapValues { votes -> votes.value.maxByOrNull { it.value }!!.key })
            } else strength,
            form = form, expiry = expiry(),
            stable = (first?.seen ?: 0) >= 3,
            label = labels.result(),
            count = count,
        )
    }
}
