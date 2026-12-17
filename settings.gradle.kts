rootProject.name = "guitar-link"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

// The audio engine (tonewire: CoreAudio live input, NAM, limiter), included from its
// checkout beside this one so engine changes flow straight in. Gradle substitutes it for
// io.github.andersonkxiass:tonewire.
includeBuild("../tonewire-kt")

include(":composeApp")
