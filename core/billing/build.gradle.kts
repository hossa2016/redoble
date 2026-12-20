// :core:billing — Prisma Plus: derechos, prueba de 3 días y Google Play Billing (Plus.kt).
// La app decide si el muro de pago está encendido (Plus.paywallOn = BuildConfig.PLUS_PAYWALL).
plugins {
    id("com.android.library")
}

android {
    namespace = "com.hossa.redoble.billing"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true; warningsAsErrors = false }
}

dependencies {
    implementation(project(":core:common"))   // ErrorLog
    implementation(project(":core:data"))     // Prefs (compra y prueba)
    implementation("com.android.billingclient:billing:9.2.1")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
