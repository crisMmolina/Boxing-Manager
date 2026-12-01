# worklog/WL-1796064072-cris-devin-3-QA-007-hack.sjMNZn.md · QA-007

## Live summary
- Done: bash tools/smoke.sh exit 0 SMOKE_PRODUCT_OK (con y sin JAVA_HOME); Daemon JVM: core 17, android 21, central 25 from gradle/gradle-daemon-jvm.properties; central build -q exit 0 · no red: tarea de configuración de build: no hay prueba que pueda fallar antes
- Decision: android usa 21, no 17
- Why: AGP 9.4.1 acepta 17 pero las pruebas Robolectric corren en la JVM del daemon y con 17 fallan 65 de 109
- Failing: tools/smoke.sh salta central en macOS sin JDK 25 registrado en /usr/libexec/java_home (fuera de Paths); falta documentar que el wrapper necesita java en el PATH (fuera de Paths)
- Commands: bash tools/smoke.sh ; env -u JAVA_HOME PATH=<jbr>/bin:$PATH bash tools/smoke.sh ; central/gradlew -p central build
- Next: Integrated in main: 488054c01fbd11adc8da109be3738031fff41455

## History
- 1796064072 | CLAIMED | cris-devin-3 | claim; next: `core/gradlew -p core updateDaemonJvm --jvm-version=17` y revisar el archivo generado; lessons shown #13,#11,#2 | Harness: unknown | Model: unknown
- 1796064915 | CLAIMED | cris-devin-3 | checkpoint; next: contrato impact:core + push + PR + done (lo hace el líder) | Harness: unknown | Model: unknown
- 1796066262 | REVIEW | cris-devin-3 | done; PR https://github.com/crisMmolina/Boxing-Manager/pull/176; evidence: bash tools/smoke.sh exit 0 SMOKE_PRODUCT_OK (con y sin JAVA_HOME); Daemon JVM: core 17, android 21, central 25 from gradle/gradle-daemon-jvm.properties; central build -q exit 0 · no red: tarea de configuración de build: no hay prueba que pueda fallar antes; reviewer: - | Harness: unknown | Model: unknown
- 1796083961 | REVIEW | cris-2 | review; approve; SHA 5ff64e3ffd095c5e6aadb9885a20c1c1ee3050f8; reviewer cris-2 | Harness: claude-code | Model: unknown
- 1796084146 | REVIEW | cris-devin-3 | heartbeat; lease until 1796170546 | Harness: unknown | Model: unknown
- 1796084200 | INTEGRATED | cris-devin-3 | merge; smoke and Verify PASS (smoke: full); commit 488054c01fbd11adc8da109be3738031fff41455; reviewer cris-2 | Harness: unknown | Model: unknown
