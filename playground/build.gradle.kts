import java.security.MessageDigest

plugins {
    kotlin("jvm") version "2.4.21"
    id("org.teavm") version "0.17.0"
    application
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("de.quati.ogen:plugin")
    implementation("org.slf4j:slf4j-api:2.0.17")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation(teavm.libs.jsoApis)
    compileOnly("org.teavm:teavm-core:0.17.0")
}

kotlin {
    jvmToolchain(21)
}

teavm {
    js {
        mainClass.set("PlaygroundKt")
        obfuscated.set(providers.gradleProperty("obfuscate").map { it.toBoolean() }.orElse(true))
    }
}

application {
    mainClass.set("PlaygroundKt")
}

// For comparing the JavaScript output with the JVM's: java -cp <this> PlaygroundKt "$(cat spec.yaml)"
tasks.register("printRuntimeClasspath") {
    val cp = sourceSets.main.get().runtimeClasspath
    doLast { println(cp.asPath) }
}

// The static site: the page and the generator compiled to JavaScript, e.g. for GitHub Pages.
tasks.register<Sync>("site") {
    from("web")
    from(tasks.named("generateJavaScript"))
    val siteDir = layout.buildDirectory.dir("site")
    into(siteDir)
    // The ogen version in the footer: the release's, e.g. -PogenVersion=1.2.3 in the publish workflow.
    val version = providers.gradleProperty("ogenVersion").getOrElse("dev")
    inputs.property("ogenVersion", version)
    // A new version of the generator gets a new URL, so that browsers don't run a cached one.
    doLast {
        val dir = siteDir.get().asFile
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(dir.resolve("playground.js").readBytes())
            .joinToString("") { "%02x".format(it) }.take(12)
        val index = dir.resolve("index.html")
        index.writeText(
            index.readText()
                .replace("""src="playground.js"""", """src="playground.js?v=$hash"""")
                .replace("@OGEN_VERSION@", version)
        )
    }
}

// The playground as one self-contained HTML file (scripts and styles inlined), to open without a server.
tasks.register("singleFile") {
    val site = tasks.named<Sync>("site")
    dependsOn(site)
    val siteDir = layout.buildDirectory.dir("site")
    val out = layout.buildDirectory.file("dist/ogen-playground.html")
    inputs.dir(siteDir)
    outputs.file(out)
    doLast {
        val dir = siteDir.get().asFile
        var html = dir.resolve("index.html").readText()
        // "</script" inside inlined code would end the script element early
        fun script(path: String) = dir.resolve(path).readText().replace("</script", "<\\/script")
        html = Regex("""<link rel="stylesheet" href="([^"]+)">""").replace(html) {
            "<style>\n" + dir.resolve(it.groupValues[1]).readText() + "\n</style>"
        }
        html = Regex("""<script src="([^"?]+)(\?[^"]*)?"></script>""").replace(html) {
            "<script>\n" + script(it.groupValues[1]) + "\n</script>"
        }
        out.get().asFile.apply { parentFile.mkdirs() }.writeText(html)
    }
}
