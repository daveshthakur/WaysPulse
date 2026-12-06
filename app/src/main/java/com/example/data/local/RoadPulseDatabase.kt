package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CachedRouteEntity::class,
        LocalSavedPlaceEntity::class,
        LocalRecentSearchEntity::class,
        CachedSpeedCameraEntity::class,
        LocalCommunityReportEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class RoadPulseDatabase : RoomDatabase() {
    abstract fun roadPulseDao(): RoadPulseDao

    companion object {
        @Volatile
        private var INSTANCE: RoadPulseDatabase? = null

        fun getInstance(context: Context): RoadPulseDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RoadPulseDatabase::class.java,
                    "roadpulse_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
