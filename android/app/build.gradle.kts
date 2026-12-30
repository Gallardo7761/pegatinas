plugins {
    id("com.android.application")
}

android {
    namespace = "es.killobyte.pegatinas"
    compileSdk = 37

    defaultConfig {
        applicationId = "es.killobyte.pegatinas"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "API_URL", "\"https://pegatinas.killobyte.es/api\"")
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
