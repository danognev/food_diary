# Food Diary

[Русский](README.md) | **English**

An offline food diary for Android. Every meal gets an entry: time, what you ate and how much, photos, hunger-before and satiety-after ratings on a 1–10 scale, emotion tags, and a free-text note. No account, no server, no internet — all data stays on the device.

**Ready-to-install APK (v1.1.0)** — on the [releases page](https://github.com/danognev/food_diary/releases); checksums in `release/SHA256SUMS.txt`, release notes in `release/CHANGELOG.md`.

## Screenshots

<table>
  <tr>
    <td><img src="screenshots/01-calendar.png" alt="Month calendar" width="320"><br>Calendar: days with entries marked with a dot</td>
    <td><img src="screenshots/02-day-entry-cards.png" alt="Day screen" width="320"><br>A day: meals as cards, in time order</td>
  </tr>
  <tr>
    <td><img src="screenshots/03-editor-emotions.png" alt="Editor: hunger scale and emotions" width="320"><br>Editor: hunger scale and emotion cards</td>
    <td><img src="screenshots/04-editor-food-photos.png" alt="Editor: food and photos" width="320"><br>Editor: dishes, an attached photo, and the "Thoughts before eating" note</td>
  </tr>
  <tr>
    <td><img src="screenshots/05-photo-viewer.png" alt="Full-screen photo viewer" width="320"><br>Full-screen photo viewer</td>
    <td><img src="screenshots/06-export-dialog.png" alt="Export dialog" width="320"><br>PDF ready: save the file or share it</td>
  </tr>
  <tr>
    <td><img src="screenshots/07-settings.png" alt="Settings" width="320"><br>Settings: theme and accent color</td>
    <td></td>
  </tr>
</table>

## Features

See [release/CHANGELOG.md](release/CHANGELOG.md) for what shipped in each version; release-ready APKs live in [release/](release/).

- **Meal entry** — time, dishes with free-form amounts ("two sandwiches", "roughly half a plate"), hunger and satiety scales from 1 to 10, emotion tags, and a "Thoughts before eating" note.
- **Photos** — up to 10 per entry, picked through the system photo picker. A photo is stored as the raw bytes the camera produced, never recompressed (only anything heavier than 32 MB gets downscaled); gallery originals are left untouched. There is a full-screen viewer.
- **Emotions** — 48 labels from the emotion flower, plus custom ones with your own emoji and color.
- **Calendar** — days with entries are marked with a dot; tapping a day opens it.
- **Day screen** — all meals of the day as cards in time order; adjacent days switch with arrows.
- **PDF export** — a date range exports as a single A4 document; the layout mirrors the day screen, photos print at full quality. Save the file wherever you like (SAF) or send it via share.
- **Settings** — light, dark or system theme, eight accent colors.

## Why

I built this for myself: I wanted a clearer read on my own eating habits — for example, telling hunger apart from the urge to eat away tiredness. Calorie trackers solve a different problem, so there are deliberately no calories, quotas or charts here: food is not a set of metrics.

## Tech

- Kotlin, Jetpack Compose (Material 3), Room on top of SQLite; MVVM with ViewModel and StateFlow. No heavy third-party dependencies.
- The manifest carries no `INTERNET` permission — by construction the app cannot make network requests.
- Photo orientation is applied from EXIF at display time; on Android 9+ decoding runs through `ImageDecoder`, which also covers HEIF.
- PDFs are produced with the platform `PdfDocument` and `Canvas`, without third-party PDF libraries. Page planning is factored out into pure functions covered by unit tests.
- Versions: Kotlin 2.0.21, Compose BOM 2024.12.01, Room 2.6.1, compileSdk 34, minSdk 26, Gradle 8.11.1.

## Build

JDK 17 or newer is required; the Gradle wrapper comes with the repo.

```bash
git clone https://github.com/danognev/food_diary.git
cd Food_diary
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/app-debug.apk`. Install it on a device:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

### Release build

```bash
./gradlew assembleRelease
```

The `copyReleaseApk` task also drops the finished APK into `release/FoodDiary-v<version>.apk` (next to `SHA256SUMS.txt`). The APK itself stays out of the repo (`.gitignore`); `release/` holds only the changelog, hashes and the logo.

Signing is read from `keystore.properties` in the project root. The file is not part of the repo (it is in `.gitignore`); without it `assembleRelease` still builds but signs with the debug key — that is the logic in `app/build.gradle.kts`. Format:

```properties
storeFile=release-keystore.jks
storePassword=…
keyAlias=…
keyPassword=…
```

## Tests

Unit tests (Robolectric):

```bash
./gradlew test
```

## License

The app source is under the MIT license (see `LICENSE`).

One exception: the fonts in `app/src/main/res/font/`. Unbounded and Golos Text are distributed under
the SIL Open Font License 1.1 (rights belong to their respective holders); see their repositories:
[Unbounded](https://github.com/JuNeVaBem/Unbounded), [Golos Text](https://github.com/grafontsmuke/golos-text).

The app icon (source `branding/src/ic_logo.svg`, raster assets in `app/src/main/res/`) is under the same
MIT license. Screenshots show the app's interface and follow the same license.
