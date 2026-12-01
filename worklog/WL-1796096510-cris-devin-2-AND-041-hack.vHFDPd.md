# worklog/WL-1796096510-cris-devin-2-AND-041-hack.vHFDPd.md · AND-041

## Live summary
- Done: aviso sin conexión compacto en una fila; Enviar round entero a 390x844; capturas aviso-* regeneradas
- Decision: fila sin ícono (con ícono el aviso pasa a 4 líneas); con fontScale >= 1.3 o ancho < 360 dp el botón baja con ícono
- Why: la franja apilada dejaba Enviar round bajo el pliegue
- Failing: ninguna; holgura de 2 dp a 390x844 sin barras del sistema
- Commands: bash .uak/bin/q android/gradlew -p android :app:testDebugUnitTest (351 pruebas, 0 fallos)
- Next: design-critic + push + PR + done (lo hace el líder)

## History
- 1796096510 | CLAIMED | cris-devin-2 | claim; next: captura «antes» de la hoja con `shots/` y prueba de la estructura por pasos; lessons shown #14,#13,#11 | Harness: unknown | Model: unknown
- 1796097201 | CLAIMED | cris-devin-2 | checkpoint; next: design-critic + push + PR + done (lo hace el líder) | Harness: unknown | Model: unknown
- 1796097562 | CLAIMED | cris-devin-2 | checkpoint; next: design-critic + push + PR + done (lo hace el líder) | Harness: unknown | Model: unknown
