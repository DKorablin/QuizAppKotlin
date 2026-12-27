import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

val appVersionName = providers.gradleProperty("appVersionName").orElse("1.0.0")
val appVersionCode = providers.gradleProperty("appVersionCode").map { it.toInt() }.orElse(1)

// Данные подписи передаются переменными окружения (в CI из секретов репозитория), в репозитории ключа нет.
val keystorePath: String? = System.getenv("KEYSTORE_PATH")?.takeIf { it.isNotBlank() }

android {
    namespace = "com.dkorablin.quizapp"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.dkorablin.quizapp"
        minSdk = 24
        targetSdk = 36
        versionCode = appVersionCode.get()
        versionName = appVersionName.get()
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystorePath != null && file(keystorePath).exists()) {
            create("release") {
                storeFile = file(keystorePath)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Без ключа Release-сборка получается неподписанной (локальная проверка R8).
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        // Robolectric читает настоящие ресурсы и assets приложения.
        unitTests.isIncludeAndroidResources = true
    }

    lint {
        // Отчёт lint не должен прерывать сборку из-за предупреждений о версиях зависимостей.
        warningsAsErrors = false
        abortOnError = true
        checkReleaseBuilds = true
    }
}

// Схема каждой версии базы сохраняется в репозитории: по ней пишутся и проверяются миграции.
room {
    schemaDirectory("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.recyclerview)
    implementation(libs.androidx.viewpager2)
    implementation(libs.androidx.navigation.fragment.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.activity.ktx)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.exifinterface)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    // Устанавливает Baseline Profile из src/main/baseline-prof.txt при первом запуске.
    implementation(libs.androidx.profileinstaller)

    testImplementation(libs.junit4)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.test.ext.junit)

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.espresso.contrib)
}

// Тесты сравнивают базу приложения с файлами из каталога database, поэтому их правка должна перезапускать тесты.
tasks.withType<Test>().configureEach {
    inputs.files(rootProject.fileTree("database") { include("*.sql") })
}

// region validateTests
// Проверяет JSON-файлы из assets/tests теми же правилами, что и приложение. Некорректный файл останавливает сборку,
// поэтому в APK попадают только корректные тесты.
val testsDirectory = layout.projectDirectory.dir("src/main/assets/tests")
val validatorRuntime: Configuration = configurations.create("validatorRuntime") {
    isCanBeConsumed = false
    isCanBeResolved = true
}
dependencies {
    add("validatorRuntime", project(mapOf("path" to ":core", "configuration" to "runtimeElements")))
}

val validateTests by tasks.registering(JavaExec::class) {
    group = "verification"
    description = "Проверяет файлы тестов в assets/tests по правилам раздела 4 ТЗ."
    classpath = validatorRuntime
    mainClass.set("com.dkorablin.quizapp.core.tools.ValidateTestsMainKt")
    args(testsDirectory.asFile.absolutePath)
    inputs.dir(testsDirectory)
    val marker = layout.buildDirectory.file("validateTests/passed.txt")
    outputs.file(marker)
    doLast { marker.get().asFile.apply { parentFile.mkdirs() }.writeText("ok") }
}

tasks.named("preBuild") { dependsOn(validateTests) }
// endregion
