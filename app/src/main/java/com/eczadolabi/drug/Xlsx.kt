package com.eczadolabi.drug

import org.xml.sax.Attributes
import org.xml.sax.helpers.DefaultHandler
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.SAXParserFactory

/** Dosyanın düzeni beklediğimiz gibi değil: eldeki veritabanı korunmalı. */
class FormatChanged(message: String) : Exception(message)

/** TİTCK Excel dosyasının ilk sayfasını okur. Ek kütüphane kullanmaz. */
object Xlsx {
    private const val LIMIT = 60 * 1024 * 1024
    private val COLUMNS = listOf("BARKOD", "ÜRÜN ADI", "ETKİN MADDE", "ATC KODU", "RUHSAT SAHİBİ")

    fun read(input: InputStream): DrugDb {
        var strings: ByteArray? = null
        var sheet: ByteArray? = null
        ZipInputStream(input).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                when (entry.name) {
                    "xl/sharedStrings.xml" -> strings = zip.readLimited()
                    "xl/worksheets/sheet1.xml" -> sheet = zip.readLimited()
                }
            }
        }
        val data = sheet ?: throw FormatChanged("Excel sayfası bulunamadı")
        val shared = strings?.let(::sharedStrings).orEmpty()
        var columns: Map<String, String>? = null
        val drugs = ArrayList<Drug>()
        rows(data, shared) { cells ->
            val header = columns
            if (header == null) {
                val byTitle = cells.entries.associate { it.value.trim() to it.key }
                if (COLUMNS.all { it in byTitle }) columns = COLUMNS.associateWith { byTitle.getValue(it) }
            } else {
                fun cell(title: String) = cells[header.getValue(title)].orEmpty().replace(Regex("""[\t\r\n\u00A0]+"""), " ").trim()
                val name = cell("ÜRÜN ADI")
                if (name.isNotEmpty()) {
                    val barcode = cell("BARKOD").toBigDecimalOrNull()?.toPlainString().orEmpty()
                    drugs += Drug(barcode, name, cell("ETKİN MADDE"), cell("ATC KODU"), cell("RUHSAT SAHİBİ"))
                }
            }
        }
        if (columns == null) throw FormatChanged("Sütun başlıkları değişmiş")
        if (drugs.count { it.barcode.length == 13 } < drugs.size * 0.9 || drugs.isEmpty())
            throw FormatChanged("Barkod sütunu okunamadı")
        return DrugDb(drugs)
    }

    private fun InputStream.readLimited(): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > LIMIT) throw FormatChanged("Dosya beklenenden çok büyük")
        }
    }

    private fun parse(data: ByteArray, handler: DefaultHandler) =
        SAXParserFactory.newInstance().newSAXParser().parse(ByteArrayInputStream(data), handler)

    private fun sharedStrings(data: ByteArray): List<String> {
        val result = ArrayList<String>()
        parse(data, object : DefaultHandler() {
            val text = StringBuilder()
            var inText = false
            var phonetic = false
            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                when (qName.substringAfter(':')) {
                    "si" -> text.clear()
                    "rPh" -> phonetic = true
                    "t" -> inText = !phonetic
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inText) text.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                when (qName.substringAfter(':')) {
                    "t" -> inText = false
                    "rPh" -> phonetic = false
                    "si" -> result.add(text.toString())
                }
            }
        })
        return result
    }

    /** Her satırı sütun harfi -> değer olarak verir. */
    private fun rows(data: ByteArray, shared: List<String>, onRow: (Map<String, String>) -> Unit) {
        parse(data, object : DefaultHandler() {
            var row = HashMap<String, String>()
            var column = ""
            var type = ""
            val text = StringBuilder()
            var inValue = false
            override fun startElement(uri: String?, localName: String?, qName: String, attributes: Attributes) {
                when (qName.substringAfter(':')) {
                    "row" -> row = HashMap()
                    "c" -> {
                        column = attributes.getValue("r").orEmpty().takeWhile { it.isLetter() }
                        type = attributes.getValue("t").orEmpty()
                        text.clear()
                    }
                    "v", "t" -> inValue = true
                }
            }

            override fun characters(ch: CharArray, start: Int, length: Int) {
                if (inValue) text.append(ch, start, length)
            }

            override fun endElement(uri: String?, localName: String?, qName: String) {
                when (qName.substringAfter(':')) {
                    "v", "t" -> inValue = false
                    "c" -> {
                        val raw = text.toString()
                        row[column] = if (type == "s") shared.getOrNull(raw.toIntOrNull() ?: -1).orEmpty() else raw
                        text.clear()
                    }
                    "row" -> onRow(row)
                }
            }
        })
    }
}
