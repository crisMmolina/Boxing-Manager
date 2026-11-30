plugins {
    // Descarga el JDK del daemon (gradle/gradle-daemon-jvm.properties) si la máquina no lo tiene.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "core"
