package com.eczadolabi.data

/**
 * Bir ilacın adet bilgisi (kutuların toplamı). Sayı saklanıp azaltılmaz: sayıldığı andaki adetten
 * sonraki kullanımlar çıkarılır. Böylece iki telefon çakışmaz, "İptal et" de adedi geri getirir.
 *
 * @param count sayıldığı andaki adet; -1 bilinmiyor
 * @param capacity bir kutudaki adet; 0 bilinmiyor
 * @param perUse her kullanımda düşen adet; 0 ise hiçbir şey düşülmez
 */
data class Stock(val count: Int, val capacity: Int, val perUse: Int, val since: Long) {
    /** Kalan adet; bilinmeyen bir varsayım gerekiyorsa null. */
    fun remaining(uses: List<Long>, boxes: List<Long>): Int? {
        if (count < 0) return null
        val used = uses.count { it > since }
        if (used > 0 && perUse <= 0) return null
        val added = boxes.count { it > since } * capacity
        return maxOf(0, count + added - used * perUse)
    }

    /**
     * Kalan adedin kutulara tahmini dağılımı. Kutular son kullanmaya göre sıralı verilir; önce
     * tarihi en yakın olandan kullanıldığı varsayılır. Tutarsızsa null.
     */
    fun perBox(remaining: Int, boxes: Int): List<Int>? {
        if (capacity <= 0 || boxes <= 0 || remaining > capacity * boxes) return null
        var left = remaining
        return List(boxes) { minOf(capacity, left).also { left -= it } }.reversed()
    }

    fun low(remaining: Int): Boolean = remaining <= maxOf(perUse, capacity / 5)

    /** Adet sayılamıyorsa: son kutu eklendiğinden beri kutunun yarısı kadar kullanıldı mı? */
    fun mayRunLow(uses: List<Long>, boxes: List<Long>): Boolean {
        if (capacity <= 0) return false
        val from = maxOf(since, boxes.maxOrNull() ?: 0L)
        return uses.count { it > from } * maxOf(perUse, 1) * 2 >= capacity
    }

    /** Ana sayfadaki uyarı; gerek yoksa null. */
    fun warning(uses: List<Long>, boxes: List<Long>): String? {
        val left = remaining(uses, boxes)
        return when {
            left != null -> if (low(left)) "Az kaldı: $left adet" else null
            mayRunLow(uses, boxes) -> "Azalıyor olabilir, kutuyu kontrol edin"
            else -> null
        }
    }
}
