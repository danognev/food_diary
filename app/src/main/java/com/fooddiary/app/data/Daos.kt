package com.fooddiary.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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
}

@Dao
interface FoodItemDao {

    @Insert
    suspend fun insertAll(items: List<FoodItem>)

    @Query("DELETE FROM food_items WHERE entryId = :entryId")
    suspend fun deleteByEntry(entryId: Long)
}

@Dao
interface CustomEmotionDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(emotion: CustomEmotion): Long

    @Query("SELECT label FROM custom_emotions ORDER BY id ASC")
    fun flowLabels(): Flow<List<String>>

    @Query("SELECT COUNT(*) FROM custom_emotions WHERE lower(label) = lower(:label)")
    suspend fun countByLabelIgnoreCase(label: String): Int

    @Query("DELETE FROM custom_emotions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
