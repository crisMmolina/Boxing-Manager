pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    // Descarga el JDK del daemon (gradle/gradle-daemon-jvm.properties) si la máquina no lo tiene.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SIGEBOX"
include(":app")
// Núcleo compartido (ADR 0001): composite build con la coordenada com.sigebox:core.
includeBuild("../core")
