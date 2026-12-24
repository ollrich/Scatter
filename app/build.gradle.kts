import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Signing wird aus vier Umgebungsvariablen gespeist, die die CI setzt (CLAUDE.md / §9.2).
// Fehlen sie (lokaler Build), bleibt die Release-APK unsigniert — der Build darf NICHT scheitern.
val signingStoreFile: String? = System.getenv("SIGNING_STORE_FILE")

android {
    namespace = "app.scatterto"
    compileSdk = 37

    defaultConfig {
        applicationId = "app.scatterto"
        minSdk = 34
        targetSdk = 35
        versionCode = 39
        versionName = "1.1.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (signingStoreFile != null) {
            create("release") {
                storeFile = file(signingStoreFile)
                storePassword = System.getenv("SIGNING_STORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 an (weicht bewusst von §12.3 Nr. 3 ab, entschieden 2026-07-17): ohne Shrinking
            // wiegt die APK 49 MiB, mit 3,5 — fast alles davon sind ungenutzte Icons aus
            // material-icons-extended, das seine ~11.400 Vektoren als Bytecode mitbringt.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // null, wenn die Signing-Env-Variablen fehlen -> unsignierte APK statt Build-Abbruch.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // Die JVM-Tests laufen gegen leere Android-Klassen: null statt Ausnahme.
        unitTests.isReturnDefaultValues = true
    }

    buildFeatures {
        compose = true
        buildConfig = true // für BuildConfig.DEBUG (OkHttp-Logging nur im Debug-Build)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.security.crypto)

    implementation(libs.retrofit)
    implementation(libs.retrofit.serialization)
    implementation(platform(libs.okhttp.bom))
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.jsoup)
    implementation(libs.coil.compose)
    // Coil 3: Netzwerk-Loading steckt nicht mehr im Kern — ohne dieses Artefakt lädt AsyncImage
    // keine https-Bilder (Avatare, Karten-Thumbnail).
    implementation(libs.coil.network.okhttp)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)

    debugImplementation(libs.androidx.ui.tooling)
}
