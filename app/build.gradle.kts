plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.par"
    compileSdk = 34

    defaultConfig {
        applicationId = "app.par"
        minSdk = 26
        targetSdk = 34
        // شماره‌ی ساخت GitHub = نسخه؛ برای مقایسه‌ی آپدیت
        val build = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = build
        versionName = "1.$build"
        ndk { abiFilters += "arm64-v8a" }
    }

    packaging {
        jniLibs { useLegacyPackaging = true }
    }

    // امضای ثابت: بدون اون، آپدیت روی نسخه‌ی قبلی نصب نمی‌شه
    signingConfigs {
        create("par") {
            storeFile = file("par.keystore")
            storePassword = "parpar123"
            keyAlias = "par"
            keyPassword = "parpar123"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("par")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("par")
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
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("info.guardianproject:tor-android:0.4.9.12")
    implementation("info.guardianproject:jtorctl:0.4.5.7")
    implementation("com.netzarchitekten:IPtProxy:5.10.0")
}
