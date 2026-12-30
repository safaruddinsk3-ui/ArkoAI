package com.arko.assistant.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [TaskEntity::class, MemoryNoteEntity::class],
    version = 1,
    exportSchema = false
)
abstract class ArkoDatabase : RoomDatabase() {

    abstract fun taskDao(): TaskDao

    companion object {
        @Volatile
        private var instance: ArkoDatabase? = null

        fun getInstance(context: Context): ArkoDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ArkoDatabase::class.java,
                    "arko_assistant.db"
                ).build().also { instance = it }
            }
        }
    }
}
