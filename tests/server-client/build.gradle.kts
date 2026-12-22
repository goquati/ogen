import de.quati.ogen.plugin.RuleSet
import de.quati.ogen.plugin.NameConvention
import de.quati.ogen.plugin.Severity
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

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
    implementation("org.springframework.boot:spring-boot-starter-webflux")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")

    implementation(libs.bundles.ktor.client)

    implementation(libs.goquati.base)
    implementation(libs.bundles.kotlinx.coroutine)
    implementation(libs.bundles.kotlinx.serialization)
    implementation("de.quati.ogen:client-ktor:1.0.0-SNAPSHOT")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation(kotlin("test"))
    testImplementation(libs.kotest)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test")
}

kotlin {
    jvmToolchain(21)
    compilerOptions {
        allWarningsAsErrors = true
        jvmTarget.set(JvmTarget.JVM_21)
        languageVersion.set(KotlinVersion.KOTLIN_2_3)
        freeCompilerArgs.add("-Xcontext-parameters")
        optIn.add("kotlin.time.ExperimentalTime")
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
        optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
    }
}

ogen {
    utilPackageName("$group.gen.util")
    add(packageName = "$group.gen") {
        specFile("$projectDir/oas.yaml")
        validator {
            rules(RuleSet.Strict) {
                // debugArrayStyles tests what the client sends in styles the server doesn't split.
                unsupportedParameterStyles = Severity.Off
            }
            // The two punctuated names test that punctuation separates the words of Kotlin names.
            naming {
                parameter {
                    query = NameConvention.Custom {
                        NameConvention.CamelCase.matches(it) || it in setOf("filter[field]", "scope.project.id")
                    }
                }
            }
        }
        model {
            typeMapping(
                type = "number+big-decimal", clazz = "java.math.BigDecimal",
                serializerObject = "$group.BigDecimalSerializer",
            )
            typeMapping(
                type = "string+date-time", clazz = "java.time.OffsetDateTime",
                serializerObject = "$group.OffsetDateTimeSerializer",
            )
            schemaMapping(schema = "UserId", clazz = "$group.UserId")
        }
        serverSpringV4 {
            addOperationContext = true
            contextIfAnySecurity("$group.AuthContext")
        }
        clientKtor {}
    }
    // OpenAPI 3.2: the QUERY method (#119).
    add(packageName = "$group.gen.search") {
        specFile("$projectDir/oas-search.yaml")
        validator { rules(RuleSet.Strict) }
        model {}
        serverSpringV4 {}
        clientKtor {}
    }
}

tasks.test {
    useJUnitPlatform()
}
