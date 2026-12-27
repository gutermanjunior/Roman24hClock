plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.roman24hclock.provider"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.example.roman24hclock.provider"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":solar-engine"))
    implementation(libs.wear.complications.data.source.ktx)
    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
