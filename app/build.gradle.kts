import java.util.Properties
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
// Dedicated release signing key, kept OUTSIDE any repo in <project>/keystore/
// (backed up to the user's private App-Keystores repo, TechKura/ folder).
// Same package + same key every release => updates install over the old app.
val keystorePropsFile = rootProject.file("keystore/keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystorePropsFile.exists() &&
    rootProject.file("keystore/${keystoreProps.getProperty("storeFile", "")}").exists()
val appId = "com.arybishal.techkura"
android {
    namespace = appId
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = appId
        minSdk = 26
        targetSdk = 35
        // arm64 phones + x86_64 emulators (LDPlayer): sherpa-onnx voice libs
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
        versionCode = 18
        versionName = "2.2.2"
    }
    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                storeFile = rootProject.file("keystore/${keystoreProps.getProperty("storeFile")}")
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
        }
    }
    lint { checkReleaseBuilds = false; abortOnError = false }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }

    buildFeatures { compose = true; buildConfig = true }
    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
        jniLibs { useLegacyPackaging = true }
    }
}
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.08.00")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3:1.5.0-alpha26")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    // sherpa-onnx 1.12.23 classes (Apache-2.0) + native libs in jniLibs
    // (arm64-v8a + x86_64 only, extracted from the official AAR);
    // commons-compress (Apache-2.0) extracts downloaded voice packs.
    implementation(files("libs/sherpa-onnx-1.12.23-classes.jar"))
    implementation(files("libs/commons-compress-1.26.2.jar"))
    // commons-compress runtime deps — MUST be implementation, not just in libs/
    // (v1.4.2 shipped the jars in the repo but never linked them -> NoClassDefFoundError)
    implementation(files("libs/commons-io-2.16.1.jar"))
    implementation(files("libs/commons-lang3-3.14.0.jar"))
    // Kyant0 AndroidLiquidGlass Backdrop 2.0.2 (Apache-2.0), vendored AARs
    // from Maven Central (io.github.kyant0:backdrop-android:2.0.2 +
    // shapes-android:1.2.1) — offline mirror has no kyant artifacts.
    implementation(files("libs/backdrop-android-2.0.2.aar"))
    implementation(files("libs/shapes-android-1.2.1.aar"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
tasks.withType<JavaCompile>().configureEach { options.isFork = false }

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
