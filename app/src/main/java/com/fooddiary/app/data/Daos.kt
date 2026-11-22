package com.fooddiary.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface EntryDao {

    @Transaction
    @Query(
        "SELECT * FROM meal_entries WHERE dateEpochDay = :epochDay " +
            "ORDER BY timeSeconds ASC, id ASC",
    )
    fun flowEntriesOn(epochDay: Int): Flow<List<EntryWithFoods>>

    @Transaction
    @Query(
        "SELECT * FROM meal_entries WHERE dateEpochDay BETWEEN :fromEpochDay AND :toEpochDay " +
            "ORDER BY dateEpochDay ASC, timeSeconds ASC, id ASC",
    )
    fun flowEntriesBetween(fromEpochDay: Int, toEpochDay: Int): Flow<List<EntryWithFoods>>

    @Query("DELETE FROM meal_entries WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT DISTINCT dateEpochDay FROM meal_entries WHERE dateEpochDay IN (:days)")
    fun flowDaysWithEntries(days: List<Int>): Flow<List<Int>>

    @Query("SELECT * FROM meal_entries WHERE id = :id ORDER BY id LIMIT 1")
    suspend fun getById(id: Long): EntryWithFoods?
}

@Dao
interface EntryMutatorDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(entry: MealEntry): Long

    /**
     * Эмоции всех записей — нужны миграции набора эмоций, чтобы вычистить
     * названия, которых в новом наборе нет (свои эмоции).
     */
    @Query("SELECT id, emotions FROM meal_entries")
    suspend fun allEmotionStrings(): List<EntryEmotions>

    @Upsert
    suspend fun upsertEmotions(entries: List<MealEntry>)
}

/** Пара «id записи — её строка эмоций» для [EntryMutatorDao.allEmotionStrings]. */
data class EntryEmotions(val id: Long, val emotions: String)

@Dao
interface FoodItemDao {

    @Insert
    suspend fun insertAll(items: List<FoodItem>)

    @Query("DELETE FROM food_items WHERE entryId = :entryId")
    suspend fun deleteByEntry(entryId: Long)
}

@Dao
interface EntryPhotoDao {

    @Insert
    suspend fun insertAll(photos: List<EntryPhoto>)

    @Query("DELETE FROM entry_photos WHERE entryId = :entryId")
    suspend fun deleteByEntry(entryId: Long)

    @Query("SELECT * FROM entry_photos WHERE entryId = :entryId ORDER BY sortOrder")
    suspend fun byEntry(entryId: Long): List<EntryPhoto>

    /** Переезд временных снимков на реальную запись (см. [PhotoStore.adoptStaged]). */
    @Query("UPDATE entry_photos SET entryId = :to WHERE entryId = :from")
    suspend fun reassignEntryId(from: Long, to: Long)
}

@Dao
interface CustomEmotionDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(emotion: CustomEmotion): Long

    @Upsert
    suspend fun upsert(emotion: CustomEmotion)

    @Upsert
    suspend fun upsertAll(emotions: List<CustomEmotion>)

    @Query("SELECT label FROM custom_emotions ORDER BY sortOrder ASC, id ASC")
    fun flowLabels(): Flow<List<String>>

    @Query("SELECT * FROM custom_emotions ORDER BY sortOrder ASC, id ASC")
    fun flowAll(): Flow<List<CustomEmotion>>

    @Query("SELECT * FROM custom_emotions ORDER BY sortOrder ASC, id ASC")
    suspend fun all(): List<CustomEmotion>

    @Query("SELECT MAX(sortOrder) FROM custom_emotions")
    suspend fun maxSortOrder(): Int?

    @Query("SELECT COUNT(*) FROM custom_emotions WHERE lower(label) = lower(:label)")
    suspend fun countByLabelIgnoreCase(label: String): Int

    /** То же, но не считает саму редактируемую запись. */
    @Query(
        "SELECT COUNT(*) FROM custom_emotions " +
            "WHERE lower(label) = lower(:label) AND id <> :selfId",
    )
    suspend fun countOtherByLabelIgnoreCase(label: String, selfId: Long): Int

    @Query("DELETE FROM custom_emotions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
