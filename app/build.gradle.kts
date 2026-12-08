plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Cheia de release vine din variabile de mediu (în CI din secrete GitHub).
// Fără ele, release-ul e semnat cu cheia de debug, ca să rămână buildable local.
val releaseKeystorePath: String? = System.getenv("SSCANER_KEYSTORE_PATH")

android {
    namespace = "ro.sorin.sscaner"
    compileSdk = 36

    defaultConfig {
        applicationId = "ro.sorin.sscaner"
        minSdk = 26
        targetSdk = 36
        // Trebuie să crească la fiecare build distribuit, altfel Android nu acceptă update-ul.
        versionCode = (project.findProperty("versionCode") as String?)?.toIntOrNull() ?: 1
        versionName = "1.0.0"
    }

    signingConfigs {
        if (releaseKeystorePath != null) {
            create("release") {
                storeFile = file(releaseKeystorePath)
                storePassword = System.getenv("SSCANER_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SSCANER_KEY_ALIAS")
                keyPassword = System.getenv("SSCANER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (releaseKeystorePath != null) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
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
    }
}

dependencies {
    implementation("com.google.zxing:core:3.5.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    // Scanner cu detectare automată a marginilor și corecția perspectivei
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0-beta1")

    // Unirea PDF-urilor când adaugi pagini la un document existent
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")

    // OCR pentru căutarea după conținutul documentelor
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // Blocarea aplicației cu amprenta
    implementation("androidx.biometric:biometric:1.1.0")

    // Memento zilnic pentru documentele cu termen de expirare
    implementation("androidx.work:work-runtime-ktx:2.10.0")
}
