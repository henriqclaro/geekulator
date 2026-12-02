import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val versionPropsFile = rootProject.file("../version.properties")
val versionProps = Properties().apply {
    check(versionPropsFile.exists()) {
        "Missing centralized version file: ${versionPropsFile.absolutePath}"
    }
    versionPropsFile.inputStream().use(::load)
}
val appVersionMajor = versionProps.getProperty("VERSION_MAJOR").trim().toInt()
val appVersionMinor = versionProps.getProperty("VERSION_MINOR").trim().toInt()
val appVersionPatch = versionProps.getProperty("VERSION_PATCH").trim().toInt()
val appVersionCode = versionProps.getProperty("VERSION_CODE")?.trim()?.toInt()
    ?: (appVersionMajor * 10000 + appVersionMinor * 100 + appVersionPatch)
val appVersionName = "$appVersionMajor.$appVersionMinor.$appVersionPatch"
val appVersionChannel = versionProps.getProperty("VERSION_CHANNEL", "stable").trim()

android {
    namespace = "com.geekulator.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.geekulator.app"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName

        buildConfigField("int", "APP_VERSION_MAJOR", appVersionMajor.toString())
        buildConfigField("int", "APP_VERSION_MINOR", appVersionMinor.toString())
        buildConfigField("int", "APP_VERSION_PATCH", appVersionPatch.toString())
        buildConfigField("int", "APP_VERSION_CODE", appVersionCode.toString())
        buildConfigField("String", "APP_VERSION_NAME", "\"$appVersionName\"")
        buildConfigField("String", "APP_VERSION_CHANNEL", "\"$appVersionChannel\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        compose = true
        buildConfig = true
    }

    lint {
        error += "MissingTranslation"
        error += "ExtraTranslation"
    }
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window.size)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
