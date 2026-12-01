plugins {
    id("com.android.application")
}

android {
    // Package name is permanent once published on Google Play; confirm before the first release.
    namespace = "com.petervk.printtoshare"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.petervk.printtoshare"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

dependencies {
    // AndroidX only: FileProvider and NotificationCompat live in core.
    // 1.17.0 is the newest that builds against compileSdk 36; 1.18+ needs compileSdk 36.1.
    implementation("androidx.core:core-ktx:1.17.0")
}
