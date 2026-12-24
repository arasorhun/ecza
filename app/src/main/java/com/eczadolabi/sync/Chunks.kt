package com.eczadolabi.sync

/** Nearby küçük mesaj taşır; uzun metin parçalara bölünüp karşıda birleştirilir. */
object Chunks {
    const val SIZE = 6000
    fun split(text: String): List<String> = text.chunked(SIZE)

    class Collector {
        private val parts = HashMap<Int, String>()

        /** Tüm parçalar gelince metni, yoksa null döner. */
        fun add(index: Int, count: Int, part: String): String? {
            require(count in 1..5000 && index in 0 until count)
            parts[index] = part
            return if (parts.size == count) (0 until count).joinToString("") { parts.getValue(it) } else null
        }
    }
}
