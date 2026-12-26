package com.eczadolabi.sync

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlin.concurrent.thread

private class Memory(val items: MutableMap<String, SyncRecord> = HashMap(), val files: MutableMap<String, ByteArray> = HashMap()) : SyncStore {
    fun put(id: String, name: String, version: Int = 1, at: Long = 1, by: String = "a", deleted: Boolean = false, photo: String = "") {
        items[id] = SyncRecord(id, name, "", "", "", "", "", 1, at, by, version, deleted, photo, "")
    }

    @Synchronized override fun stamps() = items.values.map { it.stamp }
    @Synchronized override fun photos() = files.keys.toSet()
    @Synchronized override fun records(ids: List<String>, withImage: (String) -> Boolean) = ids.map { id ->
        val r = items.getValue(id)
        r.copy(image = files[r.photo]?.takeIf { withImage(r.photo) })
    }

    @Synchronized override fun apply(records: List<SyncRecord>) {
        for (r in records) {
            if (!r.stamp.isNewerThan(items[r.id]?.stamp)) continue
            r.image?.let { files[r.photo] = it }
            items[r.id] = r.copy(image = null)
        }
    }
}

class SyncTest {
    /** Gerçek soket üzerinden bir eşitleme; sunucu tarafındaki hatayı da döndürür. */
    private fun run(client: Memory, server: Memory, clientKey: String = "k", serverKey: String = "k", cabinet: Cabinet? = null): Cabinet? {
        var got: Cabinet? = null
        var serverError: Throwable? = null
        var done = java.util.concurrent.CountDownLatch(1)
        LanServer { link ->
            try {
                val (_, channel) = SecureChannel.server(link) { serverKey }
                SyncSession.server(channel, "Anne", server) { cabinet }
            } catch (e: Throwable) {
                serverError = e
            } finally {
                done.countDown()
            }
        }.use { lan ->
            try {
                SocketLink.connect("127.0.0.1", lan.port).use {
                    val channel = SecureChannel.client(it, SecureChannel.MODE_SYNC, clientKey)
                    assertEquals("Anne", SyncSession.client(channel, "Baba", client) { c -> got = c })
                }
            } finally {
                done.await()
            }
        }
        serverError?.let { throw it }
        return got
    }

    @Test fun ikiYonluEslesir() {
        val a = Memory().apply { put("1", "Parol") }
        val b = Memory().apply { put("2", "Arveles") }
        run(a, b)
        assertEquals(setOf("1", "2"), a.items.keys)
        assertEquals(a.items, b.items)
        assertEquals(digest(a.stamps()), digest(b.stamps()))
    }

    @Test fun yeniSurumVeSilmeKazanir() {
        val a = Memory().apply { put("1", "Eski"); put("2", "Silinen", version = 2, deleted = true) }
        val b = Memory().apply { put("1", "Yeni", version = 2); put("2", "Silinen") }
        run(a, b)
        assertEquals("Yeni", a.items.getValue("1").name)
        assertTrue(b.items.getValue("2").deleted)
    }

    @Test fun ayniSurumdeSonYazanKazanirVeIkiTarafAynidir() {
        val a = Memory().apply { put("1", "A", version = 2, at = 10) }
        val b = Memory().apply { put("1", "B", version = 2, at = 20, by = "b") }
        run(a, b)
        assertEquals("B", a.items.getValue("1").name)
        assertEquals("B", b.items.getValue("1").name)
    }

    @Test fun buyukResimParcaParcaGider() {
        val image = ByteArray(300_000) { (it % 251).toByte() }
        val a = Memory().apply { put("1", "Parol", photo = "p.jpg"); files["p.jpg"] = image }
        val b = Memory()
        run(a, b)
        assertArrayEquals(image, b.files["p.jpg"])
    }

    @Test fun katilirkenAileBilgisiGelir() {
        val cabinet = Cabinet("c1", "Bizim Dolap", Crypto.newKey())
        assertEquals(cabinet, run(Memory(), Memory(), cabinet = cabinet))
    }

    @Test fun yanlisAnahtarHicbirSeyAlamaz() {
        val a = Memory()
        val b = Memory().apply { put("1", "Parol") }
        try {
            run(a, b, clientKey = "yanlis", cabinet = Cabinet("c", "d", "gizli"))
            fail()
        } catch (e: IOException) {
        }
        assertTrue(a.items.isEmpty())
    }

    @Test fun duyuruGeriOkunur() {
        val beacon = Beacon("tag", "dev", 1234, "d")
        val data = beacon.encode()
        assertEquals(beacon, Beacon.decode(data, data.size))
        assertNull(Beacon.decode("x".toByteArray(), 1))
    }
}
