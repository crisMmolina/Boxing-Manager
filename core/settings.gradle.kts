plugins {
    // Descarga el JDK del daemon (gradle/gradle-daemon-jvm.properties) si la máquina no lo tiene.
    // JAVA_HOME ya no decide la JVM del build, pero el wrapper (gradlew) aún necesita algún java en el PATH
    // o en JAVA_HOME para arrancar. Para cambiarla: gradlew updateDaemonJvm --jvm-version=N.
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "core"
