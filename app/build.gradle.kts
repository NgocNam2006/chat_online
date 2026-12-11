plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.calendar.io"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.calendar.io"
        minSdk = 26
        targetSdk = 34
        versionCode = 18
        versionName = "7.4.0"

        // Lấy key từ biến môi trường khi build trên GitHub Actions
        val firebaseApiKey = (System.getenv("FIREBASE_API_KEY") ?: "")
            .trim()
            .replace("\"", "\\\"")
        buildConfigField("String", "FIREBASE_API_KEY", "\"$firebaseApiKey\"")

        val smtpEmail = (System.getenv("SMTP_EMAIL") ?: "Nam858307@gmail.com")
            .trim()
            .replace("\"", "\\\"")
        val smtpAppPassword = (System.getenv("SMTP_APP_PASSWORD") ?: "")
            .trim()
            .replace("\"", "\\\"")
        buildConfigField("String", "SMTP_EMAIL", "\"$smtpEmail\"")
        buildConfigField("String", "SMTP_APP_PASSWORD", "\"$smtpAppPassword\"")

        vectorDrawables {
            useSupportLibrary = true
        }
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
        buildConfig = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("io.coil-kt:coil-compose:2.6.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

    // Firebase Online Backend (Auth + Cloud Firestore)
    implementation(platform("com.google.firebase:firebase-bom:32.7.4"))
    implementation("com.google.firebase:firebase-auth-ktx")
    implementation("com.google.firebase:firebase-firestore-ktx")
}
