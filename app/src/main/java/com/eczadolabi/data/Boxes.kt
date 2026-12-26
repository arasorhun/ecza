package com.eczadolabi.data

import java.io.Serializable

/** Formdaki bir kutu. id boşsa henüz kaydedilmemiştir. */
data class BoxDraft(
    val id: String = "",
    /** Yazıldığı gibi; kaydederken "AA/YYYY" biçimine çevrilir. */
    val expiry: String = "",
    val barcode: String = "",
    val serial: String = "",
) : Serializable

/** Kameradan gelen kutunun formdaki kutularla birleşmesi. */
sealed interface ScanMerge {
    /** Soru sormadan uygulanabildi. */
    data class Done(val boxes: List<BoxDraft>) : ScanMerge

    /** Kullanıcı karar vermeli: replace içindekilerden birinin tarihi mi düzeltilecek, yeni kutu mu? */
    data class Ask(val scanned: BoxDraft, val replace: ArrayList<Int>, val canAdd: Boolean) : ScanMerge, Serializable
}

fun mergeScan(boxes: List<BoxDraft>, scanned: BoxDraft): ScanMerge {
    fun replaced(index: Int, box: BoxDraft) = ScanMerge.Done(boxes.toMutableList().also { it[index] = box })
    fun filled(old: BoxDraft) = old.copy(
        expiry = scanned.expiry.ifEmpty { old.expiry },
        barcode = old.barcode.ifEmpty { scanned.barcode },
        serial = old.serial.ifEmpty { scanned.serial },
    )
    if (scanned.expiry.isEmpty() && scanned.barcode.isEmpty() && scanned.serial.isEmpty()) return ScanMerge.Done(boxes)

    // Seri numarası aynıysa aynı kutudur.
    val same = boxes.indexOfFirst { scanned.serial.isNotEmpty() && it.serial == scanned.serial }
    if (same >= 0) {
        val old = boxes[same]
        return if (old.expiry.isEmpty() || scanned.expiry.isEmpty() || old.expiry == scanned.expiry) replaced(same, filled(old))
        else ScanMerge.Ask(scanned, arrayListOf(same), canAdd = false)
    }
    // Seri numaraları farklıysa başka kutudur.
    fun differs(box: BoxDraft) = scanned.serial.isNotEmpty() && box.serial.isNotEmpty()

    val blank = boxes.indexOfFirst { it.expiry.isEmpty() && !differs(it) }
    if (blank >= 0) return replaced(blank, filled(boxes[blank]))
    if (boxes.isEmpty()) return ScanMerge.Done(listOf(scanned))

    val candidates = ArrayList(boxes.indices.filter { !differs(boxes[it]) })
    if (candidates.isEmpty()) return ScanMerge.Done(boxes + scanned)
    if (scanned.expiry.isEmpty()) {
        val index = candidates.firstOrNull { boxes[it].barcode.isEmpty() } ?: return ScanMerge.Done(boxes)
        return replaced(index, filled(boxes[index]))
    }
    return ScanMerge.Ask(scanned, candidates, canAdd = true)
}

/** Soruya verilen cevap: index null ise yeni kutu olarak eklenir. */
fun answer(boxes: List<BoxDraft>, ask: ScanMerge.Ask, index: Int?): List<BoxDraft> {
    val s = ask.scanned
    if (index == null) return boxes + s
    return boxes.toMutableList().also { list ->
        val old = list[index]
        list[index] = old.copy(
            expiry = s.expiry,
            barcode = s.barcode.ifEmpty { old.barcode },
            serial = s.serial.ifEmpty { old.serial },
        )
    }
}
