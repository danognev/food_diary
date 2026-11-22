package com.fooddiary.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * Переход базы 1→4 на файле, где уже лежат данные: ровно то, что происходит на
 * телефоне при первом запуске после обновления (v1→v2 фото, v2→v3 поля своих
 * эмоций, v3→v4 закрытый набор эмоций).
 *
 * TDD-история: тест начинался красным — на старой базе `entryPhotoDao()` падало
 * с `no such table: entry_photos`. Краснота и была доказательством, что тест
 * читает настоящую схему v1, а не выдуманную.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MigrationV1ToV2Test {

    @Test
    fun `v1 database gains the photo table and keeps old entries`() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("fd-v1-", ".db")
        file.delete() // Room сам создаст файл, но по нашему пути.
        try {
            LegacyV1Db.populate(file)

            val migrated = AppDb.openMigratedV1(context, file)
            try {
                // Схема доехала до текущей (v1→v2→v3→v4)…
                assertEquals(4, AppDb.schemaVersion(migrated))
                // …старая запись цела, а из её эмоций убраны названия, которых нет
                // в закрытом наборе: и снятый с набора пресет, и своя эмоция.
                val kept = migrated.entryDao().flowEntriesOn(LegacyV1Db.LEGACY_DAY).first()
                assertEquals(listOf(LegacyV1Db.LEGACY_NOTE), kept.map { it.entry.note })
                assertEquals(listOf(LegacyV1Db.KEPT_EMOTION), kept.map { it.entry.emotions.trim() })
                assertEquals(emptyList<Any>(), kept.flatMap { it.photos })
                // …своих эмоций больше нет: таблица очищена переходом 3→4.
                assertEquals(emptyList<Any>(), migrated.customEmotionDao().all())
                // …и фото теперь сохраняется — на старой схеме это падало бы
                // на отсутствующей таблице.
                val photos = InMemoryPhotoStore()
                val repo = Repository(migrated, photos)
                val id = repo.saveEntry(
                    SavedEntry(
                        dateEpochDay = LegacyV1Db.NEXT_DAY,
                        timeSeconds = 4800,
                        hungerBefore = 3,
                        satietyAfter = 8,
                        emotions = listOf("радость"),
                        note = "после обновления",
                        foods = emptyList(),
                        photos = listOf(PhotoDraft(bytes = byteArrayOf(1, 2, 3))),
                    ),
                )
                val reloaded = repo.entryWithFoods(id)!!
                assertEquals(1, reloaded.photos.size)
                assertEquals(
                    byteArrayOf(1, 2, 3).toList(),
                    repo.photoFile(id, reloaded.photos[0].fileName)?.readBytes()?.toList(),
                )
            } finally {
                migrated.close()
            }
        } finally {
            file.delete()
        }
    }
}
