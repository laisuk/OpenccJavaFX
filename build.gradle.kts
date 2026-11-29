import groovy.json.JsonSlurper
import java.io.DataOutputStream
import org.gradle.internal.os.OperatingSystem

plugins {
    java
    application
    id("org.javamodularity.moduleplugin") version "1.8.15"
    id("org.openjfx.javafxplugin") version "0.1.0"
    id("org.beryx.jlink") version "3.1.3"
}

group = "org.example"
version = "1.3.1"

tasks.wrapper {
    // Either download the binary-only version of Gradle (BIN) or
    // the full version (with sources and documentation) of Gradle (ALL)
    gradleVersion = "8.11.1"
    distributionType = Wrapper.DistributionType.ALL
}

repositories {
    mavenCentral()
}

val junitVersion = "5.10.3"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

application {
    mainModule.set("org.example.openccjavafx")
    mainClass.set("org.example.openccjavafx.OpenccJavaFxApplication")
    applicationDefaultJvmArgs = listOf(
        "-Dfile.encoding=UTF-8",
        "-XX:+IgnoreUnrecognizedVMOptions",
        "--enable-native-access=javafx.graphics"
    )
}

// Dev-only (optional). If you want run-task to match exactly:
tasks.withType<JavaExec> {
    jvmArgs = application.applicationDefaultJvmArgs.toMutableList()
}

javafx {
    version = "21.0.13"
    modules("javafx.controls", "javafx.fxml")
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter-api:$junitVersion")
    testImplementation("org.junit.jupiter:junit-jupiter-params:$junitVersion")
    testRuntimeOnly("org.junit.jupiter:junit-jupiter-engine:$junitVersion")
    implementation("org.fxmisc.richtext:richtextfx:0.11.7")

    // JSON serialization/deserialization
//    implementation(platform("com.fasterxml.jackson:jackson-bom:2.21.2"))
//    implementation("com.fasterxml.jackson.core:jackson-databind")

    // Core CLI parser
    implementation("info.picocli:picocli:4.7.7")
    annotationProcessor("info.picocli:picocli-codegen:4.7.7")

    //PDFBox
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
//    implementation("commons-logging:commons-logging:1.3.5")

    // JSoup
    implementation("org.jsoup:jsoup:1.23.2")
}

sourceSets {
    test {
        java.srcDirs("tests")
    }
}

val bundledDictionary = layout.projectDirectory.file(
    "src/main/resources/dicts/dictionary_maxlength.json"
)

// Generate advisory entry counts for pre-sizing bundled dictionary maps.
// The sidecar is regenerated whenever the dictionary snapshot changes,
// without modifying the existing JSON schema.
val generateBundledDictionaryCounts by tasks.registering {
    group = "build"
    description = "Generates binary entry-count metadata for bundled dictionary map pre-sizing."

    val counts = layout.buildDirectory.file(
        "generated/dictionary-counts/dictionary_maxlength.counts"
    )

    inputs.file(bundledDictionary)
    outputs.file(counts)

    doLast {
        val snapshot = bundledDictionary.asFile
        val slots = JsonSlurper().parse(snapshot, "UTF-8") as Map<*, *>

        val entryCounts = slots.entries.associate { (name, metadata) ->
            name as String to ((metadata as List<*>)[0] as Map<*, *>).size
        }.toSortedMap()

        val output = counts.get().asFile
        output.parentFile.mkdirs()

        DataOutputStream(output.outputStream().buffered()).use {
            // Binary format: JSON byte length, slot count,
            // followed by sorted slot names and distinct entry counts.
            it.writeInt(snapshot.length().toInt())
            it.writeShort(entryCounts.size)

            for ((name, count) in entryCounts) {
                it.writeUTF(name)
                it.writeInt(count)
            }
        }
    }
}

// Include generated capacity metadata alongside the bundled dictionary.
tasks.processResources {
    from(generateBundledDictionaryCounts) { into("dicts") }
}

tasks.withType<Jar> {
    manifest {
        attributes["Main-Class"] = "org.example.openccjavafx.OpenccJavaFxApplication"
    }
}

tasks.test {
    systemProperty("file.encoding", "utf-8")
    systemProperty("guiSmokeTest", providers.gradleProperty("guiSmokeTest").getOrElse("false"))
    useJUnitPlatform()
}

val os: OperatingSystem? = OperatingSystem.current()
val isWindows = os?.isWindows
val isMac = os?.isMacOsX
val isLinux = os?.isLinux

// Notes: Use --compress=zip-6 for JDK 21+, otherwise use 2
jlink {
    imageZip = project.file("${layout.buildDirectory}/distributions/app-${javafx.platform.classifier}.zip")
    options = listOf("--strip-debug", "--compress", "2", "--no-header-files", "--no-man-pages")

    launcher {
        name = "OpenccJavaFX"
    }

    // ✅ Use this to tell jlink to include JavaFX modules
    addExtraDependencies("javafx")

    jpackage {
        imageName = "OpenccJavaFX"
        installerName = "OpenccJavaFX-Setup"
        appVersion = project.version.toString()

        // Choose installer type per OS (can override: -PinstallerType=deb|rpm|dmg|pkg|msi)
        val overrideType = (findProperty("installerType") as String?)?.lowercase()
        val targetType = overrideType ?: when {
            isWindows == true -> "msi"
            isMac == true -> "dmg"  // or "pkg" if you prefer
            else -> "deb"  // linux default
        }
        installerType = targetType

        // Allow overriding the installer output directory per invocation:
        val outOverride = (findProperty("installerOut") as String?)?.trim()
        if (!outOverride.isNullOrEmpty()) {
            installerOutputDir = file(outOverride)
        }

        // Optional icon per OS (will use if the file exists)
        val iconPath = when {
            isWindows == true -> "src/main/jpackage/icon.ico"
            isMac == true -> "src/main/jpackage/icon.icns"
            else -> "src/main/jpackage/icon.png"
        }

        if (file(iconPath).exists()) {
            icon = iconPath
        }

        // OS-specific installer options
        // IMPORTANT: add DEB maintainer (and a friendly linux package name)
        installerOptions = when {
            isWindows == true -> listOf("--win-menu", "--win-shortcut", "--win-dir-chooser")
            isMac == true -> listOf("--mac-package-identifier", "org.example.openccjavafx")
            else -> listOf(
                "--verbose",
                "--linux-shortcut",
                "--linux-package-name", "openccjavafx",
                "--linux-deb-maintainer", "Laisuk Lai <laisuk@users.noreply.github.com>",
                "--vendor", "OpenccJavaFX",
                "--linux-app-category", "Utility"
            )
        }

        // Optional: include external dicts folder in the final package
        // Keep resources (e.g., desktop files/icons)
        resourceDir = file("src/main/jpackage")
    }
}

val appImageRoot: Provider<Directory> = layout.buildDirectory.dir(
    if (isMac == true) "jpackage/OpenccJavaFX.app/Contents/app"
    else "jpackage/OpenccJavaFX"
)

// Put dicts into the actual app-image for each OS
tasks.register<Copy>("copyDicts") {
    description = "Put dicts into the actual app-image for each OS"
    dependsOn("jpackageImage")
    from("dicts")
    into(appImageRoot.map { it.dir("dicts") })
}

tasks.named("jpackage").configure {
    dependsOn("copyDicts")
}

tasks.named("copyDicts") {
    mustRunAfter("jpackageImage")
}

// Zip the correct app-image path (bundle on macOS, folder elsewhere)
tasks.register<Zip>("zipAppImage") {
    description = "Zip the correct app-image path (bundle on macOS, folder elsewhere)"
    dependsOn("jpackageImage", "copyDicts")
    destinationDirectory.set(layout.buildDirectory.dir("distributions"))
    archiveFileName.set("OpenccJavaFX-portable.zip")
    from(if (isMac == true) "build/jpackage/OpenccJavaFX.app" else "build/jpackage/OpenccJavaFX")
}

tasks.named("jlinkZip") {
    group = "distribution"
}

distributions {
    main {
        contents {
            from("dicts") {
                into("dicts")
            }
            from("bin/openccjava-cli.bat") {
                into("bin")
            }
            from("bin/openccjava-cli") {
                into("bin")
                filePermissions {
                    unix("0755") // Sets permissions to rwxr-xr-x
                }
            }
        }
    }
}
