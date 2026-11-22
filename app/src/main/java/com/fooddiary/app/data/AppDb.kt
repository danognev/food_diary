package com.fooddiary.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SimpleSQLiteQuery
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File

@Database(
    entities = [MealEntry::class, FoodItem::class, CustomEmotion::class, EntryPhoto::class],
    // 2 — добавлены фото заметок (таблица entry_photos).
    // 3 — у своих эмоций появились эмодзи, цвет и порядок карточек.
    // 4 — свои эмоции упразднены: набор закрыт («Цветок эмоций»), у записей
    //     вычищаются названия, которых в новом наборе нет (V3_TO_V4).
    // Схемы v1 на диске нет (проект жил с exportSchema=false), поэтому
    // autoMigrations не работает; переход описан вручную в V1_TO_V2.
    version = 4,
    exportSchema = false,
)
abstract class AppDb : RoomDatabase() {
    abstract fun entryDao(): EntryDao
    abstract fun entryMutatorDao(): EntryMutatorDao
    abstract fun foodItemDao(): FoodItemDao
    abstract fun entryPhotoDao(): EntryPhotoDao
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
                ).addMigrations(V1_TO_V2, V2_TO_V3, V3_TO_V4).build().also { instance = it }
            }

        /** В-memory экземпляр для unit-тестов. */
        fun inMemory(context: Context): AppDb =
            Room.inMemoryDatabaseBuilder(context, AppDb::class.java).build()

        /**
         * Открывает боевой [AppDb] поверх файла, записанного схемой v1, — ровно тот
         * путь, который проходит телефон при первом запуске после обновления.
         * Миграция та же, что в [get].
         *
         * Нужен тесту [MigrationV1ToV2Test]; боевой путь — [get].
         */
        fun openMigratedV1(context: Context, file: File): AppDb =
            Room.databaseBuilder(context.applicationContext, AppDb::class.java, file.absolutePath)
                .addMigrations(V1_TO_V2, V2_TO_V3, V3_TO_V4)
                .allowMainThreadQueries()
                .build()

        /** Версия схемы, до которой реально дошла база. */
        fun schemaVersion(db: AppDb): Int = db.openHelper.readableDatabase.version

        /**
         * Переход 1→2: только новая таблица фотографий, старые данные не трогаем.
         * Индекс повторяет то, что задаёт @Index("entryId") у EntryPhoto.
         *
         * SQL вынесен в [createPhotoTables], чтобы его звали и боевая миграция,
         * и тест перехода.
         */
        private val V1_TO_V2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) = createPhotoTables(db)
        }

        /**
         * Переход 2→3: у `custom_emotions` добавлены emoji, colorArgb, sortOrder.
         * Существующие строки получают пустой emoji, «цвет по теме» (0) и порядок
         * по id — так список сохраняет привычный вид до первой ручной перестановки.
         */
        private val V2_TO_V3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) = alterCustomEmotions(db)
        }

        /**
         * Переход 3→4: набор эмоций закрыт («Цветок эмоций»), своих эмоций больше
         * нет. Таблицу своих эмоций чистим, а из записей убираем названия, которых
         * в новом наборе нет, — иначе в строке дня висели бы «стресс» и «усталость»
         * без карточки.
         *
         * Строки читаются и переписываются целиком (схему таблицы не трогаем), поэтому
         * список известных названий приходится держать на стороне Kotlin — SQL его
         * не знает. [pruneEmotionLabels] берёт набор из того же места, что и интерфейс.
         */
        private val V3_TO_V4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("DELETE FROM `custom_emotions`")
                val rows = mutableListOf<Pair<Long, String>>()
                db.query(
                    SimpleSQLiteQuery("SELECT `id`, `emotions` FROM `meal_entries`"),
                ).use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow("id")
                    val emoIdx = cursor.getColumnIndexOrThrow("emotions")
                    while (cursor.moveToNext()) {
                        rows += cursor.getLong(idIdx) to (cursor.getString(emoIdx) ?: "")
                    }
                }
                rows.forEach { (id, raw) ->
                    val kept = pruneEmotionLabels(raw.split(',')).joinToString(", ")
                    if (kept != raw) {
                        db.execSQL(
                            "UPDATE `meal_entries` SET `emotions` = ? WHERE `id` = ?",
                            arrayOf(kept, id),
                        )
                    }
                }
            }
        }

        /** Тело перехода 2→3. */
        fun alterCustomEmotions(db: SupportSQLiteDatabase) {
            db.execSQL(
                "ALTER TABLE `custom_emotions` ADD COLUMN `emoji` TEXT NOT NULL DEFAULT ''",
            )
            db.execSQL(
                "ALTER TABLE `custom_emotions` ADD COLUMN `colorArgb` INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL(
                "ALTER TABLE `custom_emotions` ADD COLUMN `sortOrder` INTEGER NOT NULL DEFAULT 0",
            )
            db.execSQL("UPDATE `custom_emotions` SET `sortOrder` = `id`")
        }

        /** Тело перехода 1→2. */
        fun createPhotoTables(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `entry_photos` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`entryId` INTEGER NOT NULL, " +
                    "`sortOrder` INTEGER NOT NULL, " +
                    "`fileName` TEXT NOT NULL)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_entry_photos_entryId` " +
                    "ON `entry_photos` (`entryId`)",
            )
        }
    }
}
