package com.eczadolabi.drug

/** İlaç kutusundaki karekod (GS1 DataMatrix) ya da çizgili barkod. */
data class BoxCode(val barcode: String, val expiry: String = "", val serial: String = "")

object Karekod {
    private const val GS = '\u001D'

    fun parse(raw: String): BoxCode? {
        var rest = raw.removePrefix("]d2").trimStart(GS)
        if (rest.length == 13 && rest.all { it.isDigit() }) return BoxCode(rest)
        if (!rest.startsWith("01") || rest.length < 16 || !rest.substring(2, 16).all { it.isDigit() }) return null
        val barcode = rest.substring(2, 16).removePrefix("0")
        rest = rest.substring(16)
        var expiry = ""
        var serial = ""
        while (rest.length > 2) {
            rest = rest.trimStart(GS)
            val id = rest.take(2)
            rest = rest.drop(2)
            when (id) {
                "17" -> {
                    val date = rest.take(6)
                    val month = date.drop(2).take(2).toIntOrNull()
                    if (date.length == 6 && date.all { it.isDigit() } && month in 1..12)
                        expiry = "%02d/20%s".format(month, date.take(2))
                    rest = rest.drop(6)
                }
                "21", "10" -> {
                    val value = rest.substringBefore(GS)
                    if (id == "21") serial = value
                    rest = rest.drop(value.length)
                }
                else -> break
            }
        }
        return BoxCode(barcode, expiry, serial)
    }
}
