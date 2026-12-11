import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

/**
 * Signing keys are not part of the source code. Each edition reads its key from
 * signing/<edition>.properties (storeFile, storePassword, keyAlias, keyPassword) when that file
 * exists; without it the release APK is built unsigned.
 */
fun signingProps(edition: String) = Properties().apply {
    val f = rootProject.file("signing/$edition.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "lu.fgfc.jobs"
    compileSdk = 36

    defaultConfig {
        applicationId = "unofficial.fgfc.jobs"
        minSdk = 26
        targetSdk = 36
        versionCode = 3
        versionName = "3.0.0"
    }

    signingConfigs {
        listOf("github").forEach { edition ->
            val p = signingProps(edition)
            if (p.getProperty("storeFile") != null) {
                create(edition) {
                    storeFile = rootProject.file(p.getProperty("storeFile"))
                    storePassword = p.getProperty("storePassword")
                    keyAlias = p.getProperty("keyAlias")
                    keyPassword = p.getProperty("keyPassword")
                    enableV1Signing = true
                    enableV2Signing = true
                    enableV3Signing = true
                }
            }
        }
    }

    flavorDimensions += "edition"
    productFlavors {
        create("github") {
            dimension = "edition"
            applicationId = "unofficial.fgfc.jobs"
            resValue("string", "app_name", "FGFC")
            buildConfigField("String", "APP_NAME", "\"FGFC\"")
            buildConfigField("String", "DEFAULT_LANGUAGE", "\"en\"")
            buildConfigField("boolean", "ASK_LANGUAGE_ON_FIRST_START", "true")
            signingConfigs.findByName("github")?.let { signingConfig = it }
        }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/DEPENDENCIES",
                "/META-INF/LICENSE*",
                "/META-INF/NOTICE*"
            )
        }
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.jvmArgs(
                "--add-opens=java.base/java.io=ALL-UNNAMED",
                "--add-opens=java.base/java.lang=ALL-UNNAMED",
                "--add-opens=java.base/java.util=ALL-UNNAMED",
                "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
                "--add-opens=java.base/sun.nio.ch=ALL-UNNAMED"
            )
            it.maxHeapSize = "2g"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
        freeCompilerArgs.add("-Xjvm-default=all")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

configurations.configureEach {
    resolutionStrategy {
        // Keep AndroidX on releases that still support compileSdk 36 (Android 16).
        force(
            "androidx.lifecycle:lifecycle-runtime-ktx:2.9.4",
            "androidx.lifecycle:lifecycle-runtime:2.9.4",
            "androidx.lifecycle:lifecycle-runtime-compose:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel-ktx:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4",
            "androidx.lifecycle:lifecycle-viewmodel-savedstate:2.9.4",
            "androidx.lifecycle:lifecycle-common:2.9.4",
            "androidx.lifecycle:lifecycle-livedata-core:2.9.4",
            "androidx.lifecycle:lifecycle-process:2.9.4",
            "androidx.lifecycle:lifecycle-service:2.9.4"
        )
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.05.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")

    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    ksp("androidx.room:room-compiler:2.8.5")

    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("androidx.documentfile:documentfile:1.1.0")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.23.2")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jsoup:jsoup:1.23.2")
    // UI smoke test of the whole app on the JVM (Robolectric, Android 16 / API 36).
    testImplementation("org.robolectric:robolectric:4.17")
    testImplementation("androidx.test:core-ktx:1.7.0")
    testImplementation("androidx.test.ext:junit-ktx:1.3.0")
    testImplementation("androidx.work:work-testing:2.11.2")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
