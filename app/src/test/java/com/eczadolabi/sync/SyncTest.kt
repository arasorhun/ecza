package com.eczadolabi.sync

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import kotlin.concurrent.thread

private class Memory(
    val items: MutableMap<String, SyncRecord> = HashMap(),
    val files: MutableMap<String, ByteArray> = HashMap(),
    val boxes: MutableMap<String, BoxRecord> = HashMap(),
) : SyncStore {
    fun put(id: String, name: String, version: Int = 1, at: Long = 1, by: String = "a", deleted: Boolean = false, photo: String = "") {
        items[id] = SyncRecord(id, name, "", "", "", "", "", 1, at, by, version, deleted, photo)
    }

    fun box(id: String, medicine: String, expiry: String, version: Int = 1, deleted: Boolean = false) {
        boxes[id] = BoxRecord(id, medicine, expiry, "869", "s", 1, 1, "a", version, deleted)
    }

    val intakes = mutableMapOf<String, IntakeRecord>()
    val courses = mutableMapOf<String, CourseRecord>()

    @Synchronized override fun stamps() = items.values.map { it.stamp } + boxes.values.map { it.stamp } + intakes.values.map { it.stamp } + courses.values.map { it.stamp }
    @Synchronized override fun photos() = files.keys.toSet()
    @Synchronized override fun records(ids: List<String>, withImage: (String) -> Boolean) = Records(
        ids.mapNotNull { items[it] }.map { r -> r.copy(image = files[r.photo]?.takeIf { withImage(r.photo) }) },
        ids.mapNotNull { boxes[it] },
        ids.mapNotNull { intakes[it] },
        ids.mapNotNull { courses[it] },
    )

    @Synchronized override fun apply(records: Records) {
        records.courses.forEach { if (it.stamp.isNewerThan(courses[it.id]?.stamp)) courses[it.id] = it }
        records.intakes.forEach { if (it.stamp.isNewerThan(intakes[it.id]?.stamp)) intakes[it.id] = it }
        for (r in records.medicines) {
            if (!r.stamp.isNewerThan(items[r.id]?.stamp)) continue
            r.image?.let { files[r.photo] = it }
            items[r.id] = r.copy(image = null)
        }
        for (b in records.boxes) if (b.stamp.isNewerThan(boxes[b.id]?.stamp)) boxes[b.id] = b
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

    @Test fun kutularIkiYonluEslesir() {
        val a = Memory().apply { put("1", "Parol"); box("k1", "1", "06/2027"); box("k2", "1", "01/2028", version = 2, deleted = true) }
        val b = Memory().apply { put("1", "Parol"); box("k2", "1", "01/2028"); box("k3", "1", "") }
        run(a, b)
        assertEquals(setOf("k1", "k2", "k3"), a.boxes.keys)
        assertEquals(a.boxes, b.boxes)
        assertTrue(b.boxes.getValue("k2").deleted)
        assertEquals(digest(a.stamps()), digest(b.stamps()))
    }

    @Test fun yedekGeriYuklenir() {
        val a = Memory().apply { put("1", "Parol", photo = "p.jpg"); files["p.jpg"] = byteArrayOf(1, 2, 3); box("k1", "1", "06/2027") }
        val data = SyncSession.backup(a)
        val b = Memory()
        b.apply(SyncSession.readBackup(data))
        assertEquals(a.items, b.items)
        assertEquals(a.boxes, b.boxes)
        assertArrayEquals(byteArrayOf(1, 2, 3), b.files["p.jpg"])
    }

    @Test fun kullanimKayitlariEslesirVeIptalKazanir() {
        val a = Memory().apply { intakes["i1"] = IntakeRecord("i1", "1", "İlker", 5, true) }
        val b = Memory().apply {
            intakes["i1"] = IntakeRecord("i1", "1", "İlker", 5, false)
            intakes["i2"] = IntakeRecord("i2", "1", "Ayşe", 6, false)
        }
        run(a, b)
        assertEquals(a.intakes, b.intakes)
        assertEquals(2, a.intakes.size)
        assertTrue(b.intakes.getValue("i1").cancelled)
        val c = Memory()
        c.apply(SyncSession.readBackup(SyncSession.backup(a)))
        assertEquals(a.intakes, c.intakes)
    }

    @Test fun evBilgisiEslesirVeYedeklenir() {
        val a = Memory().apply { put("1", "Parol"); items["1"] = items.getValue("1").copy(home = "Babam") }
        val b = Memory()
        run(a, b)
        assertEquals("Babam", b.items.getValue("1").home)
        val c = Memory()
        c.apply(SyncSession.readBackup(SyncSession.backup(a)))
        assertEquals("Babam", c.items.getValue("1").home)
    }

    @Test fun kurEslesirVeYedeklenir() {
        val course = CourseRecord("c1", "1", "İlker", "a,b", "09:00,21:00", 20_000, 7, false, 1, 2, "a", 1)
        val a = Memory().apply { courses["c1"] = course }
        val b = Memory()
        run(a, b)
        assertEquals(course, b.courses["c1"])
        val c = Memory()
        c.apply(SyncSession.readBackup(SyncSession.backup(a)))
        assertEquals(course, c.courses["c1"])
    }

    @Test fun bozukYedekReddedilir() {
        val data = SyncSession.backup(Memory().apply { put("1", "Parol") })
        for (bad in listOf("merhaba".toByteArray(), ByteArray(0), data.copyOf(data.size - 3), ByteArray(64) { -1 })) {
            try {
                SyncSession.readBackup(bad)
                fail()
            } catch (e: IOException) {
            }
        }
    }
}
