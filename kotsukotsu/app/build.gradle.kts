plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from environment variables (set by CI from repository secrets).
val releaseStoreFile: String? = System.getenv("KOTSUKOTSU_KEYSTORE_FILE")
val releaseStorePassword: String? = System.getenv("KOTSUKOTSU_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("KOTSUKOTSU_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("KOTSUKOTSU_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() && file(releaseStoreFile!!).exists() &&
    !releaseStorePassword.isNullOrBlank() && !releaseKeyAlias.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.okamejiiya.kotsukotsu"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.okamejiiya.kotsukotsu"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "2.0.0"
    }

    signingConfigs {
        // Fixed debug key committed to the repository so every CI build can be installed over the previous one.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Per-app language picker (Android 13+ system settings, and the in-app picker on older versions).
    androidResources {
        generateLocaleConfig = true
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = false
        warningsAsErrors = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.2")
    implementation("androidx.core:core-ktx:1.16.0")
    // In-app language switching (AppCompatDelegate.setApplicationLocales) that also works below Android 13
    implementation("androidx.appcompat:appcompat:1.7.1")
    // P6: home-screen widget with tap-to-complete
    implementation("androidx.glance:glance-appwidget:1.1.1")
    // P7: Google Play Billing (one-time purchase + subscriptions, restore)
    implementation("com.android.billingclient:billing-ktx:8.0.0")
    // Premium AI coach: on-device Gemini Nano through ML Kit GenAI Prompt API (nothing leaves the phone)
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta5")

    testImplementation("junit:junit:4.13.2")
    // org.json is part of Android, but the JVM unit tests need a real implementation.
    testImplementation("org.json:json:20240303")
}
