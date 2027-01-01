plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The permanent signing key. GitHub Actions provides it from the repository's secrets; see the
// README. Without it the APK is signed with this computer's debug key, which installs fine but
// can't update an app that was signed with another key.
val permanentKey = providers.environmentVariable("NETTV_KEYSTORE").orNull?.takeIf { it.isNotBlank() }

android {
    namespace = "com.shizuku.nettvremote"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.shizuku.nettvremote"
        minSdk = 26
        targetSdk = 35
        // Goes up with every build on GitHub, so that Android accepts a newer one as an update.
        versionCode = providers.environmentVariable("NETTV_VERSION_CODE").orNull?.toIntOrNull() ?: 2
        versionName = "2.0"
        // Fixed address of the box, set in gradle.properties. Empty = ask on first start.
        buildConfigField("String", "BOX_IP", "\"${providers.gradleProperty("nettv.boxIp").getOrElse("").trim()}\"")
    }

    signingConfigs {
        if (permanentKey != null) {
            create("permanent") {
                storeFile = file(permanentKey)
                storePassword = providers.environmentVariable("NETTV_KEYSTORE_PASSWORD").orNull
                keyAlias = "nettv"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName(if (permanentKey != null) "permanent" else "debug")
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
