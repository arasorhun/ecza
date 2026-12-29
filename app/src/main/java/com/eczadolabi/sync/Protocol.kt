package com.eczadolabi.sync

import java.io.*

/** Bir ilaç kaydının ağda taşınan hali (silinmiş kayıtlar dahil). */
data class SyncRecord(
    val id: String,
    val name: String,
    val ingredient: String,
    val strength: String,
    val form: String,
    val manufacturer: String,
    val note: String,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String,
    val version: Int,
    val deleted: Boolean,
    val photo: String,
    val image: ByteArray? = null,
    val home: String = "",
)

/** Bir kutunun ağda ve yedekte taşınan hali. */
data class BoxRecord(
    val id: String,
    val medicineId: String,
    val expiry: String,
    val barcode: String,
    val serial: String,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String,
    val version: Int,
    val deleted: Boolean,
)

/** "İçtim" kaydı. Yalnız iptal edilebilir; medicineId boşsa bir aile üyesinin adıdır. */
data class IntakeRecord(val id: String, val medicineId: String, val person: String, val takenAt: Long, val cancelled: Boolean)

/** Bir kürün ağda ve yedekte taşınan hali. */
data class CourseRecord(
    val id: String, val medicineId: String, val person: String, val devices: String, val times: String,
    val startDay: Long, val days: Int, val ended: Boolean, val createdAt: Long,
    val updatedAt: Long, val updatedBy: String, val version: Int,
)

/** İlaçlar, kutular ve kullanım kayıtları birlikte. */
data class Records(val medicines: List<SyncRecord>, val boxes: List<BoxRecord>, val intakes: List<IntakeRecord> = emptyList(),
    val courses: List<CourseRecord> = emptyList())

data class Stamp(val id: String, val version: Int, val updatedAt: Long, val updatedBy: String)

val SyncRecord.stamp get() = Stamp(id, version, updatedAt, updatedBy)
val BoxRecord.stamp get() = Stamp(id, version, updatedAt, updatedBy)
val CourseRecord.stamp get() = Stamp(id, version, updatedAt, updatedBy)
val IntakeRecord.stamp get() = intakeStamp(id, takenAt, cancelled)

/** İptal her zaman kazanır; ad kaydında yeni yazılan kazanır. */
fun intakeStamp(id: String, takenAt: Long, cancelled: Boolean) = Stamp(id, if (cancelled) 2 else 1, takenAt, "")

/** İki telefon da aynı kazananı seçsin diye tek kural. */
fun Stamp.isNewerThan(other: Stamp?): Boolean = when {
    other == null -> true
    version != other.version -> version > other.version
    updatedAt != other.updatedAt -> updatedAt > other.updatedAt
    else -> updatedBy > other.updatedBy
}

/** Veritabanının kısa özeti: aynıysa eşitlemeye gerek yok. */
fun digest(stamps: List<Stamp>): String =
    Crypto.tag(stamps.sortedBy { it.id }.joinToString(";") { "${it.id},${it.version},${it.updatedAt},${it.updatedBy}" })

interface SyncStore {
    /** İlaç, kutu ve kullanım damgaları; kimlikler çakışmaz. */
    fun stamps(): List<Stamp>

    /** Bu telefonda dosyası bulunan resimler. */
    fun photos(): Set<String>

    /** withImage: karşıda resim yoksa dosyayı da ekle. */
    fun records(ids: List<String>, withImage: (String) -> Boolean): Records

    /** Yalnız yereldekinden yeni olanları yazar. */
    fun apply(records: Records)
}

data class Cabinet(val id: String, val name: String, val key: String)

/** Katılma ve eşitleme aynı konuşmayı kullanır; katılmada ek olarak aile bilgisi verilir. */
object SyncSession {
    /** onCabinet: yalnız katılırken çağrılır, veri alışverişinden önce. Karşıdakinin adını döner. */
    fun client(channel: SecureChannel, myName: String, store: SyncStore, onCabinet: (Cabinet) -> Unit = {}): String {
        channel.send(write { writeText(myName) })
        val (peer, cabinet) = read(channel.receive()) {
            readText() to if (readBoolean()) Cabinet(readText(), readText(), readText()) else null
        }
        cabinet?.let(onCabinet)

        channel.send(write { writeHave(store) })
        val theirs = read(channel.receive()) {
            val records = readRecords()
            records to readHave()
        }
        store.apply(theirs.first)
        channel.send(write { writeRecords(missing(store, theirs.second)) })
        channel.receive() // tamam
        return peer
    }

    /** onHello: karşı taraf anahtarı bildiğini kanıtladı. Aile bilgisi verilecekse döner. */
    fun server(channel: SecureChannel, myName: String, store: SyncStore, onHello: () -> Cabinet?): String {
        val peer = read(channel.receive()) { readText() }
        val cabinet = onHello()
        channel.send(write {
            writeText(myName)
            writeBoolean(cabinet != null)
            cabinet?.let { writeText(it.id); writeText(it.name); writeText(it.key) }
        })

        val have = read(channel.receive()) { readHave() }
        channel.send(write {
            writeRecords(missing(store, have))
            writeHave(store)
        })
        store.apply(read(channel.receive()) { readRecords() })
        channel.send(write { writeBoolean(true) })
        channel.awaitClose()
        return peer
    }

    private class Have(val stamps: Map<String, Stamp>, val photos: Set<String>)

    private fun missing(store: SyncStore, theirs: Have): Records {
        val ids = store.stamps().filter { it.isNewerThan(theirs.stamps[it.id]) }.map { it.id }
        return store.records(ids) { it !in theirs.photos }
    }

    private fun DataOutputStream.writeHave(store: SyncStore) {
        val stamps = store.stamps()
        writeInt(stamps.size)
        stamps.forEach { writeText(it.id); writeInt(it.version); writeLong(it.updatedAt); writeText(it.updatedBy) }
        val photos = store.photos()
        writeInt(photos.size)
        photos.forEach { writeText(it) }
    }

    private fun DataInputStream.readHave(): Have {
        val stamps = List(count()) { Stamp(readText(), readInt(), readLong(), readText()) }
        return Have(stamps.associateBy { it.id }, List(count()) { readText() }.toSet())
    }

    private const val BACKUP = "ECZAYEDEK4"
    /** 0.9.0.1 ve öncesi: kullanım kaydı yok. */
    private const val OLD_BACKUP = "ECZAYEDEK1"
    /** 0.9.0.2: ev bilgisi yok. */
    private const val NO_HOME_BACKUP = "ECZAYEDEK2"
    /** 0.9.0.6: kür yok. */
    private const val NO_COURSE_BACKUP = "ECZAYEDEK3"

    /** Yedek dosyası: ağdaki kayıt biçiminin aynısı, resimlerle. Aile anahtarı girmez. */
    fun backup(store: SyncStore): ByteArray = write {
        writeText(BACKUP)
        writeRecords(store.records(store.stamps().map { it.id }) { true })
    }

    /** Dosya bu biçimde değilse ya da yarımsa IOException; hiçbir şey uygulanmadan döner. */
    fun readBackup(data: ByteArray): Records = try {
        read(data) {
            val header = readText()
            if (header !in listOf(BACKUP, NO_COURSE_BACKUP, NO_HOME_BACKUP, OLD_BACKUP)) throw IOException("Yedek dosyası değil")
            readRecords(
                withIntakes = header != OLD_BACKUP,
                withHome = header == BACKUP || header == NO_COURSE_BACKUP,
                withCourses = header == BACKUP,
            )
        }
    } catch (e: IOException) {
        throw e
    } catch (e: RuntimeException) {
        throw IOException("Yedek dosyası bozuk", e)
    }

    private fun DataOutputStream.writeRecords(all: Records) {
        writeInt(all.medicines.size)
        all.medicines.forEach { r ->
            listOf(r.id, r.name, r.ingredient, r.strength, r.form, r.manufacturer, r.note, r.updatedBy, r.photo, r.home)
                .forEach { writeText(it) }
            writeLong(r.createdAt); writeLong(r.updatedAt); writeInt(r.version); writeBoolean(r.deleted)
            writeInt(r.image?.size ?: -1)
            r.image?.let { write(it) }
        }
        writeInt(all.boxes.size)
        all.boxes.forEach { b ->
            listOf(b.id, b.medicineId, b.expiry, b.barcode, b.serial, b.updatedBy).forEach { writeText(it) }
            writeLong(b.createdAt); writeLong(b.updatedAt); writeInt(b.version); writeBoolean(b.deleted)
        }
        writeInt(all.intakes.size)
        all.intakes.forEach { i ->
            listOf(i.id, i.medicineId, i.person).forEach { writeText(it) }
            writeLong(i.takenAt); writeBoolean(i.cancelled)
        }
        writeInt(all.courses.size)
        all.courses.forEach { c ->
            listOf(c.id, c.medicineId, c.person, c.devices, c.times, c.updatedBy).forEach { writeText(it) }
            writeLong(c.startDay); writeInt(c.days); writeBoolean(c.ended)
            writeLong(c.createdAt); writeLong(c.updatedAt); writeInt(c.version)
        }
    }

    private fun DataInputStream.readRecords(withIntakes: Boolean = true, withHome: Boolean = true, withCourses: Boolean = true) = Records(
        List(count()) { readMedicine(withHome) }, List(count()) { readBox() },
        if (withIntakes) List(count()) { IntakeRecord(readText(), readText(), readText(), readLong(), readBoolean()) } else emptyList(),
        if (withCourses) List(count()) { readCourse() } else emptyList(),
    )

    private fun DataInputStream.readCourse(): CourseRecord {
        val t = List(6) { readText() }
        return CourseRecord(t[0], t[1], t[2], t[3], t[4], readLong(), readInt(), readBoolean(), readLong(), readLong(), t[5], readInt())
    }

    private fun DataInputStream.readBox(): BoxRecord {
        val t = List(6) { readText() }
        return BoxRecord(t[0], t[1], t[2], t[3], t[4], readLong(), readLong(), t[5], readInt(), readBoolean())
    }

    private fun DataInputStream.readMedicine(withHome: Boolean): SyncRecord {
        val t = List(if (withHome) 10 else 9) { readText() }
        val createdAt = readLong()
        val updatedAt = readLong()
        val version = readInt()
        val deleted = readBoolean()
        val size = readInt()
        if (size > available()) throw IOException("Geçersiz veri")
        val image = if (size < 0) null else ByteArray(size).also { readFully(it) }
        return SyncRecord(t[0], t[1], t[2], t[3], t[4], t[5], t[6], createdAt, updatedAt, t[7], version, deleted, t[8], image, t.getOrElse(9) { "" })
    }

    private fun DataInputStream.count(): Int =
        readInt().also { if (it < 0 || it > available()) throw IOException("Geçersiz veri") }

    private fun DataOutputStream.writeText(value: String) {
        val bytes = value.toByteArray()
        writeInt(bytes.size)
        write(bytes)
    }

    private fun DataInputStream.readText(): String = String(ByteArray(count()).also { readFully(it) })

    private fun write(block: DataOutputStream.() -> Unit): ByteArray {
        val bytes = ByteArrayOutputStream()
        DataOutputStream(bytes).use(block)
        return bytes.toByteArray()
    }

    private fun <T> read(data: ByteArray, block: DataInputStream.() -> T): T =
        DataInputStream(ByteArrayInputStream(data)).use(block)
}
