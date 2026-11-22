package com.fooddiary.app.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.LocalDate

/**
 * Приём пищи. [dateEpochDay] — день года как [LocalDate.toEpochDay];
 * [timeSeconds] — секунды от полуночи (локальное время устройства).
 * [hungerBefore]/[satietyAfter] — шкала строго 1..10.
 * [emotions] — список выбранных эмоций, разделитель «,».
 */
@Entity(tableName = "meal_entries", indices = [Index("dateEpochDay")])
data class MealEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateEpochDay: Int,
    val timeSeconds: Int,
    val hungerBefore: Int,
    val satietyAfter: Int,
    val emotions: String,
    val note: String,
)

/** Строка «съедено»: название + свободное текстовое количество. */
@Entity(tableName = "food_items", indices = [Index("entryId")])
data class FoodItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entryId: Long,
    val sortOrder: Int,
    val name: String,
    val quantity: String,
)

/** Пользовательская эмоция (помимо набора пресетов). Уникальность — по label без учёта регистра. */
// Уникальность без учёта регистра проверяется в репозитории (countByLower);
// индекс на само поле оставлен для лёгкости поиска.
/**
 * Пользовательская эмоция (помимо набора пресетов). Уникальность — по label без учёта регистра.
 *
 * [emoji] — символ рядом с названием эмоции; пустая строка — символ берётся из
 * набора (как у пресетов).
 * [colorArgb] — 0L означает «цвет по теме» (детерминированный из EmotionPalette), иначе
 * это ARGB, который всегда используется вместо темы.
 * [sortOrder] — положение карточки в списке своих эмоций; порядок пользовательский.
 */
// Уникальность без учёта регистра проверяется в репозитории (countByLower);
// индекс на само поле оставлен для лёгкости поиска.
@Entity(tableName = "custom_emotions", indices = [Index("label")])
data class CustomEmotion(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val label: String,
    val emoji: String = "",
    val colorArgb: Long = 0L,
    val sortOrder: Int = 0,
)


/** Фото заметки. [fileName] — имя файла в приватной папке записи (см. PhotoStore). */
@Entity(
    tableName = "entry_photos",
    indices = [Index("entryId")],
)
data class EntryPhoto(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val entryId: Long,
    val sortOrder: Int,
    val fileName: String,
)

/** Запись вместе со списком съеденного и фото заметки (для чтения). */
data class EntryWithFoods(
    @Embedded val entry: MealEntry,
    @Relation(
        parentColumn = "id",
        entityColumn = "entryId",
    )
    val foods: List<FoodItem>,
    @Relation(
        parentColumn = "id",
        entityColumn = "entryId",
    )
    val photos: List<EntryPhoto> = emptyList(),
)
