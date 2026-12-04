package com.fooddiary.app.data

import android.graphics.Bitmap
import androidx.room.withTransaction
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Черновик одной строки «съедено» (название + свободное текстовое количество). */
data class FoodDraft(
    val name: String,
    val quantity: String,
)

/** Черновик одного фото: id уже сохранённого файла либо свежие байты из пикера. */
data class PhotoDraft(
    val existingId: String? = null,
    val bytes: ByteArray? = null,
    /** id, под которым записать [bytes] (id черновика); null — новый UUID. */
    val bytesId: String? = null,
) {
    val isNew: Boolean get() = existingId == null

    // data-класс с ByteArray ломает равенство в тестах и StateFlow — фиксируем вручную.
    override fun equals(other: Any?): Boolean =
        other is PhotoDraft && other.existingId == existingId &&
            other.bytesId == bytesId && other.bytes.contentEquals(bytes)

    override fun hashCode(): Int =
        31 * (31 * (existingId?.hashCode() ?: 0) + (bytesId?.hashCode() ?: 0)) +
            (bytes?.contentHashCode() ?: 0)
}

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
    val photos: List<PhotoDraft> = emptyList(),
)

sealed class AddCustomEmotionResult {
    /** Пустая строка — чип не сохраняется. */
    data object Blank : AddCustomEmotionResult()

    /** Эмоция уже существует (без учёта регистра) — игнорируем. */
    data object Duplicate : AddCustomEmotionResult()

    data class Added(val label: String) : AddCustomEmotionResult()
}

/**
 * Черновик своей эмоции для диалога: название, необязательный эмодзи и цвет.
 * [colorArgb] = 0L — «цвет по теме» (детерминированный из EmotionPalette).
 */
data class EmotionDraft(
    val label: String,
    val emoji: String = "",
    val colorArgb: Long = 0L,
)

class Repository(private val db: AppDb, private val photos: PhotoStore) {

    private val entryDao get() = db.entryDao()
    private val mutatorDao get() = db.entryMutatorDao()
    private val foodDao get() = db.foodItemDao()
    private val photoDao get() = db.entryPhotoDao()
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
        // Для новой записи id неизвестен до вставки, а байты уже просятся на диск:
        // временные снимки уходят в отдельный каталог и переезжают после вставки.
        val stagingEntry = if (data.id > 0L) data.id else PhotoStore.TEMP_ENTRY
        // Набор эмоций закрыт: черновик мог прийти из записи, открытой до миграции,
        // поэтому название вне набора отбрасываем прямо здесь.
        val emotions = pruneEmotionLabels(data.emotions).joinToString(", ")
        var id = 0L
        val keptFiles = mutableListOf<String>()
        db.withTransaction {
            id = if (data.id > 0L) {
            mutatorDao.insertOrUpdate(
                MealEntry(
                    id = data.id,
                    dateEpochDay = data.dateEpochDay,
                    timeSeconds = data.timeSeconds,
                    hungerBefore = data.hungerBefore.coerceIn(MIN_SCALE, MAX_SCALE),
                    satietyAfter = data.satietyAfter.coerceIn(MIN_SCALE, MAX_SCALE),
                    emotions = emotions,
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
                    emotions = emotions,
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

        // Фото: строки пересобираем целиком. Новый кадр ложится на диск под id
        // черновика, а сохранённый снимок правки не трогает — он остаётся под
        // своим id, иначе повторное сохранение той же записи (автосохранение)
        // сохранилось бы на ссылки в уже удалённые файлы.
        if (stagingEntry != PhotoStore.TEMP_ENTRY) {
            photoDao.deleteByEntry(id)
        } else {
            // Черновик мог сохраняться повторно: старый временный каталог под корень,
            // иначе retain оставил бы его файлы сиротами.
            withContext(Dispatchers.IO) { photos.dropStaged() }
        }
        val photoRows = data.photos.mapNotNull { draft ->
            val name = when {
                draft.bytes != null -> photos.persist(stagingEntry, draft.bytes, draft.bytesId)
                draft.existingId != null && photos.exists(stagingEntry, draft.existingId) -> draft.existingId
                else -> null
            }
            name?.let { EntryPhoto(entryId = stagingEntry, sortOrder = 0, fileName = it) }
        }.mapIndexed { index, row -> row.copy(sortOrder = index) }
        if (photoRows.isNotEmpty()) photoDao.insertAll(photoRows)
        // Новая запись: временные строки и файлы переезжают на её id в этой же
        // транзакции — так строка не может остаться без файла.
        if (stagingEntry == PhotoStore.TEMP_ENTRY) photos.adoptStaged(id, photoDao)

        keptFiles += photoRows.map { it.fileName }
        }
        // Всё, что осталось на диске, но не попало в итоговый список записи, — мусор.
        withContext(Dispatchers.IO) {
            photos.retain(id, keptFiles.toSet())
            photos.dropStaged()   // черновик закрыт: временные снимки больше не нужны
        }
        return id
    }

    /** Файл фото записи (для показа в UI и вставки в PDF); null — файл потерян. */
    fun photoFile(entryId: Long, photoId: String): File? = photos.fileOf(entryId, photoId)

    /**
     * Снимок для PDF — в нативном размере, без уменьшения и без пересчёта:
     * в листе кадр рисуется целиком и крупно, так что любой ресемплинг был бы
     * тем самым «сжатием», из-за которого фотографии и ругают. Android пишет
     * растр в PDF без потерь (Flate), так что разрешение на выходе = разрешение
     * файла; платим за это размером документа.
     *
     * Ориентация по EXIF применена здесь же: байты-то лежат как с камеры.
     * null — файла нет или он не декодировался.
     *
     * Синхронный ввод-вывод и Bitmap: вызывать на IO-диспетчере.
     */
    fun pdfPhotoBitmap(entryId: Long, photoId: String): Bitmap? {
        val file = photos.fileOf(entryId, photoId) ?: return null
        return runCatching {
            PhotoImport.decodeOriginal(file.readBytes())
        }.getOrNull()
    }

    /**
     * Удаляет запись вместе со снимками: строки — в транзакции, файлы — сразу после,
     * когда запись гарантированно исчезла из БД.
     */
    suspend fun deleteEntry(id: Long) {
        db.withTransaction {
            photoDao.deleteByEntry(id)
            foodDao.deleteByEntry(id)
            entryDao.deleteById(id)
        }
        withContext(Dispatchers.IO) { photos.deleteAll(id) }
    }

    // ---------- Эмоции ----------

    fun customEmotionLabels(): Flow<List<String>> = emotionDao.flowLabels()

    /** Свои эмоции целиком — с эмодзи, цветом и порядком. */
    fun customEmotions(): Flow<List<CustomEmotion>> = emotionDao.flowAll()

    /**
     * Добавляет свою эмоцию. Набор эмоций закрыт («Цветок эмоций»), поэтому
     * наружу метод не используется — оставлен только для тестов миграции,
     * которые проверяют, что такие строки уходят из базы.
     */
    suspend fun addCustomEmotion(
        raw: String,
        emoji: String = "",
        colorArgb: Long = 0L,
    ): AddCustomEmotionResult = addCustomEmotion(EmotionDraft(raw, emoji, colorArgb))

    suspend fun addCustomEmotion(draft: EmotionDraft): AddCustomEmotionResult {
        val label = draft.label.trim()
        if (label.isEmpty()) return AddCustomEmotionResult.Blank
        if (emotionDao.countByLabelIgnoreCase(label) > 0) return AddCustomEmotionResult.Duplicate
        val nextOrder = (emotionDao.maxSortOrder() ?: 0) + 1
        emotionDao.insert(
            CustomEmotion(
                label = label,
                emoji = draft.emoji.trim(),
                colorArgb = draft.colorArgb,
                sortOrder = nextOrder,
            ),
        )
        return AddCustomEmotionResult.Added(label)
    }

    /**
     * Правка своей эмоции: название, эмодзи, цвет. Порядок не трогаем.
     * Повтор названия другой эмоции (без учёта регистра) — [AddCustomEmotionResult.Duplicate].
     */
    suspend fun updateCustomEmotion(id: Long, draft: EmotionDraft): AddCustomEmotionResult {
        val label = draft.label.trim()
        if (label.isEmpty()) return AddCustomEmotionResult.Blank
        if (emotionDao.countOtherByLabelIgnoreCase(label, id) > 0) return AddCustomEmotionResult.Duplicate
        val existing = emotionDao.all().firstOrNull { it.id == id } ?: return AddCustomEmotionResult.Blank
        emotionDao.upsert(
            existing.copy(
                label = label,
                emoji = draft.emoji.trim(),
                colorArgb = draft.colorArgb,
            ),
        )
        return AddCustomEmotionResult.Added(label)
    }

    /**
     * Новый порядок карточек: [orderedIds] — id эмоций в желаемом порядке.
     * Файлы записей не трогаем: в сохранённых заметках эмоции живут как текст.
     */
    suspend fun reorderCustomEmotions(orderedIds: List<Long>) {
        val current = emotionDao.all().associateBy { it.id }
        val rows = orderedIds.mapNotNull { id -> current[id] }
            .mapIndexed { index, row -> row.copy(sortOrder = index) }
        if (rows.isNotEmpty()) emotionDao.upsertAll(rows)
    }

    /** Сдвиг карточки на одну позицию; за границами списка — без действия. */
    suspend fun moveCustomEmotion(id: Long, delta: Int) {
        val rows = emotionDao.all().toMutableList()
        val from = rows.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, rows.lastIndex)
        if (to == from) return
        val moved = rows.removeAt(from)
        rows.add(to, moved)
        reorderCustomEmotions(rows.map { it.id })
    }

    /**
     * Эмоции записей переживают свои эмоции, поэтому при удалении название
     * остаётся в тексте заметки — мы его не вычищаем.
     */
    suspend fun deleteCustomEmotion(id: Long) {
        emotionDao.deleteById(id)
    }

    companion object {
        const val MIN_SCALE = 1
        const val MAX_SCALE = 10
    }
}
