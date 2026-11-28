// Horizon Home. The launcher's own screens are plain Java views (src/); the CloudStream extension pages, the
// title page with its sources, the ExoPlayer player and Live TV are Kotlin + Compose (kotlin/), built on
// CloudStream's library (:cs-library) so real .cs3 extensions load and run here.
plugins {
    id("com.android.application")
    kotlin("android")
    kotlin("plugin.compose")
}

android {
    namespace = "com.horizon.home"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.horizon.home"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("VERSION_CODE") ?: "17").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "4.0"
    }

    sourceSets["main"].apply {
        manifest.srcFile("AndroidManifest.xml")
        java.srcDirs("src", "kotlin")
        res.srcDirs("res")
    }

    // The same key as the old build.sh, so this build installs over the one already on the projector.
    signingConfigs {
        create("kit") {
            storeFile = file(System.getenv("KEYSTORE") ?: "kit.keystore")
            storePassword = System.getenv("KEYSTORE_PASS") ?: "horizonkit"
            keyAlias = System.getenv("KEY_ALIAS") ?: "horizon"
            keyPassword = System.getenv("KEYSTORE_PASS") ?: "horizonkit"
        }
    }

    buildTypes {
        release {
            // Extensions call into the library, Jackson, OkHttp, jsoup, Rhino… by name: nothing may be renamed.
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("kit")
        }
        debug { signingConfig = signingConfigs.getByName("kit") }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures { compose = true }

    lint { abortOnError = false; checkReleaseBuilds = false }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module", "META-INF/versions/**", "META-INF/DEPENDENCIES",
            "META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/INDEX.LIST")
        jniLibs.useLegacyPackaging = true
        jniLibs.pickFirsts += setOf("**/libc++_shared.so")
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
        optIn.addAll("com.lagradost.cloudstream3.InternalAPI", "com.lagradost.cloudstream3.Prerelease")
    }
}

dependencies {
    implementation(project(":cs-library"))
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs_nio:2.1.5")

    implementation(platform("androidx.compose:compose-bom:2026.03.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.core:core-ktx:1.18.0")

    // Libraries the official CloudStream app ships, which extensions are compiled against and expect at runtime.
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.preference:preference-ktx:1.2.1")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:2.10.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.10.0")
    implementation("androidx.navigation:navigation-fragment-ktx:2.9.8")
    implementation("androidx.navigation:navigation-ui-ktx:2.9.8")
    implementation("androidx.palette:palette-ktx:1.0.0")
    implementation("androidx.work:work-runtime-ktx:2.11.2")
    implementation("com.github.albfernandez:juniversalchardet:2.5.0")
    implementation("com.google.code.gson:gson:2.11.0")
    implementation("me.xdrop:fuzzywuzzy:1.4.0")
    implementation("org.conscrypt:conscrypt-android") { version { strictly("2.5.2") } }
    implementation("app.cash.zipline:zipline-android:1.27.0")

    // Posters and backdrops on the extension pages.
    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")

    // The player: ExoPlayer (Media3), what the official CloudStream app uses, so sources play as extensions expect.
    val media3 = "1.11.1"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-datasource-okhttp:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    // FFmpeg audio decoders (Dolby Digital Plus, DTS, TrueHD) for projectors without their own.
    implementation("io.github.anilbeesetti:nextlib-media3ext:$media3-0.19.0")
}
