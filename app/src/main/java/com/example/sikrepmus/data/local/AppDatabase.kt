package com.example.sikrepmus.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.sikrepmus.data.local.dao.PlaylistDao
import com.example.sikrepmus.data.local.dao.SongDao
import com.example.sikrepmus.data.local.dao.FolderDao
import com.example.sikrepmus.data.local.entities.PlaylistEntity
import com.example.sikrepmus.data.local.entities.PlaylistSongCrossRef
import com.example.sikrepmus.data.local.entities.SongEntity
import com.example.sikrepmus.data.local.entities.FolderEntity

@Database(
    entities = [SongEntity::class, FolderEntity::class, PlaylistEntity::class, PlaylistSongCrossRef::class],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun folderDao(): FolderDao
    abstract fun playlistDao(): PlaylistDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "sikrepmus_db"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
