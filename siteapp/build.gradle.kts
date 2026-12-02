plugins {
    alias(libs.plugins.android.application)
}

// Template for the standalone per-site apps. Webly embeds the unsigned release APK and,
// on the phone, patches its package name / label / version, swaps the icon, adds the site's
// settings (assets/site.json) and signs it.
android {
    namespace = "com.koodo.weblysite"
    compileSdk = 37

    defaultConfig {
        // Replaced on the device. Must not be a prefix of any code package.
        applicationId = "com.koodo.weblytemplate"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            // Keep the placeholder icon byte-identical so Webly can find and replace it.
            isCrunchPngs = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":core"))

    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
