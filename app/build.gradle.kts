plugins {
    id("com.android.application")
}

android {
    testOptions { unitTests.isIncludeAndroidResources = true; unitTests.all { it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
    namespace = "com.hossa.redoble"
    compileSdk = 37

    defaultConfig {
        // Play usa el identificador nuevo. El APK de prueba conserva el anterior (-PidAnterior) para
        // actualizarse encima de la app que ya está en el teléfono.
        applicationId = if (project.hasProperty("idAnterior")) "com.hossa.redoble" else "com.hossa.glassbloom"
        minSdk = 28   // Android 9+: la clave nueva (rotación v3) manda en todos los teléfonos admitidos
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = 242
        versionName = "20.17.0"
        // Clave opcional de Ticketmaster (secreto TICKETMASTER_KEY): fechas reales en «Conciertos cerca»
        // Muro de pago de Prisma Plus: apagado hasta que la app tenga buenas reseñas en Play (Plus.kt)
        buildConfigField("boolean", "PLUS_PAYWALL", "false")
        buildConfigField("boolean", "OWN_CARS", "${project.hasProperty("idAnterior")}")   // ver Edition.ownCars
        buildConfigField("String", "TM_KEY", "\"${System.getenv("TICKETMASTER_KEY") ?: ""}\"")
    }

    // Firma: Gradle firma con la clave vieja (redoble.keystore, ya pública: desde minSdk 28 solo
    // sirve para la prueba de rotación). En GitHub, el CI agrega la clave nueva con
    // rotación v3 (docs/FIRMA.md): en Android 9+ manda la clave nueva.
    signingConfigs {
        val ksFile = System.getenv("PRISMA_KEYSTORE")
        create("release") {
            storeFile = file(ksFile ?: "redoble.keystore")
            storePassword = System.getenv("PRISMA_KEYSTORE_PASSWORD") ?: "redoble123"
            keyAlias = System.getenv("PRISMA_KEY_ALIAS") ?: "redoble"
            keyPassword = System.getenv("PRISMA_KEY_PASSWORD") ?: "redoble123"
        }
        getByName("debug") {
            storeFile = file("redoble.keystore")
            storePassword = "redoble123"
            keyAlias = "redoble"
            keyPassword = "redoble123"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { buildConfig = true }
    // El permiso de «mostrar sobre otras apps» va solo en la versión del autor
    if (project.hasProperty("idAnterior")) sourceSets.getByName("release").manifest.srcFile("src/propia/AndroidManifest.xml")
    // Lint frena la compilación ante errores nuevos; los que ya existían están en la línea base
    lint {
        abortOnError = true; checkReleaseBuilds = true; warningsAsErrors = false; baseline = file("lint-baseline.xml")
        // Solo estilo (p. ej. Color.parseColor → toColorInt): no cambia el comportamiento
        disable += "UseKtx"
        // Un View simple dentro de un widget no carga: que sea error y frene la compilación
        error += "RemoteViewLayout"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:i18n"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:render"))
    implementation(project(":core:data"))
    implementation(project(":core:billing"))
    implementation(project(":feature:scenes"))
    implementation(project(":feature:media"))
    implementation("androidx.core:core-ktx:1.20.0")
    // Google Play Billing (versión Java)
    implementation("androidx.palette:palette-ktx:1.1.0")
    // Material 3: tema base y controles (interruptor); el resto de la interfaz es propia
    implementation("com.google.android.material:material:1.12.0")
    // Instala el perfil de arranque (src/main/baseline-prof.txt) también fuera de Play
    implementation("androidx.profileinstaller:profileinstaller:1.4.1")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("androidx.activity:activity-ktx:1.13.1")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    // Repetición del fondo animado sin salto
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    // Reseña dentro de la app (solo funciona si se instaló desde Google Play)
    implementation("com.google.android.play:review-ktx:2.0.2")
    // Profundidad: recorte del sujeto de la foto en el teléfono (el modelo lo baja Google Play)
    implementation("com.google.android.gms:play-services-mlkit-subject-segmentation:16.0.0-beta1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.test:core:1.7.0")
    // Pruebas en emulador (DeviceTest): inflado real de widgets y accesibilidad en un Android de verdad
    androidTestImplementation("androidx.test:core:1.7.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("com.google.android.apps.common.testing.accessibility.framework:accessibility-test-framework:4.1.1")
    // Verificador de accesibilidad de Google (A11yTest)
    testImplementation("com.google.android.apps.common.testing.accessibility.framework:accessibility-test-framework:4.1.1")
    testImplementation("androidx.work:work-testing:2.12.0")
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
