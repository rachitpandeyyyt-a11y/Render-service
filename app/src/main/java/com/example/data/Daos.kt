package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FavoriteToolDao {
    @Query("SELECT toolId FROM favorite_tools ORDER BY addedAt DESC")
    fun getFavoriteIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun addFavorite(item: FavoriteToolEntity)

    @Query("DELETE FROM favorite_tools WHERE toolId = :toolId")
    suspend fun removeFavorite(toolId: String)
}

@Dao
interface CalcHistoryDao {
    @Query("SELECT * FROM calc_history ORDER BY timestamp DESC LIMIT 50")
    fun getHistory(): Flow<List<CalcHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: CalcHistoryEntity)

    @Query("DELETE FROM calc_history")
    suspend fun clearAll()
}

@Dao
interface ProductivityDao {
    @Query("SELECT * FROM notes ORDER BY updatedAt DESC")
    fun getNotes(): Flow<List<NoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertNote(note: NoteEntity)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteNote(id: Int)

    @Query("SELECT * FROM todos ORDER BY isDone ASC, priority DESC, createdAt DESC")
    fun getTodos(): Flow<List<TodoEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTodo(todo: TodoEntity)

    @Update
    suspend fun updateTodo(todo: TodoEntity)

    @Query("DELETE FROM todos WHERE id = :id")
    suspend fun deleteTodo(id: Int)

    @Query("SELECT * FROM planner_items ORDER BY slot ASC, id ASC")
    fun getPlannerItems(): Flow<List<PlannerItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlannerItem(item: PlannerItemEntity)

    @Update
    suspend fun updatePlannerItem(item: PlannerItemEntity)

    @Query("DELETE FROM planner_items WHERE id = :id")
    suspend fun deletePlannerItem(id: Int)
}

@Dao
interface TimeDao {
    @Query("SELECT * FROM alarms ORDER BY hour ASC, minute ASC")
    fun getAlarms(): Flow<List<AlarmEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAlarm(alarm: AlarmEntity)

    @Update
    suspend fun updateAlarm(alarm: AlarmEntity)

    @Query("DELETE FROM alarms WHERE id = :id")
    suspend fun deleteAlarm(id: Int)
}

@Dao
interface HealthDao {
    @Query("SELECT * FROM water_logs WHERE timestamp >= :startOfDay ORDER BY timestamp DESC")
    fun getTodayWater(startOfDay: Long): Flow<List<WaterLogEntity>>

    @Insert
    suspend fun addWater(log: WaterLogEntity)

    @Query("DELETE FROM water_logs WHERE timestamp >= :startOfDay")
    suspend fun resetTodayWater(startOfDay: Long)

    @Query("SELECT * FROM calorie_logs WHERE timestamp >= :startOfDay ORDER BY timestamp DESC")
    fun getTodayCalories(startOfDay: Long): Flow<List<CalorieLogEntity>>

    @Insert
    suspend fun addCalorie(log: CalorieLogEntity)

    @Query("DELETE FROM calorie_logs WHERE id = :id")
    suspend fun deleteCalorie(id: Int)
}

@Dao
interface SecurityDao {
    @Query("SELECT * FROM vault_items ORDER BY updatedAt DESC")
    fun getVaultItems(): Flow<List<VaultItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVaultItem(item: VaultItemEntity)

    @Query("DELETE FROM vault_items WHERE id = :id")
    suspend fun deleteVaultItem(id: Int)

    @Query("SELECT * FROM secure_notes ORDER BY updatedAt DESC")
    fun getSecureNotes(): Flow<List<SecureNoteEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSecureNote(note: SecureNoteEntity)

    @Query("DELETE FROM secure_notes WHERE id = :id")
    suspend fun deleteSecureNote(id: Int)
}

@Dao
interface QrHistoryDao {
    @Query("SELECT * FROM qr_history ORDER BY timestamp DESC LIMIT 40")
    fun getHistory(): Flow<List<QrHistoryEntity>>

    @Insert
    suspend fun insert(entry: QrHistoryEntity)

    @Query("DELETE FROM qr_history WHERE id = :id")
    suspend fun delete(id: Int)
}
