import org.gradle.api.artifacts.component.ModuleComponentIdentifier
import org.gradle.api.artifacts.result.ResolvedComponentResult
import org.gradle.api.artifacts.result.ResolvedDependencyResult
import org.gradle.api.artifacts.result.UnresolvedDependencyResult

plugins {
    id("com.android.application")
}

// Short git commit id shown on the About screen. CI passes GITHUB_SHA; local builds ask git. Both
// take the first 7 characters of the full id: `git rev-parse --short=7` can return more when 7 is
// ambiguous, and then a local or F-Droid build of the same commit would differ from CI's (#68).
val buildId: Provider<String> = providers.environmentVariable("GITHUB_SHA").orElse(
    providers.exec {
        commandLine("git", "rev-parse", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim() },
).map { it.take(7).ifEmpty { "unknown" } }

// Release version, from a vMAJOR.MINOR.PATCH tag (spec, Versioning and signing).
// versionCode = major * 1,000,000 + minor * 1,000 + patch, so it rises with the version and the same
// tag always gives the same number, which reproducible builds need.
fun versionCodeFor(tag: String): Int? {
    val match = Regex("""v(0|[1-9]\d{0,3})\.(0|[1-9]\d{0,2})\.(0|[1-9]\d{0,2})""").matchEntire(tag) ?: return null
    val (major, minor, patch) = match.destructured.toList().map { it.toInt() }
    // Android and Play cap versionCode at 2,100,000,000.
    if (major >= 2100) return null
    return (major * 1_000_000 + minor * 1_000 + patch).takeIf { it > 0 }
}

// RELEASE_TAG wins; otherwise a version tag on the checked-out commit (how F-Droid builds); otherwise
// this is a development build.
val releaseTag: String? =
    providers.environmentVariable("RELEASE_TAG").orNull?.takeIf { it.isNotBlank() }?.also {
        if (versionCodeFor(it) == null) throw GradleException("RELEASE_TAG '$it' is not vMAJOR.MINOR.PATCH.")
    } ?: providers.exec {
        commandLine("git", "tag", "--points-at", "HEAD")
        isIgnoreExitValue = true
    }.standardOutput.asText.get().lines()
        .map { it.trim() }
        .filter { versionCodeFor(it) != null }
        .maxByOrNull { versionCodeFor(it)!! }

// Release signing comes from the environment, so no key or password is ever in the repo. With none of
// these set, the release APK is simply unsigned. Setting only some of them is a mistake, so it fails.
val signingEnv: Map<String, String> = listOf(
    "RELEASE_KEYSTORE_FILE",
    "RELEASE_KEYSTORE_PASSWORD",
    "RELEASE_KEY_ALIAS",
    "RELEASE_KEY_PASSWORD",
).associateWith { providers.environmentVariable(it).orNull.orEmpty() }
val missingSigningEnv = signingEnv.filterValues { it.isEmpty() }.keys
val hasReleaseKey = missingSigningEnv.isEmpty()
if (!hasReleaseKey && missingSigningEnv.size < signingEnv.size) {
    throw GradleException("Release signing is half set up. Missing: ${missingSigningEnv.joinToString()}.")
}
// The Play bundle is built with -PplayBuild. Play's payments policy bars donation links, so that
// build hides them. The GitHub and F-Droid APK is built without it and shows them.
val playBuild = providers.gradleProperty("playBuild").isPresent
val debugSignRelease = providers.gradleProperty("debugSignRelease").isPresent
if (hasReleaseKey && debugSignRelease) {
    throw GradleException("-PdebugSignRelease can't be used while the release signing variables are set.")
}

android {
    // Matches applicationId and the source folders.
    namespace = "com.spaceklippe.printtoapp"
    // Compile against the newest stable SDK; targetSdk is raised separately, after device testing.
    compileSdk = 37

    defaultConfig {
        applicationId = "com.spaceklippe.printtoapp"
        minSdk = 26
        targetSdk = 36
        versionCode = releaseTag?.let { versionCodeFor(it) } ?: 1
        versionName = releaseTag?.removePrefix("v") ?: "dev"
        buildConfigField("String", "BUILD_ID", "\"${buildId.get()}\"")
        // Shows the repo and issue tracker links on the About screen. The repo is public.
        buildConfigField("boolean", "REPO_PUBLIC", "true")
        buildConfigField("boolean", "DONATIONS_ENABLED", (!playBuild).toString())
        // Tier 4 end-to-end test only (src/androidTest); nothing here ships in the APK.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = rootProject.file(signingEnv.getValue("RELEASE_KEYSTORE_FILE"))
                storePassword = signingEnv.getValue("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = signingEnv.getValue("RELEASE_KEY_ALIAS")
                keyPassword = signingEnv.getValue("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Local testing only: `installRelease -PdebugSignRelease` signs the shrunk release build
            // with the debug key so it can be installed on a phone. Off by default; never publish
            // a build made this way.
            if (debugSignRelease) {
                signingConfig = signingConfigs.getByName("debug")
            } else if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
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
    // AndroidX core for FileProvider. Notifications use the platform classes, since
    // NotificationCompat adds nothing above minSdk 26.
    implementation("androidx.core:core:1.19.1")
    // Material Components (Views) for the Material 3 theme and dynamic colour; approved Dec 9, 2026 (#165).
    implementation("com.google.android.material:material:1.14.0")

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
 * It fails closed (#62): a local file dependency, an unresolved dependency or an empty result fails
 * too, since none of them can be checked against the allowlist.
 */
abstract class CheckReleaseClasspath : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val allowlist: RegularFileProperty

    @get:Internal
    abstract val rootComponent: Property<ResolvedComponentResult>

    /** File names of local file dependencies (`files(...)`), which have no group:artifact. */
    @get:Input
    abstract val fileDependencies: ListProperty<String>

    @TaskAction
    fun check() {
        val allowed = allowlist.get().asFile.readLines()
            .map { it.substringBefore('#').trim() }
            .filter { it.isNotEmpty() }
            .toSet()
        val found = sortedSetOf<String>()
        val unresolved = sortedSetOf<String>()
        val seen = mutableSetOf<ResolvedComponentResult>()
        fun walk(component: ResolvedComponentResult) {
            if (!seen.add(component)) return
            (component.id as? ModuleComponentIdentifier)?.let { found += "${it.group}:${it.module}" }
            component.dependencies.forEach { dependency ->
                when (dependency) {
                    is ResolvedDependencyResult -> walk(dependency.selected)
                    is UnresolvedDependencyResult -> unresolved += dependency.attempted.displayName
                }
            }
        }
        walk(rootComponent.get())

        logger.lifecycle("Release runtime classpath:\n" + found.joinToString("\n") { "  $it" })
        val files = fileDependencies.get()
        if (files.isNotEmpty()) {
            throw GradleException(
                "Local file dependencies can't be checked against the allowlist: ${files.joinToString()}. " +
                    "Use a module dependency instead.",
            )
        }
        if (unresolved.isNotEmpty()) {
            throw GradleException("Unresolved dependencies can't be checked: ${unresolved.joinToString()}.")
        }
        if (found.isEmpty()) {
            throw GradleException("The release runtime classpath came back empty; expected at least androidx.core.")
        }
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
        // Declared after the dependencies block has run, so every file dependency is listed by now.
        val files = variant.runtimeConfiguration.allDependencies.withType(FileCollectionDependency::class.java)
            .flatMap { dependency -> dependency.files.files.map { it.name } }
        checkReleaseClasspath.configure {
            rootComponent.set(root)
            fileDependencies.set(files)
        }
    }
}

tasks.named("check") { dependsOn(checkReleaseClasspath) }
