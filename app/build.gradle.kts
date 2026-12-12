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
        versionCode = 10
        versionName = "0.3.7"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // Google TEST AdMob app ID in debug — never test with real ads.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        }
        release {
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3099958969351774~8644978320"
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
    // Google Mobile Ads (AdMob) + UMP consent. Debug builds use Google
    // TEST ad units/app ID (see Ads.kt / core/AdIds); release uses the
    // real units. SDK pulls AndroidX transitively.
    implementation("com.google.android.gms:play-services-ads:23.6.0")
    implementation("com.google.android.ump:user-messaging-platform:3.1.0")
    testImplementation("junit:junit:4.13.2")
}
