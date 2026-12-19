import com.android.build.api.artifact.SingleArtifact
import com.android.tools.profgen.Apk
import com.android.tools.profgen.ArtProfile
import com.android.tools.profgen.ObfuscationMap
import com.android.tools.profgen.dumpProfile
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.roborazzi)
}

// The app's Last.fm API account, from a Gradle property or the environment (a CI secret), never committed; without it the build has no Last.fm.
fun lastFm(name: String): String = providers.gradleProperty(name).orElse(providers.environmentVariable(name)).getOrElse("")

// Reuse only UI fixtures; never pull debug activities or Automix assets into the benchmark.
abstract class PrepareBenchmarkFixtures : DefaultTask() {
    @get:InputDirectory
    abstract val fixtureDirectory: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun prepare() {
        outputDirectory.get().asFile.deleteRecursively()
        fixtureDirectory.get().asFile.walkTopDown().filter {
            it.name in setOf("DemoPlayer.kt", "SampleCovers.kt", "SampleDetailPages.kt")
        }.forEach { source ->
            val destination = outputDirectory.file(source.relativeTo(fixtureDirectory.get().asFile).path).get().asFile
            destination.parentFile.mkdirs()
            source.copyTo(destination, overwrite = true)
        }
    }
}

val benchmarkFixtures = tasks.register<PrepareBenchmarkFixtures>("prepareBenchmarkFixtures") {
    fixtureDirectory.set(layout.projectDirectory.dir("src/debug/kotlin"))
    outputDirectory.set(layout.buildDirectory.dir("generated/benchmarkFixtures"))
}

android {
    namespace = "app.sitara.music"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.sitara.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 81
        versionName = "8.1.0"
        testInstrumentationRunner = "app.sitara.music.WidgetCheckInstrumentation"
        buildConfigField("String", "LASTFM_API_KEY", "\"${lastFm("LASTFM_API_KEY")}\"")
        buildConfigField("String", "LASTFM_SHARED_SECRET", "\"${lastFm("LASTFM_SHARED_SECRET")}\"")
    }

    signingConfigs {
        create("release") {
            val keystore = System.getenv("SITARA_KEYSTORE_PATH")
            if (keystore != null) {
                storeFile = file(keystore)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (System.getenv("SITARA_KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // Release-equivalent R8 and rendering with deterministic data; never shipped.
    buildTypes.create("benchmark") {
        initWith(buildTypes.getByName("release"))
        isDebuggable = false
        signingConfig = signingConfigs.getByName("debug")
        matchingFallbacks += "release"
    }
    // Record original-input descriptors; timings always use the independently optimized benchmark.
    buildTypes.create("profile") {
        initWith(buildTypes.getByName("benchmark"))
        proguardFiles("profile-rules.pro")
    }

    sourceSets.getByName("profile").apply {
        kotlin.directories.add("src/benchmark/kotlin")
        manifest.srcFile("src/benchmark/AndroidManifest.xml")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // NewPipeExtractor calls Java 9+ APIs (List.of, Map.of) that Android only has from API 30.
        isCoreLibraryDesugaringEnabled = true
    }

    dependenciesInfo {
        // Exclude Google Play's proprietary encrypted DependencyInfoBlock (0x504b4453) for F-Droid / IzzyOnDroid reproducible builds.
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions { unitTests { isIncludeAndroidResources = true } }
}

androidComponents {
    beforeVariants(selector().all()) { variant ->
        if (variant.buildType in setOf("benchmark", "profile")) {
            variant.hostTests.values.forEach { it.enable = false }
        }
    }
    onVariants(selector().all()) { variant ->
        if (variant.buildType in setOf("benchmark", "profile")) {
            variant.sources.kotlin?.addGeneratedSourceDirectory(benchmarkFixtures, PrepareBenchmarkFixtures::outputDirectory)
        }
        if (variant.buildType == "release") {
            val apkDirectory = variant.artifacts.get(SingleArtifact.APK)
            val loader = variant.artifacts.getBuiltArtifactsLoader()
            // Decode the exact built APK (signed or unsigned), using the official tooling bundled with AGP.
            tasks.register("dumpReleaseProfile") {
                dependsOn("assembleRelease")
                val decoded = layout.buildDirectory.file("reports/profiles/release-runtime-prof.txt")
                inputs.dir(apkDirectory)
                outputs.file(decoded)
                doLast {
                    val built = requireNotNull(loader.load(apkDirectory.get())) { "Release APK metadata missing" }
                    val apk = file(built.elements.single().outputFile)
                    val profile = ZipFile(apk).use { archive ->
                        val entry = requireNotNull(archive.getEntry("assets/dexopt/baseline.prof")) { "Release APK has no compiled profile" }
                        archive.getInputStream(entry).use { requireNotNull(ArtProfile(it)) { "Invalid compiled release profile" } }
                    }
                    val output = decoded.get().asFile
                    output.parentFile.mkdirs()
                    dumpProfile(output, profile, Apk(apk), ObfuscationMap.Empty, true)
                    check(output.length() > 0) { "Release profile decoded to no methods" }
                }
            }
        }
    }
}

roborazzi {
    outputDir.set(file("src/test/screenshots"))
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:common"))
    implementation(project(":core:data"))
    implementation(project(":core:player"))
    implementation(project(":core:designsystem"))
    implementation(project(":source:api"))
    // The sample catalogue is a fixture: debug capture screens and tests only, never in a release build.
    debugImplementation(project(":source:fake"))
    "benchmarkImplementation"(project(":source:fake"))
    "profileImplementation"(project(":source:fake"))
    implementation(project(":source:lyrics"))
    implementation(project(":source:scrobble"))
    implementation(project(":source:spotify"))
    implementation(project(":source:youtube"))
    implementation(project(":feature:home"))
    implementation(project(":feature:search"))
    implementation(project(":feature:library"))
    implementation(project(":feature:player"))
    implementation(project(":feature:settings"))

    implementation(libs.activity.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.animation)
    implementation(libs.compose.material3)
    implementation(libs.haze)
    implementation(libs.coil.compose)
    // Covers come over the OkHttp client stack the app already ships.
    implementation(libs.coil.network.okhttp)
    // The home-screen widget (Apache-2.0).
    implementation(libs.glance.appwidget)
    // Scrobbles wait for a connection and back off in a worker (Apache-2.0; Glance already ships it).
    implementation(libs.work.runtime)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.room.runtime)
    testImplementation(libs.mockk)
    testImplementation(libs.zxing.core)
    testImplementation(libs.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.androidx.core.ktx)
    testImplementation(libs.compose.ui.test.junit4)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.roborazzi.junit.rule)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.glance.appwidget.testing)
    testImplementation(libs.glance.testing)
}
