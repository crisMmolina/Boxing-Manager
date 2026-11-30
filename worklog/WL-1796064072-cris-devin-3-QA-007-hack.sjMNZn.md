# worklog/WL-1796064072-cris-devin-3-QA-007-hack.sjMNZn.md · QA-007

## Live summary
- Done: gradle-daemon-jvm.properties generado con updateDaemonJvm en core (17), android (21) y central (25); foojay 1.0.0 en core y android settings; commit fd66b5b1 local
- Decision: android usa 21, no 17
- Why: AGP 9.4.1 acepta 17 pero las pruebas Robolectric corren en la JVM del daemon y con 17 fallan 65 de 109
- Failing: tools/smoke.sh salta central en macOS sin JDK 25 registrado en /usr/libexec/java_home (fuera de Paths); falta documentar que el wrapper necesita java en el PATH (fuera de Paths)
- Commands: bash tools/smoke.sh ; env -u JAVA_HOME PATH=<jbr>/bin:$PATH bash tools/smoke.sh ; central/gradlew -p central build
- Next: contrato impact:core + push + PR + done (lo hace el líder)

## History
- 1796064072 | CLAIMED | cris-devin-3 | claim; next: `core/gradlew -p core updateDaemonJvm --jvm-version=17` y revisar el archivo generado; lessons shown #13,#11,#2 | Harness: unknown | Model: unknown
- 1796064915 | CLAIMED | cris-devin-3 | checkpoint; next: contrato impact:core + push + PR + done (lo hace el líder) | Harness: unknown | Model: unknown
