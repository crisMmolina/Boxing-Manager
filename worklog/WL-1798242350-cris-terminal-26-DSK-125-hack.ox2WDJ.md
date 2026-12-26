# worklog/WL-1798242350-cris-terminal-26-DSK-125-hack.ox2WDJ.md · DSK-125

## Live summary
- Done: Descuentos visibles en pantalla, PDF, CSV y Excel; suite central: 1064 pruebas, 1 falla
- Decision: ResultSheet.Cell sigue descontada; se muestra puesto() = celda + descuentos
- Why: ResultServiceTest fija que sheet() suma al total
- Failing: XlsxExportTest.xlsxUsaLosNumerosDeResultSheet:165 expected 8 but was 9; falta allow --tests de cris
- Commands: central/gradlew -p central test --tests 'com.sigebox.central.ui.result.*' --tests 'com.sigebox.central.export.*' (con caffeinate -d)
- Next: Con el allow de cris: cambiar esa asercion a puesto(), Verify, capturas, design-critic y uak done

## History
- 1798242350 | CLAIMED | cris-terminal-26 | claim; next: DescuentoVisibleTest: caso 10-10,10-10,10-9 con dos descuentos a Roja en R1; lessons shown #23,#20,#19,#13 | Harness: unknown | Model: unknown
- 1798249851 | CLAIMED | cris-terminal-26 | checkpoint; next: Con el allow de cris: cambiar esa asercion a puesto(), Verify, capturas, design-critic y uak done | Harness: unknown | Model: unknown
