import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing is read from a properties file OUTSIDE the repository,
// pointed to by the DUSTSPEAK_SIGNING_PROPERTIES environment variable.
// The keystore and its passwords are never committed.
val releaseSigning = Properties().apply {
    val path = System.getenv("DUSTSPEAK_SIGNING_PROPERTIES")
    if (path != null && file(path).exists()) {
        FileInputStream(file(path)).use { load(it) }
    }
}

android {
    namespace = "com.dustan.speak"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dustan.speak"
        minSdk = 26
        targetSdk = 35
        versionCode = 10023
        versionName = "1.0.23"
    }

    signingConfigs {
        create("release") {
            val store = releaseSigning.getProperty("storeFile")
            if (store != null) {
                storeFile = file(store)
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (releaseSigning.getProperty("storeFile") != null) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
        debug {
            isMinifyEnabled = false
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
        // UpdateChecker reads VERSION_NAME / VERSION_CODE from
        // here instead of a hard-coded fallback string.
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    testImplementation("junit:junit:4.13.2")
}
