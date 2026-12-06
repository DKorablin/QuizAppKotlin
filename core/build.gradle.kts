import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kover)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // JSON читается как дерево (JsonElement): так валидатор даёт точные сообщения об ошибках.
    api(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testRuntimeOnly(libs.junit5.platform.launcher)
}

tasks.test {
    useJUnitPlatform()
}

kover {
    reports {
        filters {
            excludes {
                // Консольная утилита проверки тестов вызывается из Gradle-задачи validateTests.
                classes("com.dkorablin.quizapp.core.tools.*")
            }
        }
        verify {
            rule("Покрытие :core не менее 80% строк (NFR-8)") {
                minBound(80)
            }
        }
    }
}
