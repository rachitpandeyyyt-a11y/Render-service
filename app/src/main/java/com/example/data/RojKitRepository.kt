package com.example.data

import kotlinx.coroutines.flow.Flow
import java.util.Calendar

class RojKitRepository(private val db: RojKitDatabase) {
    private val favDao = db.favoriteToolDao()
    private val calcDao = db.calcHistoryDao()
    private val prodDao = db.productivityDao()
    private val timeDao = db.timeDao()
    private val healthDao = db.healthDao()
    private val secDao = db.securityDao()
    private val qrDao = db.qrHistoryDao()

    fun startOfTodayMillis(): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    // Favorites
    val favoriteIds: Flow<List<String>> = favDao.getFavoriteIds()
    suspend fun toggleFavorite(toolId: String, currentlyFavorite: Boolean) {
        if (currentlyFavorite) favDao.removeFavorite(toolId)
        else favDao.addFavorite(FavoriteToolEntity(toolId))
    }

    // Calculator
    val calcHistory: Flow<List<CalcHistoryEntity>> = calcDao.getHistory()
    suspend fun addCalcHistory(expression: String, result: String) {
        calcDao.insert(CalcHistoryEntity(expression = expression, result = result))
    }
    suspend fun clearCalcHistory() = calcDao.clearAll()

    // Productivity
    val notes: Flow<List<NoteEntity>> = prodDao.getNotes()
    suspend fun saveNote(note: NoteEntity) = prodDao.upsertNote(note)
    suspend fun deleteNote(id: Int) = prodDao.deleteNote(id)

    val todos: Flow<List<TodoEntity>> = prodDao.getTodos()
    suspend fun saveTodo(todo: TodoEntity) = prodDao.upsertTodo(todo)
    suspend fun updateTodo(todo: TodoEntity) = prodDao.updateTodo(todo)
    suspend fun deleteTodo(id: Int) = prodDao.deleteTodo(id)

    val plannerItems: Flow<List<PlannerItemEntity>> = prodDao.getPlannerItems()
    suspend fun addPlannerItem(item: PlannerItemEntity) = prodDao.insertPlannerItem(item)
    suspend fun updatePlannerItem(item: PlannerItemEntity) = prodDao.updatePlannerItem(item)
    suspend fun deletePlannerItem(id: Int) = prodDao.deletePlannerItem(id)

    // Time
    val alarms: Flow<List<AlarmEntity>> = timeDao.getAlarms()
    suspend fun addAlarm(alarm: AlarmEntity) = timeDao.insertAlarm(alarm)
    suspend fun updateAlarm(alarm: AlarmEntity) = timeDao.updateAlarm(alarm)
    suspend fun deleteAlarm(id: Int) = timeDao.deleteAlarm(id)

    // Health
    fun todayWater(): Flow<List<WaterLogEntity>> = healthDao.getTodayWater(startOfTodayMillis())
    suspend fun addWater(ml: Int) = healthDao.addWater(WaterLogEntity(amountMl = ml))
    suspend fun resetWater() = healthDao.resetTodayWater(startOfTodayMillis())

    fun todayCalories(): Flow<List<CalorieLogEntity>> = healthDao.getTodayCalories(startOfTodayMillis())
    suspend fun addCalorie(name: String, kcal: Int, meal: String) =
        healthDao.addCalorie(CalorieLogEntity(foodName = name, calories = kcal, mealType = meal))
    suspend fun deleteCalorie(id: Int) = healthDao.deleteCalorie(id)

    // Security
    val vaultItems: Flow<List<VaultItemEntity>> = secDao.getVaultItems()
    suspend fun addVaultItem(item: VaultItemEntity) = secDao.insertVaultItem(item)
    suspend fun deleteVaultItem(id: Int) = secDao.deleteVaultItem(id)

    val secureNotes: Flow<List<SecureNoteEntity>> = secDao.getSecureNotes()
    suspend fun addSecureNote(note: SecureNoteEntity) = secDao.insertSecureNote(note)
    suspend fun deleteSecureNote(id: Int) = secDao.deleteSecureNote(id)

    // QR History
    val qrHistory: Flow<List<QrHistoryEntity>> = qrDao.getHistory()
    suspend fun addQrHistory(payload: String, type: String) =
        qrDao.insert(QrHistoryEntity(payload = payload, type = type))
    suspend fun deleteQrHistory(id: Int) = qrDao.delete(id)
}
