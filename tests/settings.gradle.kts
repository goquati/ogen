pluginManagement {
    includeBuild("../plugin")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
rootProject.name = "tests"
include("export-api")
include("export-client")
include("export-server")
include("models-kmp")
include("models-v30")
include("models-v31")
include("oas-dir")
include("server-client")
include("server-api-response")
include("server-validation")
includeBuild("../lib")
