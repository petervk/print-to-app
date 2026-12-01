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
            // Local testing only: `installRelease -PdebugSignRelease` signs the shrunk release build
            // with the debug key so it can be installed on a phone. Off by default; never publish
            // a build made this way.
            if (providers.gradleProperty("debugSignRelease").isPresent) {
                signingConfig = signingConfigs.getByName("debug")
            }
        }
    }

    // F-Droid and GitHub Releases ship APKs and want reproducible builds, so leave out the
    // signed dependency list there. Play bundles keep it: Play uses it for SDK warnings.
    dependenciesInfo {
        includeInApk = false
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
    // AndroidX only, and only for FileProvider. Notifications use the platform classes,
    // since NotificationCompat adds nothing above minSdk 26.
    implementation("androidx.core:core:1.19.1")
}
