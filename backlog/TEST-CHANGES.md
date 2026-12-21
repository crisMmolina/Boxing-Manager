# Existing tests a human allowed to change (uak allow --tests)

Append-only. Format: - ID | epoch | human | reason. Why: a test is a spec; changing one is a human decision.

- DSK-043 | 1794283387 | cris | spec
- DSK-048 | 1794296440 | cris | FuncionV5Test
- DSK-049 | 1794370913 | zoe | Autorizo invertir InicioV5Test:81 y exentar el campo Nombre en ScreensTourTest (quitar el texto de ejemplo)
- AND-025 | 1794373577 | zoe | solo se quita el ejemplo del nombre
- DSK-054 | 1794986150 | zoe | renombrar marca a Box Central en SmokeTest, ExportServiceTest, XlsxExportTest
- AND-033 | 1795389544 | zoe | renombrar marca a Box Juez en SmokeTest y TopBarV6Test
- DSK-057 | 1796083273 | crisMmolina | el cierre ahora pide confirmación: la prueba vieja pulsa el botón y luego confirma (ejecutado por cris-devin a petición expresa de cris en la sesión)
- DSK-064 | 1796092886 | crisMmolina | el título del paso 1 pasa a «Enciende el hotspot.»: dos aserciones de ConnectionHelpTest (ejecutado por cris-devin con permiso expreso de cris en la sesión)
- QA-010 | 1796096529 | crisMmolina | ComponentsTest busca la etiqueta «SIGEBOX» y la marca es «Box Central»; la aserción nunca se ejecutaba (ejecutado por cris-devin con permiso expreso de cris en la sesión)
- DSK-066 | 1796225653 | cris | Cambiar SeatTokensTest:42, JudgeHubTest:483 y JudgeHubVueltaTest:239: dejan de exigir que el 5.º fallo borre la invitación (DSK-066)
- DSK-067 | 1797304972 | zoe | Cambiar JudgeHubCodeTest.java:202 (elLimiteEsDeTodaLaCentralNoSoloDeCadaConexion) y :255 (sinCupoGlobalNoSeCuentaComoIntentoFallido): dejan de exigir CODE_UNKNOWN inmediato a una búsqueda sin cupo; ahora la búsqueda espera su turno y se contesta al volver el cupo (DSK-067). Autorizado por zoe en la sesión; lo ejecuta zoe-devin-1 a su pedido expreso
- DSK-071 | 1797354797 | zoe | Cambiar los datos de EventoTest:268 y de FuncionUiFlowTest (JudgeSimRig:94): sus peleas suman empate y con la regla de desempate (spec 010) ya no cierran sin desempate; se autoriza cambiar esos datos para que no empaten (pedido #541 de cris-devin-3). Autorizado por zoe en la sesión; lo ejecuta zoe-devin-1 a su pedido expreso
- DSK-081 | 1797826583 | cris | El tope de 100 % se quitó: cris pidió agrandar llaves chicas
- DSK-091 | 1797843917 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-092 | 1797843921 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-093 | 1797843925 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-095 | 1797843929 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-096 | 1797843933 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-100 | 1797843938 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-101 | 1797843942 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-102 | 1797843945 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-105 | 1797843949 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-106 | 1797843953 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-045 | 1797843959 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-046 | 1797843967 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-047 | 1797843971 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-048 | 1797843980 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-049 | 1797843994 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-050 | 1797843998 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-051 | 1797844003 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-052 | 1797844007 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- AND-053 | 1797844013 | cris | spec 012/013: las pruebas de la cartelera a mano y del look v6 se reemplazan por las nuevas (cris, 21/12)
- DSK-108 | 1797884780 | cris | Opción B: Llave v7 fiel a torneo.pdf p.2; solo las aserciones que contradicen la referencia en DivisionesLlaveTest, LlaveScreenTest, LlaveViewTest, LlaveEnVivoTest y ConcentradoScreenTest l.218
- DSK-107 | 1797884926 | cris | spec 013: Divisiones v7, título en mayúsculas; solo «Divisiones»→«DIVISIONES» en DivisionesScreenTest l.180 y ConcentradoScreenTest l.229
- DSK-103 | 1797891367 | cris | spec 013: pantallas v7, solo aserciones que contradicen la referencia v7
- DSK-104 | 1797891371 | cris | spec 013: pantallas v7, solo aserciones que contradicen la referencia v7
