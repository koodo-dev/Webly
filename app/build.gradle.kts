import com.android.build.api.variant.ApplicationAndroidComponentsExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val signingFile = providers.environmentVariable("WEBLY_KEYSTORE_FILE")
val signingStorePassword = providers.environmentVariable("WEBLY_KEYSTORE_PASSWORD")
val signingAlias = providers.environmentVariable("WEBLY_KEY_ALIAS")
val signingKeyPassword = providers.environmentVariable("WEBLY_KEY_PASSWORD")
val releaseSigning = listOf(signingFile, signingStorePassword, signingAlias, signingKeyPassword)
    .all { it.isPresent }

val buildNumber = providers.gradleProperty("buildNumber").map(String::toInt).getOrElse(0)
val appVersion = providers.gradleProperty("appVersion").get()

android {
    namespace = "com.koodo.webly"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.koodo.webly"
        minSdk = 26
        targetSdk = 37
        versionCode = 100 + buildNumber
        versionName = appVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (releaseSigning) {
            create("release") {
                storeFile = file(signingFile.get())
                storePassword = signingStorePassword.get()
                keyAlias = signingAlias.get()
                keyPassword = signingKeyPassword.get()
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.findByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/LICENSE*")
    }
}

/** Copies the unsigned :siteapp release APK (+ its placeholder icon) into Webly's assets. */
abstract class EmbedSiteTemplate : DefaultTask() {
    @get:InputFiles abstract val templateApk: ConfigurableFileCollection
    @get:InputFiles abstract val placeholderIcon: ConfigurableFileCollection
    @get:OutputDirectory abstract val outputDir: DirectoryProperty

    @TaskAction fun run() {
        val dir = outputDir.get().asFile.resolve("template").apply { deleteRecursively(); mkdirs() }
        templateApk.singleFile.copyTo(dir.resolve("siteapp.apk"), overwrite = true)
        placeholderIcon.singleFile.copyTo(dir.resolve("placeholder_icon.png"), overwrite = true)
    }
}

val siteTemplateApk = project(":siteapp").layout.buildDirectory.file("outputs/apk/release/siteapp-release-unsigned.apk")
val embedSiteTemplate = tasks.register<EmbedSiteTemplate>("embedSiteTemplate") {
    dependsOn(":siteapp:assembleRelease")
    templateApk.from(siteTemplateApk)
    placeholderIcon.from(rootProject.file("siteapp/src/main/res/drawable-nodpi/site_icon_fg.png"))
}

extensions.getByType<ApplicationAndroidComponentsExtension>().onVariants { variant ->
    variant.sources.assets?.addGeneratedSourceDirectory(embedSiteTemplate, EmbedSiteTemplate::outputDir)
}

// JVM tests run the real APK generator against the real template.
tasks.withType<Test>().configureEach {
    dependsOn(":siteapp:assembleRelease")
    systemProperty("webly.templateApk", siteTemplateApk.get().asFile.absolutePath)
    systemProperty("webly.placeholderIcon", rootProject.file("siteapp/src/main/res/drawable-nodpi/site_icon_fg.png").absolutePath)
}

dependencies {
    implementation(project(":core"))
    implementation(libs.apksig)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.swiperefreshlayout)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.extended)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)

    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.espresso.core)
    androidTestImplementation(libs.androidx.test.uiautomator)
}
