import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services") version "4.4.4"
}

val appPackage = "com.camiyoca.app"

fun resolveMapsApiKey(): String {
    providers.gradleProperty("mapsApiKey").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    providers.environmentVariable("MAPS_API_KEY").orNull?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    val localPropsFile = rootProject.file("local.properties")
    if (localPropsFile.exists()) {
        val props = Properties()
        localPropsFile.inputStream().use { props.load(it) }
        props.getProperty("MAPS_API_KEY")?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
    }
    error("Pasang MAPS_API_KEY di local.properties atau environment MAPS_API_KEY untuk Google Maps SDK.")
}

val mapsApiKey = resolveMapsApiKey()
check(mapsApiKey.startsWith("AIza")) {
    "MAPS_API_KEY tidak valid. Gunakan kunci Google Maps SDK for Android."
}

fun validateFirebase(json: String) {
    // Jangan sertakan isi berkas atau pesan parser yang dapat memuat API key.
    val config = runCatching { JsonSlurper().parseText(json) as Map<*, *> }.getOrNull()
        ?: error("Pasang konfigurasi Firebase yang valid di app/google-services.json.")
    check((config["project_info"] as? Map<*, *>)?.get("project_id") == "camiyoca") {
        "Konfigurasi Firebase harus memakai proyek camiyoca."
    }
    val client = (config["client"] as? List<*>)?.filterIsInstance<Map<*, *>>()?.singleOrNull {
        val info = it["client_info"] as? Map<*, *>
        val android = info?.get("android_client_info") as? Map<*, *>
        android?.get("package_name") == appPackage
    } ?: error("Konfigurasi Firebase harus memuat aplikasi $appPackage.")
    val oauth = (client["oauth_client"] as? List<*>)?.filterIsInstance<Map<*, *>>().orEmpty()
    check(oauth.any {
        it["client_type"] == 3 &&
            (it["client_id"] as? String)?.endsWith(".apps.googleusercontent.com") == true
    }) { "Aktifkan login Google dan unduh ulang konfigurasi Firebase dengan klien OAuth web." }
    check(oauth.any {
        val android = it["android_info"] as? Map<*, *>
        it["client_type"] == 1 && android != null && android["package_name"] == appPackage &&
            android["certificate_hash"] == "d0c5f191f5c142fd40d5ce18cab4f3e9c091fc54"
    }) { "Konfigurasi Firebase belum memuat SHA-1 sertifikat rilis CamiYoca." }
}

validateFirebase(providers.fileContents(layout.projectDirectory.file("google-services.json")).asText.getOrElse(""))

android {
    namespace = appPackage
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = appPackage
        minSdk = 30
        targetSdk = 37
        versionCode = providers.gradleProperty("releaseCode").orNull?.toInt() ?: 1
        versionName = providers.gradleProperty("releaseName").orNull ?: "1.0"
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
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
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")
    implementation("com.google.android.gms:play-services-maps:19.0.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("io.socket:socket.io-client:2.1.2") {
        exclude(group = "org.json", module = "json")
    }
    implementation(libs.appcompat)
    implementation(libs.activity)
    implementation(libs.core)
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
