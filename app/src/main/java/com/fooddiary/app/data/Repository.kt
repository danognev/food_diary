package com.fooddiary.app.data

import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** Черновик одной строки «съедено» (название + свободное текстовое количество). */
data class FoodDraft(
    val name: String,
    val quantity: String,
)

/** Всё, что нужно, чтобы сохранить приём пищи (новый id==0L — создание). */
data class SavedEntry(
    val id: Long = 0L,
    val dateEpochDay: Int,
    val timeSeconds: Int,
    val hungerBefore: Int,
    val satietyAfter: Int,
    val emotions: List<String>,
    val note: String,
    val foods: List<FoodDraft>,
)

sealed class AddCustomEmotionResult {
    /** Пустая строка — чип не сохраняется. */
    data object Blank : AddCustomEmotionResult()

    /** Эмоция уже существует (без учёта регистра) — игнорируем. */
    data object Duplicate : AddCustomEmotionResult()

    data class Added(val label: String) : AddCustomEmotionResult()
}

class Repository(private val db: AppDb) {

    private val entryDao get() = db.entryDao()
    private val mutatorDao get() = db.entryMutatorDao()
    private val foodDao get() = db.foodItemDao()
    private val emotionDao get() = db.customEmotionDao()

    // ---------- Чтение (наблюдение для UI) ----------

    fun entriesOn(epochDay: Int): Flow<List<EntryWithFoods>> = entryDao.flowEntriesOn(epochDay)

    fun entriesBetween(fromEpochDay: Int, toEpochDay: Int): Flow<List<EntryWithFoods>> =
        entryDao.flowEntriesBetween(fromEpochDay, toEpochDay)

    /** Метки для календаря: какие дни из [days] содержат записи. */
    fun daysWithEntries(days: List<Int>): Flow<List<Int>> = entryDao.flowDaysWithEntries(days)

    suspend fun entryWithFoods(id: Long): EntryWithFoods? = entryDao.getById(id)

    /** Однократный снимок диапазона — для экспорта в PDF. */
    suspend fun loadRange(fromEpochDay: Int, toEpochDay: Int): List<EntryWithFoods> {
        val from = minOf(fromEpochDay, toEpochDay)
        val to = maxOf(fromEpochDay, toEpochDay)
        return entryDao.flowEntriesBetween(from, to).first()
    }

    // ---------- Запись ----------

    /** Создает или обновляет запись вместе со списком съеденного. Возвращает id записи. */
    suspend fun saveEntry(data: SavedEntry): Long {
        var id = 0L
        db.withTransaction {
            id = if (data.id > 0L) {
            mutatorDao.insertOrUpdate(
                MealEntry(
                    id = data.id,
                    dateEpochDay = data.dateEpochDay,
                    timeSeconds = data.timeSeconds,
                    hungerBefore = data.hungerBefore.coerceIn(MIN_SCALE, MAX_SCALE),
                    satietyAfter = data.satietyAfter.coerceIn(MIN_SCALE, MAX_SCALE),
                    emotions = data.emotions.joinToString(", "),
                    note = data.note.trim(),
                ),
            )
        } else {
            mutatorDao.insertOrUpdate(
                MealEntry(
                    dateEpochDay = data.dateEpochDay,
                    timeSeconds = data.timeSeconds,
                    hungerBefore = data.hungerBefore.coerceIn(MIN_SCALE, MAX_SCALE),
                    satietyAfter = data.satietyAfter.coerceIn(MIN_SCALE, MAX_SCALE),
                    emotions = data.emotions.joinToString(", "),
                    note = data.note.trim(),
                ),
            )
        }

        foodDao.deleteByEntry(id)
        val cleaned = data.foods.mapNotNull { draft ->
            val name = draft.name.trim()
            if (name.isEmpty()) null
            else FoodItem(entryId = id, sortOrder = 0, name = name, quantity = draft.quantity.trim())
        }.mapIndexed { index, item -> item.copy(sortOrder = index) }
        if (cleaned.isNotEmpty()) foodDao.insertAll(cleaned)
        }
        return id
    }

    suspend fun deleteEntry(id: Long) = db.withTransaction {
        foodDao.deleteByEntry(id)
        entryDao.deleteById(id)
    }

    // ---------- Эмоции ----------

    fun customEmotionLabels(): Flow<List<String>> = emotionDao.flowLabels()

    suspend fun addCustomEmotion(raw: String): AddCustomEmotionResult {
        val label = raw.trim()
        if (label.isEmpty()) return AddCustomEmotionResult.Blank
        if (emotionDao.countByLabelIgnoreCase(label) > 0) return AddCustomEmotionResult.Duplicate
        emotionDao.insert(CustomEmotion(label = label))
        return AddCustomEmotionResult.Added(label)
    }

    suspend fun deleteCustomEmotion(id: Long) {
        emotionDao.deleteById(id)
    }

    companion object {
        const val MIN_SCALE = 1
        const val MAX_SCALE = 9
    }
}
