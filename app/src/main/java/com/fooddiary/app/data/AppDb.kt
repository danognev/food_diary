package com.fooddiary.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [MealEntry::class, FoodItem::class, CustomEmotion::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun entryMutatorDao(): EntryMutatorDao
    abstract fun foodItemDao(): FoodItemDao
    abstract fun customEmotionDao(): CustomEmotionDao

    companion object {
        private const val NAME = "food_diary.db"

        @Volatile
        private var instance: AppDb? = null

        fun get(context: Context): AppDb =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDb::class.java,
                    NAME,
                ).build().also { instance = it }
            }

        /** В-memory экземпляр для unit-тестов. */
        fun inMemory(context: Context): AppDb =
            Room.inMemoryDatabaseBuilder(context, AppDb::class.java).build()
    }
}
