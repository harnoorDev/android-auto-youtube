plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Prime Auto: Prime Video on the Android Auto screen. Same car shell as YT Auto (navigation-category Car App Library
// app drawing a WebView through a VirtualDisplay), its own package so both install side by side.
android {
    namespace = "dev.harnoor.primeauto"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.harnoor.primeauto"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "0.1"
    }
    buildTypes {
        release { signingConfig = signingConfigs.getByName("debug") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

base.archivesName = "prime-auto-" + android.defaultConfig.versionName

tasks.withType<Test>().configureEach {
    testLogging { events("passed", "failed", "skipped") }
}

dependencies {
    implementation("androidx.car.app:app:1.4.0")
    implementation("androidx.webkit:webkit:1.12.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
