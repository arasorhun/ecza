package com.eczadolabi.data.db

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** İlaç temel bilgileri. Kutu, SKT ve stok Aşama 2'de ayrı tabloya gelecek. */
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
    /** "AA/YYYY" ya da boş. Aşama 2'de kutu kayıtlarına taşınacak. */
    val expiry: String,
)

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

// Şema değişirse sürüm artırılır ve Migration yazılır; veri silen geri dönüş kullanılmaz.
@Database(entities = [Medicine::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun medicines(): MedicineDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE medicines ADD COLUMN photo TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE medicines ADD COLUMN expiry TEXT NOT NULL DEFAULT ''")
            }
        }

        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "ecza.db")
                .addMigrations(MIGRATION_1_2)
                .build().also { instance = it }
        }
    }
}
