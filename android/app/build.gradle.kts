import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

//  ist nicht committed (siehe .example). Backend-URL und
// API-Token landen so in BuildConfig statt hartcodiert im Quellcode.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

// Einzige Versionsquelle ist VERSION im Repo-Root (siehe docs/CLAUDE.md "Versionierung"), nicht
// hier im Gradle-Skript - so lesen Android und Backend denselben Wert.
val appVersion = rootProject.file("../VERSION").readText().trim()
val (verMajor, verMinor, verPatch) = appVersion.split(".").map { it.toInt() }
// Muss bei jeder neuen Version steigen (Play-Store-Anforderung an versionCode) - diese
// Formel tut das für MAJOR/MINOR/PATCH jeweils bis 99.
val appVersionCode = verMajor * 10000 + verMinor * 100 + verPatch

android {
    namespace = "com.twaldow.koe"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.twaldow.koe"
        minSdk = 34
        targetSdk = 37
        versionCode = appVersionCode
        versionName = appVersion

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // Zwei Umgebungen (docs/ARCHITECTURE.md "Umgebungen"): prod = main, dev = Branch dev.
    // Beide Apps sind parallel installierbar (dev: applicationIdSuffix ".dev"). Der Code-Namespace
    // bleibt com.twaldow.koe; das Manifest nutzt nur relative Klassennamen und keine Authorities.
    flavorDimensions += "env"
    productFlavors {
        create("prod") {
            dimension = "env"
            buildConfigField("String", "KOE_ENV", "\"prod\"")
            buildConfigField(
                "String",
                "BASE_URL",
                "\"${localProperties.getProperty("koe.baseUrl", "http://10.0.2.2:8000/")}\""
            )
            buildConfigField(
                "String",
                "API_TOKEN",
                "\"${localProperties.getProperty("koe.apiToken", "")}\""
            )
        }
        create("dev") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            // App-Name "Koe Dev": src/dev/res/values/strings.xml
            buildConfigField("String", "KOE_ENV", "\"dev\"")
            // Dev-Backend: Port 8001 und eigener Token (backend/.env im ~/koe-dev-Checkout).
            buildConfigField(
                "String",
                "BASE_URL",
                "\"${localProperties.getProperty("koe.devBaseUrl", "http://10.0.2.2:8001/")}\""
            )
            buildConfigField(
                "String",
                "API_TOKEN",
                "\"${localProperties.getProperty("koe.devApiToken", "")}\""
            )
        }
    }

    buildTypes {
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.retrofit.core)
    implementation(libs.retrofit.kotlinx.serialization.converter)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp.logging.interceptor)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.work.runtime)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}