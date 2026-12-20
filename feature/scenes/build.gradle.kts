// :feature:scenes — las escenas del fondo animado como datos: la lista (VideoScenes), los videos
// incluidos y sus miniaturas, las descargas comprobadas (VideoStore) y el catálogo firmado de
// internet (Catalog). El motor que las dibuja (LiveWallpaper) sigue en :app.
plugins {
    id("com.android.library")
}

android {
    namespace = "com.hossa.redoble.scenes"
    compileSdk = 36
    defaultConfig { minSdk = 28 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isIncludeAndroidResources = true }
    lint { abortOnError = true; warningsAsErrors = false }
}

dependencies {
    implementation(project(":core:common"))   // ErrorLog
    implementation(project(":core:i18n"))     // I18n.lang (nombres del catálogo)
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.7.0")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
