import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.zenora.music"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.zenora.music"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "2.6.0"

        // Owner-level configuration. Read from local.properties (never committed)
        // or from -Pzenora.* Gradle properties. Empty defaults keep the app
        // buildable without any credentials; features degrade with clear states.
        val localProps = Properties().apply {
            val file = rootProject.file("local.properties")
            if (file.exists()) file.inputStream().use { load(it) }
        }
        fun ownerValue(key: String): String =
            (project.findProperty(key) as String?)
                ?: localProps.getProperty(key)
                ?: ""

        buildConfigField(
            "String",
            "ZENORA_BACKEND_URL",
            "\"${ownerValue("zenora.backendUrl")}\""
        )
        buildConfigField(
            "String",
            "ZENORA_SPOTIFY_CLIENT_ID",
            "\"${ownerValue("zenora.spotifyClientId")}\""
        )
        buildConfigField(
            "String",
            "ZENORA_LASTFM_API_KEY",
            "\"${ownerValue("zenora.lastfmApiKey")}\""
        )
        buildConfigField(
            "String",
            "ZENORA_LASTFM_SECRET",
            "\"${ownerValue("zenora.lastfmSecret")}\""
        )

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/DEPENDENCIES",
                "META-INF/LICENSE*",
                "META-INF/NOTICE*"
            )
        }
    }

    testOptions {
        // Robolectric runs the Room in-memory DAO tests on the JVM.
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

// Robolectric 4.14 ships its native runtime only for x86_64 Linux and macOS
// (Intel/Apple Silicon). On Termux/aarch64 the DAO test is excluded locally;
// CI (ubuntu-latest x86_64) runs it. Room's compile-time verifier and the
// migration validator still check every query/schema on this host.
tasks.withType<Test>().configureEach {
    val os = System.getProperty("os.name").orEmpty().lowercase()
    val arch = System.getProperty("os.arch").orEmpty().lowercase()
    val robolectricNative = arch in setOf("x86_64", "amd64") ||
        (os.contains("mac") && arch in setOf("aarch64", "arm64"))
    if (!robolectricNative) {
        exclude("**/data/local/DownloadDaoTest.class")
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.animation:animation")

    implementation("com.google.android.material:material:1.12.0")

    implementation("com.google.dagger:hilt-android:2.52")
    ksp("com.google.dagger:hilt-compiler:2.52")
    implementation("androidx.hilt:hilt-navigation-compose:1.2.0")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.media3:media3-exoplayer:1.5.0")
    implementation("androidx.media3:media3-session:1.5.0")
    implementation("androidx.media3:media3-common:1.5.0")
    implementation("androidx.media3:media3-ui:1.5.0")

    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("androidx.palette:palette-ktx:1.0.0")

    // Stream resolution for the YouTube Music provider. Isolated behind
    // YouTubeMusicProvider so no other layer depends on it. v0.27.x is the
    // first line that returns full-length media URLs again: v0.25 returned no
    // audio streams at all against the current player, and bare InnerTube URLs
    // stop serving after the first megabyte.
    implementation("com.github.TeamNewPipe:NewPipeExtractor:v0.27.1")

    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    implementation("androidx.browser:browser:1.8.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
