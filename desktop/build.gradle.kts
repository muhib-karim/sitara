import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":source:api"))
    implementation(project(":source:youtube"))
    implementation(project(":source:lyrics"))
    implementation(project(":source:scrobble"))
    implementation(project(":source:spotify"))
    implementation(project(":source:fake"))

    implementation(compose.desktop.currentOs)
    implementation(compose.runtime)
    implementation(compose.foundation)
    implementation(compose.ui)
    implementation(compose.animation)
    implementation(compose.material3)

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.okhttp)
    implementation(libs.nanojson)

    testImplementation(platform(libs.junit5.bom))
    testImplementation(libs.junit5.jupiter)
    testRuntimeOnly(libs.junit5.launcher)
    testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
    application {
        mainClass = "app.sitara.music.desktop.SitaraDesktopMainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "Sitara"
            packageVersion = "8.1.0"
            description = "Sitara Multi-Platform Music Studio"
            vendor = "Sitara Open Source"
            copyright = "© 2026 Sitara Contributors (GPL-3.0-or-later)"
            licenseFile.set(rootProject.file("LICENSE"))
            appResourcesRootDir.set(project.layout.projectDirectory.dir("resources"))
            modules(
                "java.desktop",
                "java.instrument",
                "java.logging",
                "java.naming",
                "java.prefs",
                "jdk.crypto.ec",
                "jdk.unsupported",
            )
            macOS {
                bundleID = "app.sitara.music.desktop"
                appCategory = "public.app-category.music"
                iconFile.set(project.file("src/main/resources/icons/sitara.icns"))
            }
            windows {
                menuGroup = "Sitara"
                perUserInstall = false
                shortcut = true
                dirChooser = true
                upgradeUuid = "7a4e6b20-9c3d-4f1a-8e52-6b91c0d4e8a1"
                iconFile.set(project.file("src/main/resources/icons/sitara.ico"))
            }
            linux {
                packageName = "sitara"
                debMaintainer = "Muhib Karim <62206502+muhib-karim@users.noreply.github.com>"
                menuGroup = "AudioVideo;Audio;Player;"
                appCategory = "AudioVideo"
                iconFile.set(project.file("src/main/resources/icons/sitara.png"))
            }
        }
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<JavaExec>("renderDesktopScreenshots") {
    group = "verification"
    description = "Renders 7 deterministic HiDPI Desktop screenshots via headless Skia ImageComposeScene."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.sitara.music.desktop.DesktopScreenshotHarnessKt")
    val outDir = (project.findProperty("screenshotDir") as? String) ?: "/tmp/sitara-desktop-screens"
    args(outDir)
}

tasks.register<JavaExec>("runDesktopUxAgent") {
    group = "verification"
    description = "Runs the autonomous end-user UX agent across Desktop and Big-Picture TV journeys."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("app.sitara.music.desktop.DesktopUxAgentRunnerKt")
    val outDir = (project.findProperty("uxOutDir") as? String) ?: "artifacts/ux-agents/desktop"
    args(outDir)
}
