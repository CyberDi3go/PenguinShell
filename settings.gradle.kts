pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

// Kotlin 2.4 metadata requires R8 9.1.29 or newer. Keep the existing AGP
// and use the standalone release from Google Maven during the build only.
// https://developer.android.com/build/kotlin-support
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        classpath("com.android.tools:r8:9.1.57")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "penguinshell"
include(":app")
