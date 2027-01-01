// Tiny program that the NETTV Remote app copies to the TV box and runs there with app_process.
// It is packaged as an APK only because that is the easiest way to get a .dex; it is never installed.
plugins {
    id("com.android.application")
}

android {
    namespace = "com.shizuku.nettvremote.helper"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shizuku.nettvremote.helper"
        // Keeps the dex format readable by the box's old Android (7.1 on the white p212 box).
        minSdk = 21
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles("proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}
