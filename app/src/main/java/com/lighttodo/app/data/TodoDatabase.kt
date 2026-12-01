package com.lighttodo.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** 待办库（单一实例，进程内复用）。 */
@Database(entities = [TodoEntity::class, MetaEntity::class], version = 1, exportSchema = false)
abstract class TodoDatabase : RoomDatabase() {

    abstract fun todoDao(): TodoDao

    companion object {
        private const val NAME = "light_todo.db"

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
                    .build()
                    .also { instance = it }
            }
    }
}
