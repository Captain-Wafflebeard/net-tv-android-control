plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.shizuku.nettvremote"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shizuku.nettvremote"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
        // Fixed address of the box, set in gradle.properties. Empty = ask on first start.
        buildConfigField("String", "BOX_IP", "\"${providers.gradleProperty("nettv.boxIp").getOrElse("").trim()}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Signed with the debug key so the release APK can be sideloaded directly.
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
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Bundle the program that runs on the TV box (see :helper) as assets/helper.jar.
val helperAssets = layout.buildDirectory.dir("generated/helperAssets")
val bundleHelper by tasks.registering(Copy::class) {
    dependsOn(":helper:assembleRelease")
    from(project(":helper").layout.buildDirectory.dir("outputs/apk/release")) {
        include("*.apk")
        rename { "helper.jar" }
    }
    into(helperAssets)
}
android.sourceSets["main"].assets.srcDir(helperAssets)
tasks.named("preBuild") { dependsOn(bundleHelper) }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.compose.ui:ui-tooling-preview")

    testImplementation("junit:junit:4.13.2")
}
