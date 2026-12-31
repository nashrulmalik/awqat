import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

// The upload key stays out of the repository; see play/PANDUAN.md.
val keystore = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.nashrulmalik.awqat"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.nashrulmalik.awqat"
        minSdk = 29
        // Do not raise to 37 without re-testing vibrate mode: Android 17 then ignores setRingerMode()
        // from a foreground service that was started by an alarm.
        targetSdk = 36
        versionCode = 87
        versionName = "2.51"
    }

    signingConfigs {
        if (!keystore.isEmpty) {
            create("upload") {
                storeFile = rootProject.file(keystore.getProperty("storeFile"))
                storePassword = keystore.getProperty("storePassword")
                keyAlias = keystore.getProperty("keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
            }
        }
    }

    // After an update some launchers go on using the views of a widget from the version before, and look for the parts of
    // the new drawing in them by number. So what widgets use keeps its number for ever. Both layouts that a widget can
    // start with have numbers that no version before 2.42 had, which makes launchers let go of those older views.
    androidResources { additionalParameters += listOf("--stable-ids", file("stable-ids.txt").path) }

    // Play would otherwise deliver only the phone's languages, and the in-app choice could not switch.
    bundle {
        language { enableSplit = false }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures { compose = true }

    lint {
        disable += "OldTargetApi" // see targetSdk
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all { it.maxHeapSize = "3g" }
        }
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.appcompat)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.compose)

    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.junit)
    testImplementation(libs.adhan)
    testImplementation(libs.robolectric)
    testImplementation(libs.compose.ui.test)
    debugImplementation(libs.compose.ui.test.manifest)
}
