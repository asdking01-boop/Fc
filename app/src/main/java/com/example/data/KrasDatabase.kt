package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ClubProfileEntity::class,
        PlayerCardEntity::class,
        MatchHistoryEntity::class,
        LeagueStandingEntity::class,
        SettingsEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class KrasDatabase : RoomDatabase() {
    abstract fun krasDao(): KrasDao

    companion object {
        @Volatile
        private var INSTANCE: KrasDatabase? = null

        fun getInstance(context: Context): KrasDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    KrasDatabase::class.java,
                    "kras_fc_database.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
