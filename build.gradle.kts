plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.3.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21"
}
// Icon files sit in the repository root so they are easy to upload from a phone.
for ((from, to) in listOf("ic_launcher.xml" to "mipmap-anydpi", "ic_bg.xml" to "drawable", "ic_fg.xml" to "drawable"))
    file(from).copyTo(file("src/main/res/$to/$from"), overwrite = true)

android {
    namespace = "com.focusgate"
    compileSdk = 35
    defaultConfig { applicationId = "com.focusgate"; minSdk = 29; targetSdk = 35; versionCode = 14; versionName = "14.0"; ndk { abiFilters += "arm64-v8a" } }
    signingConfigs { getByName("debug") { storeFile = file("app.keystore"); storePassword = "android"; keyAlias = "androiddebugkey"; keyPassword = "android" } }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.material:material-icons-extended")
}
