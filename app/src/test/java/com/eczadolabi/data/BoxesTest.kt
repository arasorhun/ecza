package com.eczadolabi.data

import org.junit.Assert.*
import org.junit.Test

class BoxesTest {
    private fun box(expiry: String = "", serial: String = "", id: String = "", barcode: String = "") =
        BoxDraft(id, expiry, barcode, serial)

    private fun done(boxes: List<BoxDraft>, scanned: BoxDraft) = (mergeScan(boxes, scanned) as ScanMerge.Done).boxes

    @Test fun bosKutuDoldurulur() =
        assertEquals(listOf(box("06/2028", id = "k")), done(listOf(box(id = "k")), box("06/2028")))

    /** Kullanıcının bildirdiği hata: 2021 kayıtlıyken okunan 2028 yok sayılıyordu. */
    @Test fun farkliTarihSorulurVeDuzeltilir() {
        val boxes = listOf(box("06/2021", id = "k"))
        val ask = mergeScan(boxes, box("06/2028")) as ScanMerge.Ask
        assertEquals(listOf(0), ask.replace)
        assertEquals("06/2028", answer(boxes, ask, 0).single().expiry)
        assertEquals("k", answer(boxes, ask, 0).single().id)
        assertEquals(listOf("06/2021", "06/2028"), answer(boxes, ask, null).map { it.expiry })
    }

    @Test fun ayniSeriAyniKutudur() {
        val boxes = listOf(box("06/2027", "A", "k"))
        assertEquals(boxes, done(boxes, box("06/2027", "A")))
        assertFalse((mergeScan(boxes, box("06/2028", "A")) as ScanMerge.Ask).canAdd)
    }

    @Test fun farkliSeriYeniKutudur() =
        assertEquals(2, done(listOf(box("06/2027", "A")), box("06/2027", "B")).size)

    @Test fun yalnizBarkodTarihiBozmaz() {
        val boxes = listOf(box("06/2027", id = "k"))
        assertEquals(listOf(box("06/2027", id = "k", barcode = "869")), done(boxes, box(barcode = "869")))
        assertEquals(boxes, done(boxes, box()))
    }
}
