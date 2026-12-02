import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

// Compiles the Spring server code export-api exports (#176), next to server code of its own: two
// OgenWebFluxConversionConfig beans in one application.
plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.serialization)
    alias(libs.plugins.spring)
    alias(libs.plugins.springBoot)
    alias(libs.plugins.springDependencyManagement)
    id("de.quati.ogen")
}

dependencyManagement {
    dependencies {
        dependency("org.jetbrains.kotlinx:kotlinx-coroutines-core:${libs.versions.kotlinx.coroutine.get()}")
        dependency("org.jetbrains.kotlinx:kotlinx-coroutines-core-jvm:${libs.versions.kotlinx.coroutine.get()}")
    }
}

dependencies {
    implementation(project(":export-api"))
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation(libs.bundles.kotlinx.coroutine)
    implementation(libs.bundles.kotlinx.serialization)

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation(kotlin("test"))
    testImplementation(libs.kotest)
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
        jvmTarget.set(JvmTarget.JVM_21)
        languageVersion.set(KotlinVersion.KOTLIN_2_2)
        optIn.add("kotlin.time.ExperimentalTime")
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
    }
}

ogen {
    importServerSpringV4(project(":export-api"))
    // Its own util package: export-api's util classes are in the same application.
    utilPackageName("$group.exportserver.gen.util")
    add(packageName = "$group.exportserver.gen") {
        specFile("$projectDir/status.yaml")
        model {}
        serverSpringV4 {}
    }
}

tasks.test {
    useJUnitPlatform()
}
