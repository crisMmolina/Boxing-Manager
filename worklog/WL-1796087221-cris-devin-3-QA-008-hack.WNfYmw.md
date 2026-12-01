# worklog/WL-1796087221-cris-devin-3-QA-008-hack.WNfYmw.md · QA-008

## Live summary
- Done: tools/smoke.sh corre central siempre; commit local, smoke exit 0 al segundo intento
- Decision: No entregar todavía
- Why: El primer smoke falló: 431 tests, 1 failed en central (con -q no dice cuál; casi seguro ScreensTourTest.noUppercaseCodeIsVisible, lección 15). Con este cambio cada merge en Mac correría esa prueba inestable
- Failing: Prueba inestable de central expuesta al smoke
- Commands: bash tools/smoke.sh
- Next: Arreglar la prueba inestable (tarea nueva) y luego push + PR + done

## History
- 1796087221 | CLAIMED | cris-devin-3 | claim; next: quitar la condición `java_home -v 25` y correr el smoke con JAVA_HOME en el JBR de Android Studio; lessons shown #13,#11 | Harness: unknown | Model: unknown
- 1796087653 | CLAIMED | cris-devin-3 | checkpoint; next: Arreglar la prueba inestable (tarea nueva) y luego push + PR + done | Harness: unknown | Model: unknown
- 1796089266 | CLAIMED | cris-devin-3 | heartbeat; lease until 1796103666 | Harness: unknown | Model: unknown
