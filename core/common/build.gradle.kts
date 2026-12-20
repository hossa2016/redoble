// :core:common — piezas sin dependencias de la app: registro de errores, hilo de dibujo,
// motor de vidrio líquido, lista de apps y limpieza de títulos de música.
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hossa.redoble.core"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true; warningsAsErrors = false }
}

dependencies {
    implementation("androidx.core:core-ktx:1.17.0")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
