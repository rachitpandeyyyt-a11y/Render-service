package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FavoriteToolEntity::class,
        CalcHistoryEntity::class,
        NoteEntity::class,
        TodoEntity::class,
        PlannerItemEntity::class,
        AlarmEntity::class,
        WaterLogEntity::class,
        CalorieLogEntity::class,
        VaultItemEntity::class,
        SecureNoteEntity::class,
        QrHistoryEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class RojKitDatabase : RoomDatabase() {
    abstract fun favoriteToolDao(): FavoriteToolDao
    abstract fun calcHistoryDao(): CalcHistoryDao
    abstract fun productivityDao(): ProductivityDao
    abstract fun timeDao(): TimeDao
    abstract fun healthDao(): HealthDao
    abstract fun securityDao(): SecurityDao
    abstract fun qrHistoryDao(): QrHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: RojKitDatabase? = null

        fun getInstance(context: Context): RojKitDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RojKitDatabase::class.java,
                    "rojkit_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also {
                    INSTANCE = it
                }
            }
        }
    }
}
