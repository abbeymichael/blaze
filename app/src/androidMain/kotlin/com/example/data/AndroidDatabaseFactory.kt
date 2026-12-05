package com.example.data

import android.content.Context
import androidx.room.Room

object AndroidDatabaseProvider {
    @Volatile
    private var INSTANCE: AppDatabase? = null

    fun getInstance(context: Context): AppDatabase {
        return INSTANCE ?: synchronized(this) {
            INSTANCE ?: run {
                val appContext = context.applicationContext
                val dbFile = appContext.getDatabasePath("matchlock_db")
                val builder = Room.databaseBuilder<AppDatabase>(
                    context = appContext,
                    name = dbFile.absolutePath
                )
                getRoomDatabase(builder).also { INSTANCE = it }
            }
        }
    }
}
