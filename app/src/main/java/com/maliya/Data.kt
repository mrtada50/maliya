package com.maliya
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tx", indices = [Index("at"), Index("deletedAt")])
data class Tx(@PrimaryKey(autoGenerate = true) val id: Long = 0, val type: Type, val amount: Long,
    val category: String, val note: String, val at: Long, val deletedAt: Long? = null,
    val necessary: Boolean = true, val card: Boolean = false)

@Dao interface TxDao {
    @Query("SELECT * FROM tx ORDER BY at DESC") fun all(): Flow<List<Tx>>
    @Upsert suspend fun add(t: Tx)
    @Query("SELECT * FROM tx") suspend fun list(): List<Tx>
    @Query("DELETE FROM tx") suspend fun clear()
    @Insert suspend fun addAll(t: List<Tx>)
    @Insert suspend fun insert(t: Tx): Long
    @Query("UPDATE tx SET category = :to WHERE category = :from AND type = 'INCOME'") suspend fun moveSource(from: String, to: String)
    @Query("SELECT * FROM tx WHERE id = :id") suspend fun find(id: Long): Tx?
    @Query("DELETE FROM tx WHERE id = :id AND deletedAt IS NOT NULL") suspend fun destroy(id: Long)
    @Query("UPDATE tx SET category = :to WHERE category = :from AND type = 'EXPENSE'") suspend fun move(from: String, to: String)
    @Query("UPDATE tx SET deletedAt = :time WHERE id = :id") suspend fun setDeleted(id: Long, time: Long?)
    @Query("DELETE FROM tx WHERE deletedAt < :limit") suspend fun purge(limit: Long)
}

enum class Kind { OWED_ME, I_OWE, PLANNED }
@Entity(tableName = "due")
data class Due(@PrimaryKey(autoGenerate = true) val id: Long = 0, val kind: Kind, val name: String, val amount: Long, val done: Boolean = false,
    val category: String = "", val date: Long = 0)

@Dao interface DueDao {
    @Query("SELECT * FROM due ORDER BY id DESC") fun all(): Flow<List<Due>>
    @Query("SELECT * FROM due") suspend fun list(): List<Due>
    @Upsert suspend fun add(d: Due)
    @Insert suspend fun addAll(d: List<Due>)
    @Query("UPDATE due SET done = 1 WHERE id = :id AND done = 0") suspend fun close(id: Long): Int
    @Query("DELETE FROM due WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM due") suspend fun clear()
}

val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.execSQL(
        "CREATE TABLE IF NOT EXISTS `due` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `amount` INTEGER NOT NULL, `done` INTEGER NOT NULL)")
}

val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tx ADD COLUMN necessary INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE tx ADD COLUMN card INTEGER NOT NULL DEFAULT 0")
    }
}

@Entity(tableName = "audit")
data class Audit(@PrimaryKey(autoGenerate = true) val id: Long = 0, val txId: Long, val oldData: String, val newData: String, val changed: String, val at: Long)

@Dao interface AuditDao {
    @Insert suspend fun add(a: Audit)
    @Query("SELECT * FROM audit WHERE txId = :tx ORDER BY at DESC") fun of(tx: Long): Flow<List<Audit>>
    @Query("DELETE FROM audit") suspend fun clear()
}

val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) = db.execSQL(
        "CREATE TABLE IF NOT EXISTS `audit` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `txId` INTEGER NOT NULL, `oldData` TEXT NOT NULL, `newData` TEXT NOT NULL, `changed` TEXT NOT NULL, `at` INTEGER NOT NULL)")
}

val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE due ADD COLUMN category TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE due ADD COLUMN date INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [Tx::class, Due::class, Audit::class], version = 5, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun dao(): TxDao
    abstract fun dues(): DueDao
    abstract fun audit(): AuditDao
    companion object {
        @Volatile private var i: Db? = null
        fun get(c: Context) = i ?: synchronized(this) {
            i ?: Room.databaseBuilder(c.applicationContext, Db::class.java, "maliya.db").addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build().also { i = it }
        }
    }
}
