
plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "com.example.roman24hclock"

    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.roman24hclock"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        buildConfig = false
    }

    buildTypes {
        release {
            // WFF is a resource-only application.
            // Preserve resources consumed by the Wear OS renderer.
            optimization {
                enable = false
            }
        }
    }

    enableKotlin = false
}

dependencies {
}
