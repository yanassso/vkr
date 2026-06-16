plugins {
    id("com.android.application")
}

android {
    namespace = "com.example.smartforma"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.example.smartforma"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    configurations {
        all {
            exclude(group = "com.android.support", module = "support-compat")
            exclude(group = "com.android.support", module = "support-core-ui")
            exclude(group = "com.android.support", module = "support-core-utils")
            exclude(group = "com.android.support", module = "support-fragment")
            exclude(group = "com.android.support", module = "support-annotations")
        }
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.10.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")

    // Material Calendar View
    implementation("com.kizitonwose.calendar:view:2.4.0")

    // Retrofit
    implementation("com.squareup.retrofit2:retrofit:2.9.0")
    implementation("com.squareup.retrofit2:converter-gson:2.9.0")

    // OkHttp
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Gson
    implementation("com.google.code.gson:gson:2.10.1")
}