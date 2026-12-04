import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.kapt")
}

// Секреты подписи релиза лежат в keystore.properties (не в git).
// Если файла нет, релиз собирается без подписи.
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.fooddiary.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.fooddiary.app"
        minSdk = 26
        targetSdk = 34
        versionCode = 3
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProperties.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig =
                signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

// Артефакт релиза кладётся в release/ с версией в имени: release/FoodDiary-v1.0.1.apk
tasks.register<Copy>("copyReleaseApk") {
    group = "build"
    description = "Копирует релизный APK в release/ с номером версии"
    from(layout.buildDirectory.file("outputs/apk/release/app-release.apk")) {
        rename { "FoodDiary-v${android.defaultConfig.versionName}.apk" }
    }
    into(rootProject.layout.projectDirectory.dir("release"))
}

tasks.matching { it.name == "assembleRelease" }.configureEach { finalizedBy("copyReleaseApk") }

// Юнит-тесты гоняем в debug-варианте. Compose UI-тесту нужна активность
// androidx.activity.ComponentActivity: её объявляет `ui-test-manifest`, а он подключён как
// debugImplementation. Robolectric берёт android_merged_manifest из test_config.properties,
// то есть манифест варианта приложения, — в release этой активности нет, и
// `createAndroidComposeRule` там не стартует («Unable to resolve activity»). Тесты общие для
// обоих вариантов, так что второй прогон ровно то же самое; релизный тракт проверяют
// androidTest-тесты на устройстве.
tasks.matching { it.name == "testReleaseUnitTest" }.configureEach { enabled = false }

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    // SQLite-обёртка (SupportSQLiteDatabase) нужна для ручной миграции 1→2.
    implementation("androidx.sqlite:sqlite-ktx:2.4.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    kapt("androidx.room:room-compiler:2.6.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit-ktx:1.2.1")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("androidx.navigation:navigation-testing:2.8.4")

    androidTestImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("androidx.test.ext:junit-ktx:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

// KAPT нужен только для Room (основной исходник) — тестовые цели освобождаем от него.
tasks.configureEach {
    if (name.startsWith("kapt") && name.contains("UnitTest")) {
        enabled = false
    }
}
