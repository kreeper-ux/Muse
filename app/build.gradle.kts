plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// -PemulatorAbi добавляет x86_64 для прогона на эмуляторе в CI; в APK для телефона он не нужен.
val emulatorAbi = providers.gradleProperty("emulatorAbi").isPresent

android {
    namespace = "app.muse"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.muse.speaker"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk {
            abiFilters += "arm64-v8a"
            if (emulatorAbi) abiFilters += "x86_64"
        }
    }

    // Ключ берём из явного места: с другим ключом обновление не встаёт поверх старой версии.
    val savedKey = File(System.getProperty("user.home"), ".android/debug.keystore")
    if (savedKey.exists()) signingConfigs.getByName("debug") { storeFile = savedKey }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Ключ отладки: APK ставится напрямую на телефон. Для Google Play нужен свой ключ.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures.compose = true
    packaging.jniLibs.useLegacyPackaging = true
    packaging.resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
}

kotlin.compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.vosk) { artifact { type = "aar" } }
    implementation(libs.jna) { artifact { type = "aar" } }

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
}
