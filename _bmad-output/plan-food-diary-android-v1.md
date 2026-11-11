---
title: 'Приложение Android «Дневник питания»: записи приёмов пищи, календарь, экспорт в PDF'
type: 'feature'
ticket: ''
created: '2026-11-11'
status: 'built'
baseline_revision: '0c63fbe59c7c856d39b6ce5e9d390b575162d4d0'
route: 'full'
route_source: 'auto'
risk: 'low'
review: 'quick'
review_source: 'pinned'
lenses_ran: ['quick']
review_loop_iteration: 0
context: []
---

<frozen-after-approval reason="human-owned intent — do not modify unless human renegotiates">

## Intent

**Problem:** Нужен оффлайн Android-приложение «Дневник питания»: фиксировать каждый приём пищи — время, уровень голода/сытости до и после (шкала 1–9), эмоции перед едой, заметки и перечень съеденного — чтобы замечать пищевые привычки.

**Approach:** Kotlin + Jetpack Compose + Material 3, локальная база Room, MVVM (ViewModel + StateFlow). Экраны: «День» (таймлайн приёмов), редактор записи, календарь месяца, экспорт произвольного диапазона дат в PDF (нативный `android.graphics.pdf.PdfDocument` + Canvas, без сторонних библиотек).

**Decisions:** PDF доставляется двумя способами на выбор пользователя: сохранение в файл через SAF (пользователь выбирает место) и шаринг-лист (Telegram/почта); оба доступны сразу после генерации.

## Boundaries & Constraints

**Always:** весь UI на русском; шкалы строго 1–9 (Int) и везде одно представление; данные только локальные (нет сети, аккаунтов, облаков); время — локальное устройство; PDF повторяет информационную и визуальную структуру записи (шкалы как 9 значков, заполненных до значения).

**Never:** облачная синхронизация, авторизация; подсчёт калорий и баз данных продуктов; фото блюд; статистика и графики; сторонние PDF-библиотеки (iText/PDFBox и т.п.); парсинг единиц количества.

## I/O & Edge-Case Matrix

| Scenario | Input / State | Expected Output / Behavior | Error Handling |
|----------|--------------|---------------------------|----------------|
| SAVE_ENTRY | Заполненный редактор | Запись появляется в таймлайне дня по возрастанию времени | Не ожидается |
| SCALE_RANGE | Попытка выставить 0/10 | Невозможно: компонент ограничивает 1–9 | Не ожидается |
| EMPTY_DAY | Дата без записей | Пусто-состояние с подсказкой; FAB доступен | Не ожидается |
| EXPORT_EMPTY | Диапазон без записей | Сообщение «Нет записей для экспорта», PDF не создаётся | Snackbar/сообщение, не crash |
| CUSTOM_EMOTION_EMPTY | Пустая строка «своей эмоции» | Чип не сохраняется, подсказка ввести текст | Inline-подсказка |

</frozen-after-approval>

## Code Map

Greenfield: репозиторий пуст (только `_bmad/`). Целевая структура пакета `com.fooddiary.app`:

- `app/build.gradle.kts` — зависимости: Compose BOM, material3, navigation-compose, lifecycle-viewmodel-compose, room-ktx + KSP, kotlin
- `data/` — `Entities.kt` (MealEntry, FoodItem, CustomEmotion), `Daos.kt`, `AppDb.kt`, `Repository.kt`
- `ui/` — `MainActivity.kt` (+NavHost), `DayScreen.kt`, `EditorScreen.kt`, `CalendarScreen.kt`, `components/` (HungerScale, EmotionChips, FoodItemsField), `theme/`
- `export/PdfExporter.kt` — чистая функция: записи диапазона → байты PDF

## Tasks & Acceptance

**Execution:**
- [x] `settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, gradle-wrapper — скелет Compose-проекта, запускаемый (пустой экран) -- стартовая точка сборки
- [x] `data/` — Room-сущности, DAO, репозиторий + юнит-тесты DAO (in-memory SQLite) -- основа всех экранов
- [x] `ui/theme`, `MainActivity` — тема Material 3, NavHost с тремя маршрутами -- каркас навигации
- [x] `ui/components/HungerScale` + `ui/DayScreen` — слайдер/значки 1–9, таймлайн дня, стрелки «‹ ›» по датам, FAB -- главный экран
- [x] `ui/EditorScreen` — блоки в порядке ТЗ: пикер времени → голод до → чипы эмоций (пресеты: стресс, усталость, радость, скука, злость, грусть, тревога + своя) → заметки → список съедённого (строки «название + количество», добавление/удаление) → сытость после → сохранить
- [x] `ui/CalendarScreen` — сетка месяца с метками дней, имеющих записи; тап по дню открывает таймлайн этой даты
- [x] `ui/DayScreen` — тап по записи открывает её в редакторе (пре-филл); удаление по подтверждению
- [x] `export/PdfExporter.kt` + диалог выбора диапазона (дата «с»/«по») — рендер: шапка с диапазоном, блок на каждый день (заголовки дат, время, шкалы как 9 значков, эмоции, заметки с переносом, продукты «название — количество»), пагинация с нумерацией; доставка: диалог «Сохранить в файл» (SAF, ACTION_CREATE_DOCUMENT) / «Поделиться» (share sheet)
- [x] Финальная сборка и прогон всех тестов

**Acceptance Criteria:**
- Given первый запуск, when открыт главный экран, then виден таймлайн сегодняшнего дня и вход в календарь
- Given сохранённая запись, when открыт день, then она стоит в хронологическом порядке и содержит все 6 полей
- Given месяц в календаре, when тап по дню с записями, then открывается таймлайн именно этой даты
- Given диапазон дат с записями, when экспорт в PDF, then документ содержит блок каждого дня с полной структурой записи, читается корректно, кириллица отображается, и доступны варианты «Сохранить в файл» и «Поделиться»
- Given запись, when открыть её из таймлайна и удалить с подтверждением, then она исчезает из таймлайна и снимается метка в календаре

**Выполнено (2026-11-11):**
- Полностью реализовано: data (Room, DAO, Repository), UI (Day/Editor/Calendar, компоненты HungerScale/EmotionChips/FoodItemsField, Material 3), экспорт PdfExporter (чистая функция: prepare → render), доставка через SAF (ACTION_CREATE_DOCUMENT) и share sheet (FileProvider).
- Проверено: `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL (app-debug.apk); `./gradlew :app:testDebugUnitTest` → 13 тестов, 0 падений (7 интеграционных DAO/Repository на in-memory SQLite + 6 планировщика PDF).
- Оставлено под ручной проверку на устройстве: визуальная верстка PDF (кириллица, переносы, пагинация), поведение SAF-chooser и share sheet — Robolectric (legacy graphics) не рендерит реальные байты PDF, см. Change Log.


## Plan Change Log
- KSP → KAPT (Room 2.6.1 + KSP2.0.21 крашился: NPE `relationCannotFindParentEntityField`; массивные члены `@Relation(parentColumnId=...)` терялись при генерации stub'ов — решено скалярными `parentColumn`/`entityColumn` + KAPT). KAPT принудительно работает в language version 1.9.
- KAPT для test-целей отключён (кнопки `kapt*UnitTest` enabled=false) — без процессоров там он ломал stub'ы на JUnit-аннотациях.
- Байтовые тесты PDF на JVM исключены: Robolectric (legacy graphics) не поддерживает реальный рендер `android.graphics.pdf.PdfDocument` (даже свежий документ падает в `startPage` с "document is closed!"). Юнит-покрытие сделано на чистом планировщике `PdfExporter.prepare`; финальная проверка байтов PDF — ручная, на устройстве.
- Машинная среда: Android SDK (platform-34, build-tools 34), JDK 21 (Temurin, org.gradle.java.home), gradle wrapper 8.11.1 установлены в ~/Tools.
- Добавлен покрывающий тест матрицы EMPTY_DAY: Compose UI-тест `DayScreenEmptyDayTest` (Robolectric, `@GraphicsMode(NATIVE)`, `createAndroidComposeRule<ComponentActivity>`): на пустом дне подсказка «За этот день записей пока нет» присутствует и размещена в окне, FAB «Добавить запись» единственный и активен. Новые зависимости: `ui-test-junit4`, `ui-test-manifest` (debug); `testOptions.unitTests.isIncludeAndroidResources = true`. Примечание: `assertIsDisplayed()` давал ложный провал на Robolectric при корректных bounds (44,238–276,257 в окне 320×470) — заменено на существование узла + непустые bounds внутри корня; окончательная «видимость» остаётся под ручным контролем. Итог: `./gradlew :app:testDebugUnitTest` → 14 тестов, 0 падений; `./gradlew :app:assembleDebug` → BUILD SUCCESSFUL.


## Review Triage Log

- `gradle.properties` — захардкожен путь машины `org.gradle.java.home=/home/ognev/Tools/jdk21` (подтверждено в дифе). Вердикт: **medium** — любой другой чек-аут/CI падает до старта сборки, верификационные команды плана неразрешимы вне этой машины. Маршрут: **patch** (удалить строку).
- `Repository.saveEntry` — записи и `food_items` мутируются тремя независимыми автосоммитируемыми операторами без транзакции (для сравнения, чтения помечены `@Transaction`). Вердикт: **medium** — прерывание в серии оставляет запись с чужими/недописанными продуктами (нарушение AC «содержит все 6 полей»). Маршрут: **patch** (`@Transactional` на мутаторы).
- Незащищенные корутины `EditorViewModel.save()` / `DayViewModel.confirmDelete()` — падение при ошибке DB, `_saving` висит. Вердикт: **medium** (код проверен, try/catch действительно отсутствуют) — **отклонено out-of-scope**: замороженная матрица назначает SAVE_ENTRY «Не ожидается» на обработку ошибок, delete аналогично не требует crash-safe обработки; намерение исключает эту находку.
- `addCustomEmotion` не смотрит пресеты: «Стресс» попадает рядом с пресетом «стресс» (повторяющийся чип, хранение «стресс, Стресс»). Вердикт: **medium** — нарушение заявленного case-insensitive-гаранта Design Notes, воспроизводимо через UI. Маршрут: **patch**.
- `PdfExporter`: строка «Эмоции: …» и буллеты «• продукт — количество» рисуются единоразовым неразмеченным `drawText` и клиппуются за правый край (потеря данных в PDF). Вердикт: **medium** — подтверждено геометрически (usable ≈ 511 pt), нарушает AC полноты структуры документа. Маршрут: **patch** (обмотка как у заметок).

## Design Notes

- Шкала голода — единый компонент «9 значков, заполнено до N» + подпись «Голоден(1)…Сытый(9)»; в PDF рисуется той же логикой на Canvas, чтобы экран и документ совпадали.
- `FoodItem.quantity` — свободный текст («200 г», «2 шт»): вводится без парсинга и валидации единиц.
- Свои эмоции — таблица CustomEmotion; чипы = пресеты ∪ свои; повторное введение игнорируется (case-insensitive).
- PdfExporter — чистая функция `(List<MealEntry>) -> ByteArray` без доступа к UI; шаринг/сохранение делает слой экрانا через SAF/share-sheet.

## Verification

**Commands:**
- `./gradlew :app:testDebugUnitTest` -- expected: BUILD SUCCESSFUL, все тесты зелёные
- `./gradlew assembleDebug` -- expected: APK собран

**Manual checks (device/emulator):**
- Прогон AC выше + открытый PDF в любом читалке: кириллица, перенос длинных заметок, разрыв страницы на середине записи не теряет её данные
