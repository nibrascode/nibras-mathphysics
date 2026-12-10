plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Release signing is read from environment variables only. Nothing secret lives in the repo.
// Without them, release builds are produced unsigned (AAB) / must be signed before install (APK).
val releaseStoreFile: String? = System.getenv("NMP_KEYSTORE_PATH")
val releaseStorePassword: String? = System.getenv("NMP_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = System.getenv("NMP_KEY_ALIAS")
val releaseKeyPassword: String? = System.getenv("NMP_KEY_PASSWORD")
val hasReleaseSigning = !releaseStoreFile.isNullOrBlank() && file(releaseStoreFile!!).exists() &&
    !releaseStorePassword.isNullOrBlank() && !releaseKeyAlias.isNullOrBlank() && !releaseKeyPassword.isNullOrBlank()

android {
    namespace = "com.nibrascode.mathphysics"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.nibrascode.mathphysics"
        minSdk = 26
        targetSdk = 37
        // CI passes its run number; local builds use the next code after 1.0.0. AppGallery needs a higher code than the last upload.
        versionCode = (System.getenv("NMP_VERSION_CODE") ?: "7").toInt()
        versionName = "1.4.0"
        vectorDrawables.useSupportLibrary = true
        // Premium gating lives in data/Data.kt (object Premium). Until Google Play Billing products are
        // configured, enforcement is OFF so every feature is usable (see README "Premium").
        buildConfigField("boolean", "PREMIUM_ENFORCED", "false")
    }

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (hasReleaseSigning) signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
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

    androidResources {
        localeFilters += listOf("en", "az", "ar", "tr", "ru", "fr", "de", "es", "pt", "in", "ur")
        generateLocaleConfig = false
    }

    // Per-ABI release APKs keep downloads small (the bundled offline OCR model ships native code per ABI).
    // The AAB is unaffected: Google Play delivers only the ABI a device needs.
    splits {
        abi {
            // AGP cannot shrink resources for split APKs and a bundle in one invocation, so splits are off for bundle tasks.
            isEnable = gradle.startParameter.taskNames.none { it.contains("bundle", ignoreCase = true) }
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = true
        }
    }

    packaging {
        resources.excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/*.version")
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // minSdk is 26 but reviewers test on Android 9 (EMUI 9) and HarmonyOS 4: any API newer than minSdk
        // without a version check crashes there (1.0.0 crashed on BigInteger.TWO, API 33). Fail the build on it.
        fatal += "NewApi"
        abortOnError = true
        checkReleaseBuilds = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.arcore)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.mlkit.text)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.windowsizeclass)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.compose.material.icons)
    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
}
