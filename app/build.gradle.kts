import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

/*
 * Release signing. The key lives OUTSIDE the repo; point to it with either
 *   - keystore.properties in the project root (git-ignored), see keystore.properties.example, or
 *   - env vars TEMPO_KEYSTORE / TEMPO_KEYSTORE_PASSWORD.
 * Release builds refuse to run without it, so an APK is never signed with a throwaway key.
 */
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val keystorePath: String? = signing.getProperty("storeFile") ?: System.getenv("TEMPO_KEYSTORE")
val keystorePassword: String? = signing.getProperty("storePassword") ?: System.getenv("TEMPO_KEYSTORE_PASSWORD")
val hasReleaseKey = keystorePath != null && keystorePassword != null && file(keystorePath).exists()

android {
    namespace = "app.tempotimer"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.tempotimer"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "1.15"
    }

    signingConfigs {
        if (hasReleaseKey) create("release") {
            storeFile = file(keystorePath!!)
            storePassword = keystorePassword
            keyAlias = signing.getProperty("keyAlias") ?: "tempo-timer"
            keyPassword = keystorePassword // PKCS12: key and store share one password
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseKey) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // Room writes its schema here so database migrations can be tested against real history.
    // Robolectric tests read assets from the variant under test, so the schemas go in debug only
    // (never in the release APK).
    sourceSets { getByName("debug").assets.srcDir("$projectDir/schemas") }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.systemProperty("roborazzi.test.record", "true") }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.06.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    // Workout logger database
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    ksp("androidx.room:room-compiler:2.7.2")
    testImplementation("androidx.room:room-testing:2.7.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("junit:junit:4.13.2")
    // Screenshot tests: render Compose screens on the JVM (no emulator needed).
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.43.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.43.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Unit + screenshot tests run against the debug variant only (the Compose test
// activity is debug-only), so `./gradlew test` stays green.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

androidComponents {
    beforeVariants(selector().withBuildType("release")) { it.enableUnitTest = false }
}

// Fail loudly instead of producing an unsigned APK or one with the wrong key.
tasks.configureEach {
    if (name == "assembleRelease" || name == "packageRelease") {
        doFirst {
            if (!hasReleaseKey) throw GradleException(
                "Release signing key not found. Create keystore.properties (see keystore.properties.example) " +
                    "or set TEMPO_KEYSTORE and TEMPO_KEYSTORE_PASSWORD. Expected certificate SHA-256: " +
                    "5A:C8:B0:D9:10:71:CB:85:40:3B:B4:91:BC:C3:42:FA:C9:5B:69:C0:CF:F1:81:4D:51:A0:73:31:3B:92:29:04",
            )
        }
    }
}
