plugins {
    id("com.android.application")
}

android {
    // Package name is permanent once published on Google Play; confirm before the first release.
    namespace = "com.petervk.printtoshare"
    // Compile against the newest stable SDK; targetSdk is raised separately, after device testing.
    compileSdk = 37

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
    implementation("androidx.core:core-ktx:1.19.1")
}
