plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.dianet.networkprint"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dianet.networkprint"
        minSdk = 24
        targetSdk = 35
        versionCode = (System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1)
        versionName = "1.1.0"
    }


    signingConfigs {
        // Same key for CI and local builds => updates install over the old version and keep all data,
        // and the three apps share the signature permission. See docs/SIGNING.md
        create("diams") {
            val path = System.getenv("DIAMS_KEYSTORE_PATH") ?: (project.findProperty("DIAMS_KEYSTORE_PATH") as String?)
            if (path != null && file(path).exists()) {
                storeFile = file(path)
                storePassword = System.getenv("DIAMS_KEYSTORE_PASSWORD") ?: (project.findProperty("DIAMS_KEYSTORE_PASSWORD") as String?)
                keyAlias = System.getenv("DIAMS_KEY_ALIAS") ?: (project.findProperty("DIAMS_KEY_ALIAS") as String?) ?: "diams"
                keyPassword = System.getenv("DIAMS_KEY_PASSWORD") ?: (project.findProperty("DIAMS_KEY_PASSWORD") as String?)
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (signingConfigs.getByName("diams").storeFile != null) signingConfig = signingConfigs.getByName("diams")
        }
        getByName("release") {
            if (signingConfigs.getByName("diams").storeFile != null) signingConfig = signingConfigs.getByName("diams")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation(project(":core-database"))
    implementation(project(":core-mikrotik-v6"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.zxing.core)
}