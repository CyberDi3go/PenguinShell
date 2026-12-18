plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.paparazzi) apply false
}

// El plugin de Paparazzi (solo tests) trae sdk-common 31.13.2; se fija la versión de AGP 8.13.0
// para que el classpath de compilación (y la versión de aapt2) sea el mismo que en la 1.0.1.
buildscript {
    configurations.classpath {
        resolutionStrategy.force("com.android.tools:sdk-common:31.13.0")
    }
}
