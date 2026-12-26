plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "dev.example.bbdroid"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.firmanserdana.bbdroid"
        minSdk = 31
        targetSdk = 37
        versionCode = 5
        versionName = "0.11.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Microsoft (Outlook) mail sign-in: your Entra app's client id, from ~/.gradle/gradle.properties or
        // -Pbbdroid.msClientId=... (docs/runbooks/microsoft-mail-setup.md). Empty = the option shows as not set up.
        buildConfigField("String", "MS_CLIENT_ID", "\"${(project.findProperty("bbdroid.msClientId") as String?).orEmpty()}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    sourceSets {
        getByName("androidTest").assets.directories.add("$projectDir/schemas")
    }
    packaging {
        // Jakarta Mail jars each ship these; not needed at runtime on Android.
        resources.excludes += setOf("META-INF/LICENSE.md", "META-INF/NOTICE.md", "META-INF/*.SF", "META-INF/versions/**")
    }
}

dependencies {
    compileOnly(project(":hidden-stubs"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.angus.mail)        // IMAP/SMTP mail accounts in the Hub
    implementation(libs.play.services.auth) // Google sign-in for the Gmail API
    implementation(libs.work.runtime)       // periodic mail sync
    implementation(libs.shizuku.api)        // optional no-root live TaskSnapshot previews via Shizuku
    implementation(libs.shizuku.provider)
    implementation(libs.hidden.api.bypass)  // hidden ActivityTaskManager access on non-priv-app Shizuku installs
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.room.testing)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
