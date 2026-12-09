plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "de.playground.einhornrechnen"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.playground.einhornrechnen"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Zum einfachen Installieren wird auch der Release-Build mit dem Debug-Key signiert.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

android.testOptions.unitTests.isIncludeAndroidResources = true

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}

// Screenshot-Test (optional): Robolectric-Image lokal bereitstellen mit -ProbolectricDir=<ordner>
tasks.withType<Test>().configureEach {
    testLogging { showStandardStreams = true }
    (project.findProperty("robolectricDir") as String?)?.let {
        systemProperty("robolectric.offline", "true")
        systemProperty("robolectric.dependency.dir", it)
    }
    systemProperty("shotDir", layout.buildDirectory.dir("shots").get().asFile.absolutePath)
}
