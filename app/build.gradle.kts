
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
 // Capturas de la UI en tests unitarios (testImplementation). No entra en la APK.
    alias(libs.plugins.paparazzi)
}

// Stable update channel for private previews. The .beta suffix is part of
// the installed application ID, not a version. Never derive it from versionName.
val isolatedPreview = providers.gradleProperty("isolatedPreview").orNull == "true"

android {
    namespace = "org.nivoshell.penguinshell"
    compileSdk = 36
    buildToolsVersion = "36.0.0"
    androidResources { noCompress += listOf("tgz", "tar") }
 // NDK oficial r29 (sdkmanager), para la receta nativa de la FULL (native/build-native.sh).
    ndkVersion = "29.0.14206865"

    defaultConfig {
        applicationId = "org.nivoshell.penguinshell.xfce"
        minSdk = 29
        targetSdk = 36
        versionCode = 55
        versionName = "2.1.0-beta"
    }

 // PLAN-2.0.md §6/§7.1: variantes FULL (GitHub, Linux con proot) y PLAY (sin red ni Linux).
    flavorDimensions += "distribucion"
    productFlavors {
        create("full") {
            // Keep this ID across updates. Increment versionCode instead.
            applicationIdSuffix = if (isolatedPreview) ".beta" else ".lab"
            manifestPlaceholders["mobileLabel"] = "@string/app_name"
            dimension = "distribucion"
            versionCode = 55
            versionName = "2.1.0-beta"
 // proot, talloc y tlpty solo se compilan para arm64-v8a.
            ndk {
                abiFilters += "arm64-v8a"
            }
        }
        create("play") {
            dimension = "distribucion"
            applicationIdSuffix = ".play"
            versionCode = 22
            versionName = "1.3.0"
        }
    }

 // 1.2.6: solo recursos en inglés (sin traducciones es/es-US de AndroidX).
    androidResources {
        localeFilters += "en"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
 // Sin signingConfig: la firma se hace fuera de Gradle (compilar-release.sh).
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    lint {
 // Versiones fijadas a propósito (reproducibles y ya auditadas); subirlas es decisión de APK-BUILD.
        disable += "GradleDependency"
 // FULL solo lleva arm64-v8a a propósito (proot/talloc/tlpty; PLAN-2.0.md §7).
        disable += "ChromeOsAbiSupport"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Solo FULL: libproot.so y libproot-loader.so se extraen a nativeLibraryDir para poder
// ejecutarse (W^X); zipalign -P 16 las deja alineadas a 16 KB. En PLAY no se aplica, así su
// manifiesto sigue con extractNativeLibs=false, igual que la 1.2.1.
androidComponents {
    onVariants(selector().withFlavor("distribucion" to "full")) { variant ->
        variant.packaging.jniLibs.useLegacyPackaging.set(true)
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

// Start Paparazzi's existing JVM agent with the test worker. Restricted
// hosts may not allow a second JVM to attach after the worker has started.
val paparazziAgent = configurations.create("paparazziAgent") {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
}

dependencies {
    add(paparazziAgent.name, "net.bytebuddy:byte-buddy-agent:1.18.7")
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
 // Solo el codificador QR (Apache-2.0, Maven Central). Sin red ni permisos.
    implementation(libs.zxing.core)
    testImplementation(libs.junit)
}

// sin la dependencia xz (solo Debian; el rootfs OCI de Fedora ya no entra en el APK).

// Las capturas de Paparazzi solo se ejecutan con -Pdesign (p. ej.
// ./gradlew test -Pdesign o :app:recordPaparazziDebug -Pdesign).
// Evita el fallo intermitente de layoutlib en los tests normales.
tasks.withType<Test>().configureEach {
    if (System.getenv("CI") == "true") reports.html.required.set(false)
    if (project.hasProperty("design")) {
        val agentFiles = paparazziAgent
        jvmArgumentProviders.add(CommandLineArgumentProvider {
            listOf("-javaagent:${agentFiles.singleFile.absolutePath}")
        })
    } else {
        filter {
            excludeTestsMatching("org.nivoshell.penguinshell.ui.snap.*")
        }
    }
}
