plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// AdMob app IDs are parsed from core/AdPolicy.kt (AdIds) — the single
// source of truth — so the manifest placeholder can never drift from
// the Kotlin ad-unit config. Debug = Google TEST app ID (never test
// with real ads: invalid traffic can limit/ban the AdMob account);
// release = the real app ID.
val adPolicySource = file(
    "src/main/java/com/xanforge/forgebrowser/core/AdPolicy.kt",
).readText()
fun adIdConstant(name: String): String =
    Regex("const val $name = \"(ca-app-pub-[^\"]+)\"")
        .find(adPolicySource)?.groupValues?.get(1)
        ?: error("AdIds.$name not found in AdPolicy.kt")
val admobAppIdReal = adIdConstant("APP_ID")
val admobAppIdTest = adIdConstant("APP_ID_TEST")

android {
    namespace = "com.xanforge.forgebrowser"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.xanforge.forgebrowser"
        // Android 8.0+: covers the low/mid-range phones this targets
        // (developed with the Infinix SMART 8 class of device in mind).
        minSdk = 26
        targetSdk = 34
        versionCode = 12
        versionName = "0.4.0"
    }

    buildFeatures {
        buildConfig = true
    }

    buildTypes {
        debug {
            // Google TEST AdMob app ID in debug — never test with real ads.
            manifestPlaceholders["admobAppId"] = admobAppIdTest
        }
        release {
            manifestPlaceholders["admobAppId"] = admobAppIdReal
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
