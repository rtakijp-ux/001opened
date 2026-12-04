import java.net.URI

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from environment variables (set by CI from repository secrets).
val releaseStoreFile: String? = System.getenv("MDNOTE_KEYSTORE_FILE")
val releaseStorePassword: String? = System.getenv("MDNOTE_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("MDNOTE_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("MDNOTE_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() && file(releaseStoreFile!!).exists() &&
    !releaseStorePassword.isNullOrBlank() && !releaseKeyAlias.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()

// P9: KaTeX and mermaid are downloaded from the npm registry at build time (pinned versions)
// and packed as assets, so the repository stays small and the app works offline.
val katexVersion = "0.19.1"
val mermaidVersion = "12.3.0"
val vendorDir = layout.buildDirectory.dir("generated/vendorAssets")
val vendorCache = layout.buildDirectory.dir("vendorDownloads")

val fetchVendorAssets by tasks.registering {
    description = "Downloads KaTeX and mermaid for offline math / diagram rendering."
    inputs.property("katex", katexVersion)
    inputs.property("mermaid", mermaidVersion)
    outputs.dir(vendorDir)
    doLast {
        val cache = vendorCache.get().asFile.apply { mkdirs() }
        fun download(name: String, version: String): File {
            val f = File(cache, "$name-$version.tgz")
            if (!f.exists() || f.length() == 0L) {
                URI("https://registry.npmjs.org/$name/-/$name-$version.tgz").toURL().openStream().use { ins ->
                    f.outputStream().use { ins.copyTo(it) }
                }
            }
            return f
        }
        val out = vendorDir.get().asFile
        out.deleteRecursively()
        val katex = download("katex", katexVersion)
        project.copy {
            from(project.tarTree(project.resources.gzip(katex))) {
                include("package/dist/katex.min.js", "package/dist/katex.min.css", "package/dist/contrib/auto-render.min.js", "package/dist/fonts/*.woff2")
                eachFile { path = path.removePrefix("package/dist/") }
                includeEmptyDirs = false
            }
            into(File(out, "vendor/katex"))
        }
        val mermaid = download("mermaid", mermaidVersion)
        project.copy {
            from(project.tarTree(project.resources.gzip(mermaid))) {
                include("package/dist/mermaid.min.js", "package/LICENSE")
                eachFile { path = path.removePrefix("package/dist/").removePrefix("package/") }
                includeEmptyDirs = false
            }
            into(File(out, "vendor/mermaid"))
        }
    }
}

android {
    namespace = "com.okamejiiya.mdnote"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.okamejiiya.mdnote"
        minSdk = 26
        targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt() + 100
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

    sourceSets {
        getByName("main").assets.srcDir(vendorDir)
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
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

tasks.named("preBuild") { dependsOn(fetchVendorAssets) }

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
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.2")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    testImplementation("junit:junit:4.13.2")
    // org.json is part of Android, but the JVM unit tests need a real implementation.
    testImplementation("org.json:json:20240303")
}
