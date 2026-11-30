pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    // Descarga el JDK del daemon (gradle/gradle-daemon-jvm.properties) si la máquina no lo tiene.
    // JAVA_HOME ya no decide la JVM del build, pero el wrapper (gradlew) aún necesita algún java en el PATH
    // o en JAVA_HOME para arrancar. Para cambiarla: gradlew updateDaemonJvm --jvm-version=N.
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
