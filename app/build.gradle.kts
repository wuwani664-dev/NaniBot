plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "dev.wuwani.nanibot"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.wuwani.nanibot"
        minSdk = 26
        targetSdk = 34
        versionCode = (System.getenv("NANI_BUILD") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "0.3." + (System.getenv("NANI_BUILD") ?: System.getenv("GITHUB_RUN_NUMBER") ?: "0") + (System.getenv("NANI_SUFFIX") ?: "")
    }

    signingConfigs {
        create("nani") {
            // Same key every build, so new APKs install over the old one
            storeFile = file("nanibot.keystore")
            storePassword = "nanibot"
            keyAlias = "nanibot"
            keyPassword = "nanibot"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfig = signingConfigs.getByName("nani")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { jniLibs.useLegacyPackaging = true }  // compress the built-in Tailscale: much smaller APK
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
}

dependencies {
    implementation(files("libs/tunnel.aar"))  // built-in Tailscale, made by tunnel/build.sh
    val bom = platform("androidx.compose:compose-bom:2024.06.00")
    implementation(bom)
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
