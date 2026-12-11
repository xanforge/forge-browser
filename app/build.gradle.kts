plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.xanforge.forgebrowser"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.xanforge.forgebrowser"
        // Android 8.0+: covers the low/mid-range phones this targets
        // (developed with the Infinix SMART 8 class of device in mind).
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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

dependencies {
    // Deliberately minimal: no AndroidX in the MVP shell. The download /
    // media core is pure Kotlin; only tests need JUnit.
    testImplementation("junit:junit:4.13.2")
}
