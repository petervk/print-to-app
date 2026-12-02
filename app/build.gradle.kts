import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult

plugins {
    id("com.android.application")
}

// Short git commit id shown on the About screen. CI passes GITHUB_SHA; local builds ask git.
// Issue #15 replaces this with the tag-derived version plumbing; keep the BUILD_ID field name.
val buildId: Provider<String> = providers.environmentVariable("GITHUB_SHA").map { it.take(7) }.orElse(
    providers.exec {
        commandLine("git", "rev-parse", "--short=7", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim().ifEmpty { "unknown" } },
)

android {
    // Package name is permanent once published on Google Play; confirm before the first release.
    namespace = "com.petervk.printtoshare"
    // Compile against the newest stable SDK; targetSdk is raised separately, after device testing.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.spaceklippe.printtoapp"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        buildConfigField("String", "BUILD_ID", "\"${buildId.get()}\"")
        // Flip to true when the repository goes public (M6): the About screen then shows the repo and
        // issue tracker links. While the repo is private they would only lead to a 404.
        buildConfigField("boolean", "REPO_PUBLIC", "false")
        // Tier 4 end-to-end test only (src/androidTest); nothing here ships in the APK.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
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

    // Lint errors fail the build, in CI and locally; warnings are reported only.
    lint {
        abortOnError = true
        checkReleaseBuilds = true
    }

    testOptions {
        // Robolectric needs the merged manifest and resources (FileProvider paths, layouts, strings).
        unitTests.isIncludeAndroidResources = true
        // Full stack traces for failing tests in the console, so CI logs alone explain a failure.
        unitTests.all {
            it.testLogging {
                events("failed")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }
        // Turns the device's animation scales off for connected tests. Emulator only: it can leave a real phone with animations off.
        animationsDisabled = true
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

    // Test-only libraries, approved Dec 1, 2026. They never reach the release APK;
    // checkReleaseClasspath fails the build if one does.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.18.1")
    androidTestImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.4.1")
}

/**
 * Policy check (spec, Testing tier 1): fails if the release runtime classpath contains any library
 * outside release-classpath-allowlist.txt, so a test library or SDK can never ship in the APK.
 */
abstract class CheckReleaseClasspath : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val allowlist: RegularFileProperty

    @get:Internal
    abstract val rootComponent: Property<ResolvedComponentResult>

    @TaskAction
    fun check() {
        val allowed = allowlist.get().asFile.readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        val found = sortedSetOf<String>()
        val seen = mutableSetOf<ResolvedComponentResult>()
        fun walk(component: ResolvedComponentResult) {
            if (!seen.add(component)) return
            (component.id as? ModuleComponentIdentifier)?.let { found += "${it.group}:${it.module}" }
            component.dependencies.filterIsInstance<ResolvedDependencyResult>().forEach { walk(it.selected) }
        }
        walk(rootComponent.get())

        logger.lifecycle("Release runtime classpath:\n" + found.joinToString("\n") { "  $it" })
        val extra = found - allowed
        if (extra.isNotEmpty()) {
            throw GradleException(
                "Not in app/release-classpath-allowlist.txt: ${extra.joinToString()}. " +
                    "Only androidx.core and its dependencies may ship; test libraries must be test-only.",
            )
        }
    }
}

val checkReleaseClasspath = tasks.register<CheckReleaseClasspath>("checkReleaseClasspath") {
    group = "verification"
    description = "Fails if the release runtime classpath has a library outside the allowlist."
    allowlist.set(layout.projectDirectory.file("release-classpath-allowlist.txt"))
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        val root = variant.runtimeConfiguration.incoming.resolutionResult.rootComponent
        checkReleaseClasspath.configure { rootComponent.set(root) }
    }
}

tasks.named("check") { dependsOn(checkReleaseClasspath) }
