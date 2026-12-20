// :core:render — motor de dibujo de texto de los widgets: TextArt (texto como imagen, porque
// HyperOS ignora las fuentes propias en los widgets) y TextFit (medir, achicar y partir texto).
plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hossa.redoble.render"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = true; warningsAsErrors = false }
}

dependencies {
    implementation(project(":core:i18n"))
    implementation(project(":core:designsystem"))
    implementation("androidx.core:core-ktx:1.17.0")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
