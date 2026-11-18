package com.pawar47.scanly.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        DocumentEntity::class,
        PageEntity::class,
        FolderEntity::class,
        SignatureEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ScanlyDatabase : RoomDatabase() {

    abstract fun documentDao(): DocumentDao
    abstract fun pageDao(): PageDao
    abstract fun folderDao(): FolderDao
    abstract fun signatureDao(): SignatureDao

    companion object {
        private const val NAME = "scanly.db"

        fun build(context: Context): ScanlyDatabase = Room.databaseBuilder(
            context.applicationContext,
            ScanlyDatabase::class.java,
            NAME,
        ).build()
    }
}
