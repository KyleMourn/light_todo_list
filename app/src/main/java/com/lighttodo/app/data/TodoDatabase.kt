package com.lighttodo.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.JournalMode
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** 待办库（单一实例，进程内复用）。 */
@Database(entities = [TodoEntity::class, MetaEntity::class], version = 2, exportSchema = false)
abstract class TodoDatabase : RoomDatabase() {

    abstract fun todoDao(): TodoDao

    companion object {
        private const val NAME = "light_todo.db"

        /**
         * v1 → v2：提醒新增「送达方式」列（系统通知 / 流体云 / 两者都有）。
         * 老行 ADD COLUMN 后是 null，读出时按默认值「两者都有」补齐（见 TodoEntity.reminderOf），
         * 所以老提醒升级后行为不变，只是多出一个可选项。
         */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE todos ADD COLUMN reminderDelivery TEXT")
            }
        }

        @Volatile
        private var instance: TodoDatabase? = null

        /**
         * allowMainThreadQueries 是刻意的：对外接口保持同步（小组件渲染、Activity 首帧都要
         * 同步读），数据量是「一个卡片几十条」，单次查询毫秒级，比再包一层异步更可控。
         */
        fun get(context: Context): TodoDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    TodoDatabase::class.java,
                    NAME
                )
                    .allowMainThreadQueries()
                    /*
                     * 刻意不用默认的 WAL：真机上出现过数据只剩 -wal、主库还是空的（4 KB 空页），
                     * 一旦 WAL 头被写坏（设备实测到 walIndexReadHdr 里 SIGBUS 崩溃），
                     * SQLite 会静默丢弃整个 WAL，于是所有待办「消失」（2026-12-01 现场）。
                     * TRUNCATE 把每次提交直接写进主库，异常退出最多丢最后一次未提交的写，
                     * 不会出现「全部数据只在 WAL 里」的窗口。数据量只有几十行，多几次 fsync 无感。
                     */
                    .setJournalMode(JournalMode.TRUNCATE)
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
    }
}
