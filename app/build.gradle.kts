plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services") version "4.4.4" apply false
}

val firebaseEnabled = file("google-services.json").isFile
if (firebaseEnabled) {
    pluginManager.apply("com.google.gms.google-services")
}

android {
    buildFeatures { buildConfig = true }
    if (!firebaseEnabled) {
        sourceSets["main"].res.srcDir("src/demo/res")
    }
    namespace = "com.camiyoca.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.camiyoca.app"
        buildConfigField("boolean", "FIREBASE_ENABLED", firebaseEnabled.toString())
        minSdk = 30
        targetSdk = 37
        versionCode = providers.gradleProperty("releaseCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("releaseName").orNull ?: "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
}

dependencies {
    implementation(platform("com.google.firebase:firebase-bom:35.3.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation(libs.appcompat)
    implementation(libs.activity)
    implementation(libs.core)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
