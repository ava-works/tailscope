import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.ksp)
}

// Release signing material lives OUTSIDE this repo (never committed):
//   ../release/signing-passwords.txt  (storePassword/keyPassword/keyAlias/storeFile)
//   ../release/tailscope-release.jks
// If the file is absent, the release build stays unsigned.
val tailScopeSigningFile = File(rootDir, "../release/signing-passwords.txt")
val tailScopeSigning = Properties().apply {
    if (tailScopeSigningFile.exists()) {
        tailScopeSigningFile.inputStream().use { load(it) }
    }
}
val hasReleaseSigning = tailScopeSigningFile.exists()

android {
    namespace = "com.tailscope"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.tailscope"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // TailScope proxy base URL (holds the CoinGecko key server-side; the
        // app itself contains NO API key). Override with
        // -Ptailscope.proxyBaseUrl=https://your-proxy/ at build time.
        val proxyBaseUrl = (project.findProperty("tailscope.proxyBaseUrl") as String?)
            ?: "https://tailscope-proxy.onrender.com/"
        buildConfigField("String", "PROXY_BASE_URL", "\"$proxyBaseUrl\"")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = File(
                    tailScopeSigningFile.parentFile,
                    tailScopeSigning.getProperty("storeFile")
                )
                storePassword = tailScopeSigning.getProperty("storePassword")
                keyAlias = tailScopeSigning.getProperty("keyAlias")
                keyPassword = tailScopeSigning.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = true
            isShrinkResources = true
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
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.multimult)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.seeker.connect)
    implementation(libs.seeker.connect.compose)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
