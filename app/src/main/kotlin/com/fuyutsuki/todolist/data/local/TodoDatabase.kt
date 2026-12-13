package com.fuyutsuki.todolist.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(entities = [TodoEntity::class], version = 2, exportSchema = false)
abstract class TodoDatabase : RoomDatabase() {
  abstract fun todoDao(): TodoDao

  companion object {
    val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE todos ADD COLUMN sync_id TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE todos ADD COLUMN deleted_at INTEGER")
        db.execSQL("ALTER TABLE todos ADD COLUMN dirty INTEGER NOT NULL DEFAULT 1")
        db.execSQL(
          "UPDATE todos SET sync_id = 'migrated-' || id || '-' || created_at || '-' || " +
            "lower(hex(randomblob(6))) WHERE sync_id = ''",
        )
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_todos_sync_id ON todos(sync_id)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_todos_deleted_at ON todos(deleted_at)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_todos_dirty ON todos(dirty)")
      }
    }

    @Volatile
    private var instance: TodoDatabase? = null

    fun getInstance(context: Context): TodoDatabase =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          TodoDatabase::class.java,
          "todos.db",
        ).addMigrations(MIGRATION_1_2).build().also { instance = it }
      }
  }
}
