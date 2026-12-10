plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "de.playground.rezepte"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.playground.rezepte"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    // Fester Signierschlüssel (aus dem GitHub-Secret REZEPTE_KEYSTORE_B64, siehe README):
    // nur mit gleichem Schlüssel lässt sich eine neue Version über die alte installieren – die Daten bleiben.
    val keystore = System.getenv("REZEPTE_KEYSTORE_FILE")?.let(::file)?.takeIf { it.exists() }
    signingConfigs {
        if (keystore != null) {
            create("fixed") {
                storeFile = keystore
                storePassword = System.getenv("REZEPTE_KEYSTORE_PASSWORD") ?: "rezepte"
                keyAlias = "rezepte"
                keyPassword = System.getenv("REZEPTE_KEYSTORE_PASSWORD") ?: "rezepte"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Ohne festen Schlüssel: Debug-Key (dann muss die alte Version vor dem Update deinstalliert werden).
            signingConfig = signingConfigs.findByName("fixed") ?: signingConfigs.getByName("debug")
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("org.jsoup:jsoup:1.20.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Test>().configureEach {
    testLogging { events("passed", "failed"); showStandardStreams = true }
}
