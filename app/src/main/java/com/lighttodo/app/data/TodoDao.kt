package com.lighttodo.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/**
 * 待办表的读写。
 *
 * 所有方法都是同步的：对外接口（TodoRepository）本来就是同步语义——小组件渲染线程、
 * Activity 首帧都要立刻拿到快照。数据量是一个卡片几十条，单次查询在毫秒级。
 */
@Dao
interface TodoDao {

    @Query("SELECT * FROM todos WHERE listId = :listId ORDER BY id")
    fun itemsOf(listId: Int): List<TodoEntity>

    @Query("SELECT COALESCE(MAX(id), 0) FROM todos")
    fun maxTodoId(): Long

    @Query("SELECT value FROM meta WHERE name = 'next_todo_id'")
    fun nextTodoIdCounter(): Long?

    /** 写入「已发出的最大 id」；语义只增不减，见 TodoRepository.nextId()。 */
    @Query("INSERT OR REPLACE INTO meta(name, value) VALUES('next_todo_id', :value)")
    fun writeNextTodoIdCounter(value: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    fun upsert(items: List<TodoEntity>)

    @Query("DELETE FROM todos WHERE listId = :listId")
    fun clearList(listId: Int)

    /** 整列表替换：先清空再写入，事务保证别的线程不会读到「清空后、写入前」的空列表。 */
    @Transaction
    fun replaceList(listId: Int, items: List<TodoEntity>) {
        clearList(listId)
        if (items.isNotEmpty()) {
            upsert(items)
        }
    }
}
