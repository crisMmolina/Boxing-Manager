# worklog/WL-1797873303-alexis-omar-2-QA-014-hack.zBPWye.md · QA-014

## Live summary
- Done: EventoTorneoTest en commit local b3629c2d sin push: la prueba de punta a punta pasa; 4 pruebas de cableado en rojo por el producto
- Decision: no tocar producto ni debilitar aserciones; no push con Verify en rojo
- Why: Inicio App.java:187 da '0 peleas · 0 cerradas'; Reporte App.java:210 sin conTorneo da 'El evento no tiene peleas'; FuncionScreen.puerta no ofrece reporte; Bitácora de papel dice 'combate 4' y no 'Pelea 3' (CombateService.java:243)
- Failing: 5 pruebas, 4 rojas: inicioComoLoArma..., elReporteDelEventoComoLoArma..., eventoTerminadoOfreceElReporte..., laBitacoraNombraConSuNumero...
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.it.EventoTorneoTest'
- Next: arreglar producto (App.java lo tiene DSK-100) y actualizar en la prueba la copia del cableado; luego push y done

## History
- 1797873303 | CLAIMED | alexis-omar-2 | claim; next: prueba: evento nuevo con 3 divisiones → 0 filas en funcion_card y PeleasDelEvento da todas las peleas de la sesión 1; lessons shown #23,#21,#20 | Harness: unknown | Model: unknown
- 1797874438 | CLAIMED | alexis-omar-2 | checkpoint; next: arreglar producto (App.java lo tiene DSK-100) y actualizar en la prueba la copia del cableado; luego push y done | Harness: unknown | Model: unknown
