// :core:data — los ajustes guardados (Prefs, SharedPreferences "redoble"). Las funciones que
// además consultan otras piezas de la app están en app/…/PrefsApp.kt como extensiones.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hossa.redoble.data"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true; warningsAsErrors = false }
}

dependencies {
    implementation(project(":core:common"))   // Apps (lista de apps instaladas)
    implementation("androidx.core:core-ktx:1.17.0")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
