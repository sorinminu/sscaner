plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "ro.sorin.sscaner"
    compileSdk = 35

    defaultConfig {
        applicationId = "ro.sorin.sscaner"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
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
}
