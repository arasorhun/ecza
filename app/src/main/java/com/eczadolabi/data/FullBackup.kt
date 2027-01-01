package com.eczadolabi.data

/** Yeniden kurulum yedeği: sıradan yedeğin başına bu telefonun kimliği eklenir. */
object FullBackup {
    private const val HEADER = "ECZATAM1"

    /** fields: ad, cihaz kimliği, dolap kimliği, dolap adı, rol, aile anahtarı. */
    fun wrap(fields: List<String>, records: ByteArray): ByteArray {
        require(fields.size == 6)
        val head = (listOf(HEADER) + fields.map { it.replace('\n', ' ') }).joinToString("") { it + "\n" }
        return head.toByteArray() + records
    }

    /** Sıradan yedek dosyasıysa null. */
    fun unwrap(data: ByteArray): Pair<List<String>, ByteArray>? {
        if (!data.copyOf(minOf(data.size, HEADER.length + 1)).contentEquals("$HEADER\n".toByteArray())) return null
        var from = 0
        val lines = List(7) {
            var end = from
            while (end < data.size && data[end] != '\n'.code.toByte()) end++
            if (end == data.size) return null
            String(data, from, end - from).also { from = end + 1 }
        }
        return lines.drop(1) to data.copyOfRange(from, data.size)
    }
}
