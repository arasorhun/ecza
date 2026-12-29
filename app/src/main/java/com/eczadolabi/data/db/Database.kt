package com.eczadolabi.data.db

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** İlaç temel bilgileri. Her kutu boxes tablosunda ayrı kayıttır. */
@Entity(tableName = "medicines")
data class Medicine(
    @PrimaryKey val id: String,
    val cabinetId: String,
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
    /** Silinen kayıt saklanır ki eşitlemede geri gelmesin. */
    val deleted: Boolean,
    /** photos/ klasöründeki dosya adı; yoksa boş. */
    val photo: String,
    /** 0.6 ve öncesinden kalan alan; SKT artık kutuda. */
    val expiry: String,
    /** Bulunduğu ev; boşsa "Benim evim". */
    val home: String = "",
)

/** Evdeki tek bir kutu. */
@Entity(tableName = "boxes")
data class Box(
    @PrimaryKey val id: String,
    val medicineId: String,
    /** "AA/YYYY" ya da boş. */
    val expiry: String,
    val barcode: String,
    /** Karekoddaki seri numarası; yoksa boş. */
    val serial: String,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String,
    val version: Int,
    val deleted: Boolean,
)

/** "İçtim" kaydı. Silinmez, iptal edilir. */
@Entity(tableName = "intakes")
data class Intake(
    @PrimaryKey val id: String,
    val medicineId: String,
    val person: String,
    val takenAt: Long,
    val cancelled: Boolean,
)

@Dao
interface IntakeDao {
    @Query("SELECT * FROM intakes ORDER BY takenAt DESC")
    fun observeAll(): Flow<List<Intake>>

    @Query("SELECT * FROM intakes")
    suspend fun all(): List<Intake>

    @Query("SELECT * FROM intakes WHERE id = :id")
    suspend fun find(id: String): Intake?

    @Upsert
    suspend fun upsert(intake: Intake)
}

@Dao
interface BoxDao {
    @Query("SELECT * FROM boxes")
    fun observeAll(): Flow<List<Box>>

    @Query("SELECT * FROM boxes")
    suspend fun all(): List<Box>

    @Query("SELECT * FROM boxes WHERE id = :id")
    suspend fun find(id: String): Box?

    @Query("SELECT * FROM boxes WHERE medicineId = :medicineId AND deleted = 0")
    suspend fun of(medicineId: String): List<Box>

    @Upsert
    suspend fun upsert(box: Box)
}

@Dao
interface MedicineDao {
    @Query("SELECT * FROM medicines WHERE deleted = 0")
    fun observeActive(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines")
    fun observeAll(): Flow<List<Medicine>>

    @Query("SELECT * FROM medicines WHERE id = :id")
    suspend fun find(id: String): Medicine?

    @Query("SELECT * FROM medicines")
    suspend fun all(): List<Medicine>

    @Query("UPDATE medicines SET cabinetId = :cabinetId")
    suspend fun moveAll(cabinetId: String)

    @Upsert
    suspend fun upsert(medicine: Medicine)
}

/** İlaç kullanım kürü ve hatırlatması. */
@Entity(tableName = "courses")
data class Course(
    @PrimaryKey val id: String,
    val medicineId: String,
    val person: String,
    /** Hatırlatmanın çalacağı cihaz kimlikleri, virgülle. */
    val devices: String,
    /** "09:00,21:00" */
    val times: String,
    /** Başlangıç günü (epochDay). */
    val startDay: Long,
    /** Kaç gün; 0 ise süresiz. */
    val days: Int,
    val ended: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
    val updatedBy: String,
    val version: Int,
)

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses")
    fun observeAll(): Flow<List<Course>>

    @Query("SELECT * FROM courses")
    suspend fun all(): List<Course>

    @Query("SELECT * FROM courses WHERE id = :id")
    suspend fun find(id: String): Course?

    @Upsert
    suspend fun upsert(course: Course)
}

// Şema değişirse sürüm artırılır ve Migration yazılır; veri silen geri dönüş kullanılmaz.
@Database(entities = [Medicine::class, Box::class, Intake::class, Course::class], version = 6, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicines(): MedicineDao
    abstract fun boxes(): BoxDao
    abstract fun intakes(): IntakeDao
    abstract fun courses(): CourseDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN photo TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medicines ADD COLUMN expiry TEXT NOT NULL DEFAULT ''")
            }
        }

        // Her ilaca bir kutu. Kimlik ve sürüm ilaçtan türetilir ki iki telefon aynı kutuyu üretsin.
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS boxes (id TEXT NOT NULL, medicineId TEXT NOT NULL, expiry TEXT NOT NULL, " +
                        "barcode TEXT NOT NULL, serial TEXT NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                        "updatedBy TEXT NOT NULL, version INTEGER NOT NULL, deleted INTEGER NOT NULL, PRIMARY KEY(id))"
                )
                db.execSQL(
                    "INSERT INTO boxes SELECT id || ':1', id, expiry, '', '', createdAt, updatedAt, updatedBy, version, 0 " +
                        "FROM medicines WHERE deleted = 0"
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS intakes (id TEXT NOT NULL, medicineId TEXT NOT NULL, person TEXT NOT NULL, " +
                        "takenAt INTEGER NOT NULL, cancelled INTEGER NOT NULL, PRIMARY KEY(id))"
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN home TEXT NOT NULL DEFAULT ''")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS courses (id TEXT NOT NULL, medicineId TEXT NOT NULL, person TEXT NOT NULL, " +
                        "devices TEXT NOT NULL, times TEXT NOT NULL, startDay INTEGER NOT NULL, days INTEGER NOT NULL, " +
                        "ended INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, " +
                        "updatedBy TEXT NOT NULL, version INTEGER NOT NULL, PRIMARY KEY(id))"
                )
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "ecza.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build().also { instance = it }
        }
    }
}
