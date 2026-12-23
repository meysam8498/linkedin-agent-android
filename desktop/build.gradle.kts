import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

val desktopAppVersion = "1.5.0"

val composeVersion = libs.versions.composeMultiplatform.get()

dependencies {
    // Explicit Compose artifacts (the compose.* accessors are deprecated).
    implementation("org.jetbrains.compose.runtime:runtime:$composeVersion")
    implementation("org.jetbrains.compose.ui:ui:$composeVersion")
    implementation("org.jetbrains.compose.foundation:foundation:$composeVersion")
    implementation("org.jetbrains.compose.material3:material3:$composeVersion")
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.swing)

    testImplementation(libs.junit)
    testImplementation("org.jetbrains.compose.ui:ui-test-junit4:$composeVersion")
}

// The Windows native renderer. The Linux one comes with compose.desktop.currentOs.
val sharedSourceDir = layout.buildDirectory.dir("shared-src")
val copySharedSources = tasks.register<Sync>("copySharedSources") {
    from("../app/src/main/java/app/linkedinagent/core") {
        include(
            "Humanizer.kt",
            "HumanizerData.kt",
            "HumanizerModels.kt",
            "RepoAssets.kt",
            "TokenSaver.kt",
        )
        into("app/linkedinagent/core")
    }
    from("../app/src/main/java/app/linkedinagent/data") {
        include(
            "BackupCrypto.kt",
            "BackupRepository.kt",
            "DraftCodec.kt",
            "TokenRepository.kt",
        )
        into("app/linkedinagent/data")
    }
    into(sharedSourceDir)
}

tasks.named("compileKotlin") {
    dependsOn(copySharedSources)
}

val windowsSkiko = configurations.create("windowsSkiko")
afterEvaluate {
    val skikoVersion = configurations.runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts
        .firstOrNull { it.moduleVersion.id.group == "org.jetbrains.skiko" && it.name == "skiko-awt" }
        ?.moduleVersion?.id?.version ?: error("skiko-awt was not resolved")
    dependencies.add("windowsSkiko", "org.jetbrains.skiko:skiko-awt-runtime-windows-x64:$skikoVersion")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
    sourceSets["main"].kotlin.apply {
        // Pure Kotlin code shared with the Android app. No copies in git, one source of truth.
        srcDir("../app/src/main/java/app/linkedinagent/net")
        srcDir("../app/src/main/java/app/linkedinagent/workflow")
        srcDir("../app/src/main/java/app/linkedinagent/linkedin")
        // Selected pure files from core and data are copied at build time; Android-only files are skipped.
        srcDir(sharedSourceDir)
    }
    sourceSets["main"].resources.apply {
        srcDir("../app/src/main/resources")
        srcDir("../app/src/main/res")
    }
}

compose.desktop {
    application {
        mainClass = "app.linkedinagent.desktop.MainKt"
        nativeDistributions {
            packageName = "LinkedInAgent"
            packageVersion = desktopAppVersion
        }
    }
}

// One jar with all libraries and the native renderers for Linux and Windows.
val fatJar = tasks.register<Jar>("fatJar") {
    group = "distribution"
    description = "Builds one runnable jar for Linux and Windows."
    archiveFileName.set("linkedin-agent-desktop.jar")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest {
        attributes["Main-Class"] = "app.linkedinagent.desktop.MainKt"
    }
    from(sourceSets["main"].output)
    dependsOn(configurations.runtimeClasspath)
    from({
        (configurations.runtimeClasspath.get() + windowsSkiko)
            .filter { it.name.endsWith(".jar") }
            .map { zipTree(it) }
    }) {
        exclude(
            "META-INF/*.SF",
            "META-INF/*.DSA",
            "META-INF/*.RSA",
            "META-INF/versions/**/module-info.class",
            "module-info.class",
            "META-INF/INDEX.LIST",
        )
    }
}

val linuxDist = tasks.register<Tar>("linuxDist") {
    group = "distribution"
    description = "Packs the Linux build (tar.gz)."
    dependsOn(fatJar)
    archiveFileName.set("linkedin-agent-desktop-linux.tar.gz")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    compression = Compression.GZIP
    from(layout.buildDirectory.dir("dist/linkedin-agent-desktop.jar")) {
        into("linkedin-agent-desktop")
    }
    from("dist/linux") {
        into("linkedin-agent-desktop")
        filePermissions { unix("rwxr-xr-x") }
    }
}

val windowsDist = tasks.register<Zip>("windowsDist") {
    group = "distribution"
    description = "Packs the Windows build (zip)."
    dependsOn(fatJar)
    archiveFileName.set("linkedin-agent-desktop-windows.zip")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    from(layout.buildDirectory.dir("dist/linkedin-agent-desktop.jar")) {
        into("linkedin-agent-desktop")
    }
    from("dist/windows") {
        into("linkedin-agent-desktop")
    }
}

tasks.register("desktopDist") {
    group = "distribution"
    description = "Builds the Linux and Windows packages."
    dependsOn(linuxDist, windowsDist)
}
