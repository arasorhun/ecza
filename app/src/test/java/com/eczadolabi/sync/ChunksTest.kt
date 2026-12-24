package com.eczadolabi.sync

import org.junit.Assert.*
import org.junit.Test

class ChunksTest {
    @Test fun rebuildsLongText() {
        val text = "ilaç".repeat(5000)
        val parts = Chunks.split(text)
        val collector = Chunks.Collector()
        parts.indices.drop(1).forEach { assertNull(collector.add(it, parts.size, parts[it])) }
        assertEquals(text, collector.add(0, parts.size, parts[0]))
    }
}
