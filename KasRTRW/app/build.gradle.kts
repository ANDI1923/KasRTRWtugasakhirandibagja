plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "id.tugasakhirandi.com"
    compileSdk = 34

    defaultConfig {
        applicationId = "id.tugasakhirandi.com"
        minSdk = 29
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
        // Alamat server bawaan. Bisa diganti saat build: -PserverUrl=https://server-anda.com
        val serverUrl = (project.findProperty("serverUrl") as String?) ?: "http://127.0.0.1:3000"
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
    }

    signingConfigs {
        create("rilis") {
            storeFile = file("kasrtrw.jks")
            storePassword = "kasrtrw123"
            keyAlias = "kasrtrw"
            keyPassword = "kasrtrw123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("rilis")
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
        viewBinding = true
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.activity:activity-ktx:1.9.1")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.drawerlayout:drawerlayout:1.2.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("androidx.work:work-runtime:2.9.0")
}
