package com.eczadolabi.data

import java.util.Locale

/** Kişi adı: her sözcüğün ilk harfi Türkçe kuralla büyük (i → İ). Kalan harflere dokunulmaz. */
fun personName(text: String): String {
    val turkish = Locale("tr", "TR")
    return text.trim().split(Regex("\\s+")).joinToString(" ") { word ->
        word.replaceFirstChar { it.toString().uppercase(turkish) }
    }
}
