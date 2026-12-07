plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.chaquo.python")
}

android {
    namespace = "com.daytraderdesk.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.daytraderdesk.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0-3d0f4ef"

        ndk {
            // arm64-v8a covers modern Android phones & tablets; x86_64 covers Android Studio emulators
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

chaquopy {
    defaultConfig {
        // day-trader-skill is 100% Python 3.8+ standard library — zero pip packages required
        version = "3.11"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    // Jetpack Compose UI + Material 3 + Adaptive Phone/Tablet NavigationSuiteScaffold
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.material3:material3-adaptive-navigation-suite")

    // Background polling & intraday alerts (3:55 PM ET flatten + stop/target checks)
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    // Hardware-backed Android Keystore encryption for optional Alpaca Paper API keys
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Coroutines for off-main-thread Python execution
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
