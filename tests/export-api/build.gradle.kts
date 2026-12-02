import de.quati.ogen.plugin.EndpointInfo
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion
import org.gradle.api.tasks.testing.Test

// The shared API module of #176: models for all targets, the Spring server and the Ktor client exported to
// export-server and export-client, which compile them.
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
            // api: the generated models expose these types to the importing modules
            api(libs.goquati.base)
            api(libs.bundles.kotlinx.serialization)
            api("de.quati.ogen:core:1.0.0-SNAPSHOT")
        }
        jvmMain.dependencies {
            // the Bean Validation annotations of the models are the Jakarta ones on the JVM
            api("jakarta.validation:jakarta.validation-api:3.1.1")
        }
        jvmTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotest)
        }
    }

    compilerOptions {
        allWarningsAsErrors = true
        languageVersion.set(KotlinVersion.KOTLIN_2_2)
        optIn.add("kotlin.time.ExperimentalTime")
        optIn.add("kotlin.uuid.ExperimentalUuidApi")
        optIn.add("kotlinx.serialization.ExperimentalSerializationApi")
    }
}

ogen {
    utilPackageName("$group.export.gen.util")
    exportServerSpringV4 = true
    exportClientKtor = true
    // Model, client and server.
    add(packageName = "$group.export.gen.billing") {
        specFile("$projectDir/billing.yaml")
        beanValidation = true
        operationIdGenerator { info ->
            when (info.method) {
                EndpointInfo.Method.POST -> "issueInvoice"
                else -> "fetchInvoiceLabels"
            }
        }
        model {
            postfix = "Model"
            typeMapping(type = "string+date-time", clazz = "kotlin.time.Instant")
            schemaMapping(schema = "CustomerId", clazz = "$group.CustomerId")
        }
        serverSpringV4 {}
        clientKtor {}
    }
    // Model and client only.
    add(packageName = "$group.export.gen.orders") {
        specFile("$projectDir/orders.yaml")
        model {}
        clientKtor {}
    }
}

tasks.named<Test>("jvmTest") {
    useJUnitPlatform()
}
