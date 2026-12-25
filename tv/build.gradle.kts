plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.karadeniz.altyazi.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.karadeniz.altyazi.tv"
        minSdk = 26
        targetSdk = 33
        // CI her derlemede artırır; uygulama yeni sürümü bu koddan anlar
        versionCode = (System.getenv("SURUM_KODU") ?: "1000").toInt()
        versionName = "0.13.0"
    }

    signingConfigs {
        create("sabit") {
            storeFile = file("../app/altyazi.keystore")
            storePassword = "altyazi123"
            keyAlias = "altyazi"
            keyPassword = "altyazi123"
        }
    }
    buildTypes {
        getByName("debug") { signingConfig = signingConfigs.getByName("sabit") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
}
