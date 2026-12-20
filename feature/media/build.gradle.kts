// :feature:media — lo que suena ahora (NowPlaying): sesiones multimedia, avance, carátulas y su
// color. No dibuja: el reproductor de los widgets (Player) sigue en :app y lee de aquí.
plugins {
    id("com.android.library")
}

android {
    namespace = "com.hossa.redoble.media"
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
    implementation(project(":core:common"))   // ErrorLog, Meta
    implementation(project(":core:data"))     // Prefs (app de música preferida)
    implementation("androidx.core:core-ktx:1.17.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.7.0")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
