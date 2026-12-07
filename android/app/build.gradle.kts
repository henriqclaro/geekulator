import java.io.File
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
val appVersionBuild = versionProps.getProperty("VERSION_BUILD")?.trim()?.toInt() ?: 1
val appVersionCode = versionProps.getProperty("VERSION_CODE")?.trim()?.toInt()
    ?: ((appVersionMajor * 10000 + appVersionMinor * 100 + appVersionPatch) * 1000 + appVersionBuild)
val appVersionName = "$appVersionMajor.$appVersionMinor.$appVersionPatch"
val appVersionChannel = versionProps.getProperty("VERSION_CHANNEL", "stable").trim()

val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use(::load)
    }
}
val releaseStoreFilePath = System.getenv("GEEKULATOR_KEYSTORE_PATH")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("storeFile")?.takeIf { it.isNotBlank() }
val releaseStorePassword = System.getenv("GEEKULATOR_KEYSTORE_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("storePassword")?.takeIf { it.isNotBlank() }
val releaseKeyAlias = System.getenv("GEEKULATOR_KEY_ALIAS")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("keyAlias")?.takeIf { it.isNotBlank() }
val releaseKeyPassword = System.getenv("GEEKULATOR_KEY_PASSWORD")
    ?.takeIf { it.isNotBlank() }
    ?: keystoreProps.getProperty("keyPassword")?.takeIf { it.isNotBlank() }
val releaseStoreFile = releaseStoreFilePath?.let { path ->
    val rawFile = File(path)
    if (rawFile.isAbsolute) rawFile else rootProject.file(path)
}
val hasReleaseSigning = releaseStoreFile != null &&
    releaseStoreFile.exists() &&
    !releaseStorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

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
        buildConfigField("int", "APP_VERSION_BUILD", appVersionBuild.toString())
        buildConfigField("int", "APP_VERSION_CODE", appVersionCode.toString())
        buildConfigField("String", "APP_VERSION_NAME", "\"$appVersionName\"")
        buildConfigField("String", "APP_VERSION_CHANNEL", "\"$appVersionChannel\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
                enableV4Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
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
