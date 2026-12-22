plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.21"
}
android {
    packaging.jniLibs { useLegacyPackaging = true; keepDebugSymbols += "**/libmetercli.so" }
    namespace = "com.personal.limitmonitor"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    defaultConfig {
        applicationId = "com.personal.limitmonitor"
        minSdk = 26
        ndk { abiFilters += "arm64-v8a" }
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        manifestPlaceholders["meterName"] = "Limit Monitor Debug"
    }
    buildTypes {
        getByName("release") {
            applicationIdSuffix = ".release"
            manifestPlaceholders["meterName"] = "Limit Monitor"
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    testImplementation("junit:junit:4.13.2")
}
