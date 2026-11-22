package com.fooddiary.app.data

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.time.LocalDate

/**
 * Слепок базы v1 — той, что лежала на устройстве до фото заметок.
 *
 * Нужен только тестам: [populate] пишет файл по-старому (три таблицы, version=1),
 * тест затем открывает его боевым [AppDb] с миграцией. Проверка уходит из
 * «верим описанию миграции» в «миграция прогнана на реальной базе v1».
 *
 * Схема v1 задана сырым SQL, а не Room-сущностями: тестовые цели собраны без
 * KAPT (процессор Room там выключен), так что сгенерированного `LegacyV1Db_Impl`
 * не существует. Заодно схема становится читаемым фактом теста, а не магией
 * процессора.
 */
object LegacyV1Db {

    /** Заметка legacy-записи. */
    const val LEGACY_NOTE = "запись из старой базы"

    /** Своя эмоция legacy-базы: на старой схеме у неё был только label. В закрытый набор не входит. */
    const val LEGACY_EMOTION = "эйфория"

    /** Пресет из старого набора: в новом его нет, поэтому из записей он уйдёт. */
    const val LEGACY_REMOVED_PRESET = "стресс"

    /** Название из нового набора — оно обязано пережить миграцию. */
    const val KEPT_EMOTION = "тревога"

    /** День legacy-записи: 2026-11-11 как epoch day, в днях от 1970-01-01. */
    val LEGACY_DAY: Int = LocalDate.of(2026, 11, 11).toEpochDay().toInt()

    /** Следующий день — туда тест пишет новую запись после миграции. */
    val NEXT_DAY: Int = LEGACY_DAY + 1

    /** Room-метаданные, без которых боевой AppDb откажется открывать базу. */
    private const val ROOM_METADATA = "room_master_table"

    /** Таблицы ровно те, что были до фото: записи, блюда, свои эмоции. */
    private val SCHEMA_V1 = listOf(
        "CREATE TABLE `meal_entries` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`dateEpochDay` INTEGER NOT NULL, " +
            "`timeSeconds` INTEGER NOT NULL, " +
            "`hungerBefore` INTEGER NOT NULL, " +
            "`satietyAfter` INTEGER NOT NULL, " +
            "`emotions` TEXT NOT NULL, " +
            "`note` TEXT NOT NULL)",
        "CREATE INDEX `index_meal_entries_dateEpochDay` ON `meal_entries` (`dateEpochDay`)",
        "CREATE TABLE `food_items` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`entryId` INTEGER NOT NULL, " +
            "`sortOrder` INTEGER NOT NULL, " +
            "`name` TEXT NOT NULL, " +
            "`quantity` TEXT NOT NULL)",
        "CREATE INDEX `index_food_items_entryId` ON `food_items` (`entryId`)",
        "CREATE TABLE `custom_emotions` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`label` TEXT NOT NULL)",
        "CREATE INDEX `index_custom_emotions_label` ON `custom_emotions` (`label`)",
        "CREATE TABLE `$ROOM_METADATA` (`id` INTEGER NOT NULL, `identity_hash` TEXT NOT NULL, " +
            "PRIMARY KEY(`id`))",
    )

    /** Хэш схемы v1 — то, что Room сверяет при открытии. */
    private const val IDENTITY_HASH = "fd-legacy-v1"

    /** Пишет базу схемой v1 (version=1) и одну запись — как было до фото. */
    fun populate(file: File, epochDay: Int = LEGACY_DAY) {
        val config = SupportSQLiteOpenHelper.Configuration.builder(
            ApplicationProvider.getApplicationContext<Context>(),
        )
            .name(file.absolutePath)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                    SCHEMA_V1.forEach { db.execSQL(it) }
                    db.execSQL(
                        "INSERT INTO `$ROOM_METADATA` (`id`, `identity_hash`) VALUES (1, ?)",
                        arrayOf(IDENTITY_HASH),
                    )
                }

                override fun onUpgrade(
                    db: androidx.sqlite.db.SupportSQLiteDatabase,
                    oldVersion: Int,
                    newVersion: Int,
                ) = Unit
            })
            .build()
        val helper = FrameworkSQLiteOpenHelperFactory().create(config)
        try {
            val db = helper.writableDatabase
            db.execSQL(
                "INSERT INTO `meal_entries` " +
                    "(`dateEpochDay`, `timeSeconds`, `hungerBefore`, `satietyAfter`, `emotions`, `note`) " +
                    "VALUES ($epochDay, 3600, 4, 7, '$KEPT_EMOTION, $LEGACY_REMOVED_PRESET, $LEGACY_EMOTION', ?)",
                arrayOf(LEGACY_NOTE),
            )
            db.execSQL(
                "INSERT INTO `custom_emotions` (`label`) VALUES (?)",
                arrayOf(LEGACY_EMOTION),
            )
            db.close()
        } finally {
            helper.close()
        }
    }
}
