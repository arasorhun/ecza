package com.eczadolabi.leaflet

import android.content.Context
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import org.json.JSONObject

/** TİTCK'nın KÜB/KT sayfasından kullanma talimatını (KT) bulur ve indirir. Ağ iş parçacığında çağrılır. */
class LeafletSource(context: Context) {
    private val folder = File(context.cacheDir, "kt")
    private val prefs = context.getSharedPreferences("leaflets", Context.MODE_PRIVATE)

    /** Daha önce açılan prospektüs; internet olmadan da gösterilir. */
    fun cached(name: String): File? = prefs.getString(name, null)?.let { File(folder, it) }?.takeIf { it.isFile }

    fun search(name: String): List<Leaflet> = retry { searchOnce(name) }

    fun download(name: String, leaflet: Leaflet): File = retry { downloadOnce(name, leaflet) }

    /** Yanlış seçilen prospektüs unutulur, yeniden sorulur. */
    fun forget(name: String) = prefs.edit().remove(name).apply()

    /** Site ara sıra yanıt vermiyor: üç kez denenir. */
    private fun <T> retry(block: () -> T): T {
        repeat(2) {
            try {
                return block()
            } catch (e: IOException) {
                Thread.sleep(1500)
            }
        }
        return block()
    }

    private fun searchOnce(name: String): List<Leaflet> {
        val page = connect(PAGE)
        val html = page.text()
        val cookies = page.headerFields.entries.filter { it.key.equals("Set-Cookie", true) }
            .flatMap { it.value }.joinToString("; ") { it.substringBefore(';') }
        val token = LeafletMatch.token(html) ?: throw IOException("Sayfa düzeni değişmiş")

        val form = StringBuilder("draw=1&start=0&length=100&_token=$token")
        fun add(key: String, value: String) {
            form.append('&').append(URLEncoder.encode(key, "UTF-8")).append('=').append(URLEncoder.encode(value, "UTF-8"))
        }
        add("search[value]", LeafletMatch.query(name))
        add("search[regex]", "false")
        COLUMNS.forEachIndexed { i, column ->
            add("columns[$i][data]", column)
            add("columns[$i][name]", "")
            add("columns[$i][searchable]", (i < 3).toString())
            add("columns[$i][orderable]", (i < 5).toString())
            add("columns[$i][search][value]", "")
        }
        add("order[0][column]", "4")
        add("order[0][dir]", "desc")

        val post = connect(DATA)
        post.requestMethod = "POST"
        post.doOutput = true
        post.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
        post.setRequestProperty("X-Requested-With", "XMLHttpRequest")
        post.setRequestProperty("Referer", PAGE)
        post.setRequestProperty("Cookie", cookies)
        post.outputStream.use { it.write(form.toString().toByteArray()) }
        val rows = JSONObject(post.text()).getJSONArray("data")
        return (0 until rows.length()).mapNotNull { i ->
            val row = rows.getJSONObject(i)
            val link = LeafletMatch.link(row.optString("documentPathKt")) ?: return@mapNotNull null
            Leaflet(row.optString("name"), link)
        }
    }

    /** PDF'i indirir; name altında saklar. */
    private fun downloadOnce(name: String, leaflet: Leaflet): File {
        val connection = connect(leaflet.url)
        val bytes = connection.bytes()
        if (bytes.size < 4 || String(bytes, 0, 4) != "%PDF") throw IOException("PDF gelmedi")
        folder.mkdirs()
        val file = File(folder, Integer.toHexString(leaflet.url.hashCode()) + ".pdf")
        file.writeBytes(bytes)
        prefs.edit().putString(name, file.name).apply()
        return file
    }

    private fun connect(address: String) = (URL(address).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000
        readTimeout = 30_000
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) EczaDolabim")
    }

    private fun HttpURLConnection.bytes(): ByteArray = try {
        if (responseCode != 200 || !url.host.endsWith("titck.gov.tr")) throw IOException("HTTP $responseCode")
        inputStream.use { it.readBytes() }
    } finally {
        disconnect()
    }

    private fun HttpURLConnection.text() = String(bytes())

    companion object {
        const val PAGE = "https://titck.gov.tr/kubkt"
        private const val DATA = "https://titck.gov.tr/getkubktviewdatatable"
        private val COLUMNS = listOf(
            "name", "element", "firmName", "confirmationDateKub", "confirmationDateKt", "documentPathKub", "documentPathKt",
        )

        /** Uygulama içinde açılamazsa tarayıcıda aynı resmi sayfa, arama dolu olarak. */
        fun webPage(name: String): String = "$PAGE?search=" + URLEncoder.encode(LeafletMatch.query(name), "UTF-8")
    }
}
