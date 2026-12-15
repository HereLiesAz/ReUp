// hereliesaz/reup/ReUp-9db2805a9ede9350d55e55d72acf9c1535bb70f4/app/build.gradle.kts

import java.net.URI
import java.io.FileOutputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("base")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Extracting local versioning as a fallback
val versionProps = Properties().apply {
    val file = rootProject.file("version.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// Prioritizing the central release executors (HereLiesAz/workflows android-play-release /
// android-github-release): Play passes -PversionCodeOverride/-PversionName; both rewrite
// version.properties (versionMajor/Minor/Patch/Build). Local builds fall back to the file.
fun versionPart(key: String) = versionProps.getProperty(key)?.trim()?.toIntOrNull() ?: 0
val envVersionName = (findProperty("versionNameOverride") ?: findProperty("versionName"))?.toString()
    ?: "${versionPart("versionMajor")}.${versionPart("versionMinor")}.${versionPart("versionPatch")}.${versionPart("versionBuild")}"
val envVersionCode = (findProperty("versionCodeOverride")?.toString()?.toIntOrNull())
    ?: System.getenv("ANDROID_VERSION_CODE")?.toIntOrNull()
    ?: (versionPart("versionMajor") * 1_000_000 + versionPart("versionMinor") * 10_000 +
        versionPart("versionPatch") * 100 + versionPart("versionBuild"))

// The central Play release passes releaseVersionCode; GitHub builds omit the Play SDK.
val playUpdates = providers.gradleProperty("azPlayUpdates").map { it.toBooleanStrict() }
    .orElse(providers.gradleProperty("releaseVersionCode").map { true }).orElse(false)

android {
    sourceSets.getByName("main").kotlin.srcDir(
        if (playUpdates.get()) "src/playUpdates/kotlin" else "src/githubUpdates/kotlin"
    )

    namespace = "com.hereliesaz.reup"
    // AzNavRail updater 12.5 and AndroidX Core 1.19 require API 37 at compile time.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.hereliesaz.reup"
        minSdk = 26
        targetSdk = 36
        versionCode = envVersionCode
        versionName = envVersionName
    }

    buildTypes {
        getByName("debug") {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        getByName("release") {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures { compose = true }

    androidResources { noCompress.add("tflite") }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildToolsVersion = "36.1.0"
}

base {
    archivesName.set("ReUp-$envVersionName")
}

tasks.register("downloadCortex") {
    val modelUrl = "[https://storage.googleapis.com/download.tensorflow.org/models/tflite/text_classification/text_classification_v2.tflite](https://storage.googleapis.com/download.tensorflow.org/models/tflite/text_classification/text_classification_v2.tflite)"
    val destDir = file("src/main/assets")
    val destFile = file("$destDir/sentiment_classifier.tflite")

    doLast {
        if (!destFile.exists()) {
            println("Awaiting neural network geometry...")
            destDir.mkdirs()
            URI(modelUrl).toURL().openStream().use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            }
            println("Cortex successfully grafted.")
        } else {
            println("Mind already exists. Skipping.")
        }
    }
}

tasks.named("preBuild") { dependsOn("downloadCortex") }

dependencies {
    implementation("com.github.HereLiesAz.AzNavRail:aznavrail-updates:12.5")
    if (playUpdates.get()) implementation("com.github.HereLiesAz.AzNavRail:aznavrail-updates-play:12.5")
    implementation("androidx.core:core-ktx:1.19.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.05.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    
    implementation("org.tensorflow:tensorflow-lite-task-text:0.4.4") {
        exclude(group = "org.tensorflow", module = "tensorflow-lite")
        exclude(group = "org.tensorflow", module = "tensorflow-lite-api")
    }
    
    // Core TFLite runtime and API needed for task classification to function and for R8 to find annotations
    implementation("org.tensorflow:tensorflow-lite:2.17.0")
    implementation("org.tensorflow:tensorflow-lite-api:2.17.0")
    
    implementation("com.google.auto.value:auto-value-annotations:1.11.1")
}
