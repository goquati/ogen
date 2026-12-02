import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.gradle.api.tasks.testing.Test

// Compiles the Ktor client code export-api exports (#176) into commonMain, without specs of its own.
plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.serialization)
    id("de.quati.ogen")
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin")
            useVersion(kotlin.coreLibrariesVersion)
    }
}

kotlin {
    // export-server runs on Java 21
    jvmToolchain(21)
    jvm()
    js {
        nodejs()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":export-api"))
            implementation("de.quati.ogen:client-ktor:1.0.0-SNAPSHOT")
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotest)
            implementation(libs.ktor.client.mock)
            implementation(libs.kotlinx.coroutine.test)
        }
    }

    compilerOptions {
        allWarningsAsErrors = true
        languageVersion.set(KotlinVersion.KOTLIN_2_2)
        optIn.add("kotlin.time.ExperimentalTime")
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
    }
}

ogen {
    importClientKtor(project(":export-api"))
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
}
