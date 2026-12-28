package com.focuspet.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.focuspet.domain.ChatMessage
import com.focuspet.domain.ChatStoreCodec
import kotlinx.coroutines.flow.Flow
import java.io.File

@Dao
interface FocusSessionDao {
    @Insert
    suspend fun insert(session: FocusSessionEntity): Long

    @Query("SELECT * FROM focus_session ORDER BY startAt ASC")
    fun observeAll(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_session ORDER BY startAt ASC")
    suspend fun getAll(): List<FocusSessionEntity>

    @Query("DELETE FROM focus_session")
    suspend fun clear()
}

@Dao
interface PetStateDao {
    @Query("SELECT * FROM pet_state WHERE id = 1")
    fun observe(): Flow<PetStateEntity?>

    @Query("SELECT * FROM pet_state WHERE id = 1")
    suspend fun get(): PetStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(state: PetStateEntity)

    @Query("DELETE FROM pet_state")
    suspend fun clear()
}

/**
 * Room 主库（version 2）：只保留 `focus_session` / `pet_state` 两张主数据表。
 * v1（12-22 版）另有 `chat_message` / `memory` 两张表：升级时把旧聊天记录导出到 files/chat/history.json，
 * 再把 focus_session 重建为无 intent 的新表、删掉旧表；主数据不丢。
 */
@Database(
    entities = [FocusSessionEntity::class, PetStateEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun petStateDao(): PetStateDao

    companion object {
        @Volatile
        private var instance: AppDatabase? = null

        /**
         * v1 → v2 迁移：
         *  1) 旧 `chat_message` → files/chat/history.json（最近 200 条；失败不影响迁移与启动）；
         *  2) `focus_session` 重建（去掉 intent 列），保留全部记录；
         *  3) 删除 `chat_message` / `memory`；`pet_state` 不动。
         */
        fun migration1To2(chatFile: File): Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1) 旧聊天记录 → 本机文件（需求 N4：聊天记录不入库）
                runCatching {
                    val hasChat = db.query(
                        "SELECT name FROM sqlite_master WHERE type='table' AND name='chat_message'"
                    ).use { it.moveToFirst() }
                    if (hasChat) {
                        val msgs = mutableListOf<ChatMessage>()
                        db.query("SELECT role, text, ts FROM chat_message ORDER BY ts ASC, id ASC").use { c ->
                            while (c.moveToNext()) {
                                val role = c.getString(0)
                                val text = c.getString(1)
                                val ts = c.getLong(2)
                                if ((role == "user" || role == "assistant") && text.isNotBlank()) {
                                    msgs.add(ChatMessage(id = msgs.size + 1L, role = role, text = text, ts = ts))
                                }
                            }
                        }
                        val trimmed = ChatStoreCodec.trim(msgs)
                        if (trimmed.isNotEmpty()) {
                            ChatHistoryFiles.write(chatFile, trimmed, System.currentTimeMillis())
                        }
                    }
                }

                // 2) focus_session 去掉 intent 列（保留记录）
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `focus_session_new` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`kind` TEXT NOT NULL, `plannedMin` INTEGER NOT NULL, `startAt` INTEGER NOT NULL, " +
                        "`endAt` INTEGER, `result` TEXT, `expGain` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO `focus_session_new` (`id`, `kind`, `plannedMin`, `startAt`, `endAt`, `result`, `expGain`, `createdAt`) " +
                        "SELECT `id`, `kind`, `plannedMin`, `startAt`, `endAt`, `result`, `expGain`, `createdAt` FROM `focus_session`"
                )
                db.execSQL("DROP TABLE `focus_session`")
                db.execSQL("ALTER TABLE `focus_session_new` RENAME TO `focus_session`")

                // 3) 删旧聊天 / 记忆表
                db.execSQL("DROP TABLE IF EXISTS `chat_message`")
                db.execSQL("DROP TABLE IF EXISTS `memory`")
            }
        }

        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "focuspet.db")
                .addMigrations(migration1To2(File(File(context.applicationContext.filesDir, "chat"), "history.json")))
                .fallbackToDestructiveMigration()
                .build()
                .also { instance = it }
        }
    }
}
