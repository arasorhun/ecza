package com.eczadolabi.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FullBackupTest {
    @Test fun kimlikVeKayitlarAynenDoner() {
        val fields = listOf("Deneme", "cihaz", "dolap", "Ev Dolabı", "admin", "anahtar")
        val records = byteArrayOf(0, 10, 13, 10, 7)
        val (read, rest) = FullBackup.unwrap(FullBackup.wrap(fields, records))!!
        assertEquals(fields, read)
        assertArrayEquals(records, rest)
        assertNull(FullBackup.unwrap(records))
    }
}
