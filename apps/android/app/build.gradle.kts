plugins {
    id("com.google.gms.google-services")
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

import com.android.build.api.variant.BuildConfigField
import java.io.ByteArrayOutputStream
import java.util.Properties

val uploadKeystorePath = System.getenv("ANDROID_UPLOAD_KEYSTORE_PATH")
val uploadKeystorePassword = System.getenv("ANDROID_UPLOAD_KEYSTORE_PASSWORD")
val uploadKeyAlias = System.getenv("ANDROID_UPLOAD_KEY_ALIAS")
val uploadKeyPassword = System.getenv("ANDROID_UPLOAD_KEY_PASSWORD")
val localProperties = Properties().apply {
    val localFile = rootProject.file("local.properties")
    if (localFile.exists()) {
        localFile.inputStream().use(::load)
    }
}

fun localPropertyOrEnv(name: String): String? =
    (localProperties.getProperty(name) ?: System.getenv(name))
        ?.trim()
        ?.takeIf { it.isNotEmpty() }

val devApiBaseUrl =
    localPropertyOrEnv("SANCTUARY_ANDROID_DEV_API_BASE_URL")
        ?: "https://dev-api.mydailysanctuary.com"
val defaultDevApiBaseUrl = "https://dev-api.mydailysanctuary.com"

fun gitCommitCount(): Int? {
    val output = ByteArrayOutputStream()
    return try {
        exec {
            commandLine("git", "rev-list", "--count", "HEAD")
            standardOutput = output
            isIgnoreExitValue = true
        }
        output.toString().trim().toIntOrNull()
    } catch (_: Exception) {
        null
    }
}

val ciVersionCode =
    System.getenv("ANDROID_VERSION_CODE")?.toIntOrNull()
        ?: gitCommitCount()
        ?: System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()
        ?: 1
val hasUploadSigning =
    !uploadKeystorePath.isNullOrBlank() &&
        !uploadKeystorePassword.isNullOrBlank() &&
        !uploadKeyAlias.isNullOrBlank() &&
        !uploadKeyPassword.isNullOrBlank()

android {
    namespace = "app.sanctuary.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.pamisu.sanctuary"
        minSdk = 26
        targetSdk = 36
        versionCode = ciVersionCode
        versionName = "1.0.41"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    flavorDimensions += "environment"

    productFlavors {
        create("dev") {
            dimension = "environment"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "Sanctuary Dev")
            buildConfigField("String", "ENVIRONMENT", "\"dev\"")
            buildConfigField("String", "API_BASE_URL", "\"$defaultDevApiBaseUrl\"")
            buildConfigField("boolean", "AUTH_ENABLED", "true")
            manifestPlaceholders["usesCleartextTraffic"] = "false"
        }

        create("uat") {
            dimension = "environment"
            applicationIdSuffix = ".uat"
            versionNameSuffix = "-uat"
            resValue("string", "app_name", "Sanctuary UAT")
            buildConfigField("String", "ENVIRONMENT", "\"uat\"")
            buildConfigField("String", "API_BASE_URL", "\"https://api.mydailysanctuary.com\"")
            buildConfigField("boolean", "AUTH_ENABLED", "true")
            manifestPlaceholders["usesCleartextTraffic"] = "false"
        }

        create("prod") {
            dimension = "environment"
            resValue("string", "app_name", "Sanctuary")
            buildConfigField("String", "ENVIRONMENT", "\"prod\"")
            buildConfigField("String", "API_BASE_URL", "\"https://api.mydailysanctuary.com\"")
            buildConfigField("boolean", "AUTH_ENABLED", "true")
            manifestPlaceholders["usesCleartextTraffic"] = "false"
        }
    }

    signingConfigs {
        if (hasUploadSigning) {
            create("releaseUpload") {
                storeFile = file(uploadKeystorePath!!)
                storePassword = uploadKeystorePassword
                keyAlias = uploadKeyAlias
                keyPassword = uploadKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasUploadSigning) {
                signingConfigs.getByName("releaseUpload")
            } else {
                signingConfigs.getByName("debug")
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

androidComponents {
    onVariants(selector().withFlavor("environment" to "dev").withBuildType("debug")) { variant ->
        variant.buildConfigFields.put(
            "API_BASE_URL",
            BuildConfigField("String", "\"$devApiBaseUrl\"", "Sanctuary API base URL")
        )
        variant.manifestPlaceholders.put(
            "usesCleartextTraffic",
            devApiBaseUrl.startsWith("http://").toString()
        )
    }
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-messaging")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")

    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("io.coil-kt.coil3:coil-compose:3.0.4")
    implementation("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    implementation("io.coil-kt.coil3:coil-svg:3.0.4")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
}

// The same examples are decoded by the API, Swift and Kotlin contract checks.
tasks.withType<org.gradle.api.tasks.testing.Test>().configureEach {
    systemProperty("sanctuary.contracts", rootProject.projectDir.resolve("../../contracts").canonicalPath)
}
