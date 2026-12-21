package com.sigebox.central.ui.torneo;

import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.all;
import static com.sigebox.central.ui.torneo.ConcentradoScreenTest.textos;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.TorneoService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.central.ui.torneo.TorneoQuery.EstadoDivision;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.model.Esquina;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.torneo.Avance.IdCombate;
import com.sigebox.core.torneo.Llave;
import com.sigebox.core.torneo.Metodo;
import com.sigebox.core.torneo.ResultadoCombate;
import com.sigebox.core.torneo.ResultadoCombate.Ganador;
import com.sigebox.core.torneo.ResultadoCombate.Origen;
import com.sigebox.core.torneo.ResultadoCombate.Votos;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Labeled;
import javafx.scene.control.ScrollPane;
import javafx.scene.image.WritableImage;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.text.Text;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/** DSK-077: la llave de una división antes del sorteo (spec 011 §B, DESIGN §7.9). Datos inventados. */
class LlaveViewTest {

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
    }

    // ------------------------------------------------------------------ rondas y descansos

    @Test
    void dibujaLasRondasDeLaLlaveParaCualquierN() throws Exception {
        assertRondas(1, List.of());
        assertRondas(3, List.of("Semifinal", "Final"));
        assertRondas(6, List.of("Cuartos", "Semifinal", "Final"));
        assertRondas(17, List.of("Dieciseisavos", "Octavos", "Cuartos", "Semifinal", "Final"));
        assertRondas(33, List.of("Ronda de 64", "Dieciseisavos", "Octavos", "Cuartos", "Semifinal", "Final"));
    }

    @Test
    void n6TieneTresRondasYDosDescansosMarcados() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(6), List.of(), false));
            assertEquals(3, rondas(root).size());
            assertEquals(2, nodos(root, "llave-descanso").size());
            return null;
        });
    }

    // ------------------------------------------------------------------ antes del sorteo

    @Test
    void antesDelSorteoLosLugaresDicenLugarN() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(6), List.of(), false));
            var textos = textos(root);
            for (int lugar = 1; lugar <= 6; lugar++) {
                assertTrue(textos.contains("Lugar " + lugar), "falta «Lugar " + lugar + "» en " + textos);
            }
            assertTrue(textos.contains("En curso"), "falta «En curso» en la tarjeta del campeón: " + textos);
            return null;
        });
    }

    @Test
    void conNombresCadaLugarMuestraSuInscrito() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(3), List.of("Ana Ficticia", "Berta Ficticia", "Carla Ficticia"),
                    false));
            var textos = textos(root);
            assertTrue(textos.containsAll(List.of("Ana Ficticia", "Berta Ficticia", "Carla Ficticia")), textos.toString());
            assertFalse(textos.contains("Lugar 1"), textos.toString());
            return null;
        });
    }

    @Test
    void conUnSoloInscritoEseEsElCampeonSinCombates() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(1), List.of("Ana Ficticia Uno"), false));
            var campeon = nodos(root, "llave-campeon");
            assertEquals(1, campeon.size());
            assertTrue(textos(root).contains("Ana Ficticia Uno"), textos(root).toString());
            assertTrue(textos(root).contains("Campeón"), textos(root).toString());
            assertTrue(textos(root).contains("Único inscrito: campeón sin combates."), textos(root).toString());
            assertEquals(0, nodos(root, "llave-caja").size());
            return null;
        });
    }

    // ------------------------------------------------------------------ zoom, desplazamiento, sin cortes

    @Test
    void unaLlaveDe64CabeConDesplazamientoYZoomSinCortarNombres() throws Exception {
        var nombres = new ArrayList<String>();
        for (int i = 1; i <= 64; i++) {
            nombres.add("Maximiliano Hernández de la Cruz Ficticio " + i);
        }
        FxTest.onFx(() -> {
            var sola = montar(new LlaveView(Llave.para(64), nombres, false));
            assertEquals(List.of(), cortados(sola), "hay nombres cortados en la llave de 64");
            return null;
        });
        FxTest.onFx(() -> {
            var root = montar(new LlaveScreen(division(nombres), x -> { }).build());
            assertEquals(List.of(), cortados(root), "hay nombres cortados en la pantalla a 100 %");
            assertEquals(1, all(root).stream().filter(n -> n instanceof ScrollPane).count(), "falta el desplazamiento");
            var acercar = boton(root, "Acercar la llave");
            assertTrue(acercar != null, "falta el control «Acercar la llave»");
            acercar.fire();
            var view = all(root).stream().filter(n -> n instanceof LlaveView).map(LlaveView.class::cast).findFirst();
            assertTrue(view.isPresent(), "falta la llave");
            assertTrue(view.get().getScaleX() > 1.0, "el zoom no cambió");
            root.applyCss();
            root.layout();
            assertEquals(List.of(), cortados(root), "hay textos cortados con zoom acercado");
            return null;
        });
    }

    @Test
    void laListaDeInscritosVaSinAcomodar() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveScreen(division(List.of("Zoe Ficticia", "Ana Ficticia", "Luz Ficticia")),
                    x -> { }).build());
            var textos = textos(root);
            int z = textos.indexOf("Zoe Ficticia");
            int a = textos.indexOf("Ana Ficticia");
            int l = textos.indexOf("Luz Ficticia");
            assertTrue(z >= 0 && a > z && l > a, "la lista no conserva el orden de inscripción: " + textos);
            return null;
        });
    }

    // ------------------------------------------------------------------ campeón, zoom y migas (DSK-077 revisión)

    @Test
    void elCampeonLlevaSuMedallaYSuNombreEnBarlow24() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(1), List.of("Ana Ficticia Uno"), false));
            assertEquals(1, nodos(root, "llave-medalla").size(), "falta la medalla del campeón");
            var nombre = all(root).stream()
                    .filter(n -> n instanceof Labeled l && "Ana Ficticia Uno".equals(l.getText()))
                    .map(Labeled.class::cast).findFirst();
            assertTrue(nombre.isPresent(), "falta el nombre del campeón");
            assertEquals(24.0, nombre.get().getFont().getSize(), 0.01, "el nombre del campeón no mide 24 px");
            return null;
        });
    }

    @Test
    void laTarjetaDelCampeonTieneSuAltoDeContenido() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(3), List.of(), false));
            var tarjeta = nodos(root, "llave-campeon");
            assertEquals(1, tarjeta.size(), "falta la tarjeta del campeón");
            var caja = (VBox) tarjeta.get(0);
            double contenido = 32 + 2; // relleno de 16 px arriba y abajo, más el borde
            for (Node hijo : caja.getChildren()) {
                contenido += hijo.prefHeight(-1);
            }
            contenido += 4 * (caja.getChildren().size() - 1);
            assertTrue(caja.getHeight() <= contenido + 2,
                    "la tarjeta mide " + caja.getHeight() + " y su contenido " + contenido);
            return null;
        });
    }

    @Test
    void alAjustarNoBajaDeOchentaYCincoPorCiento() throws Exception {
        var nombres = nombresFicticios(23);
        FxTest.onFx(() -> {
            var root = montar(new LlaveScreen(division(nombres), x -> { }).build());
            var view = all(root).stream().filter(n -> n instanceof LlaveView).map(LlaveView.class::cast).findFirst();
            assertTrue(view.isPresent(), "falta la llave");
            assertEquals(LlaveScreen.ZOOM_AJUSTE_MIN, view.get().getScaleX(), 1e-6,
                    "una llave de 23 que no cabe debe quedar en el mínimo del ajuste");
            return null;
        });
        FxTest.onFx(() -> {
            var root = montar(new LlaveScreen(division(List.of("Ana Ficticia", "Berta Ficticia")), x -> { }).build());
            var view = all(root).stream().filter(n -> n instanceof LlaveView).map(LlaveView.class::cast).findFirst();
            assertTrue(view.isPresent(), "falta la llave");
            // Una llave chica crece hasta llenar el alto, con tope del 250 % (DSK-081; TEST-CHANGES: cris).
            assertTrue(view.get().getScaleX() >= LlaveScreen.ZOOM_AJUSTE_MIN
                            && view.get().getScaleX() <= LlaveScreen.ZOOM_AJUSTE_MAX,
                    "el ajuste de una llave chica queda entre 85 % y 250 %: " + view.get().getScaleX());
            return null;
        });
    }

    @Test
    void laMigaDePanEscribeSubConEspacio() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveScreen(division(List.of("Ana Ficticia", "Berta Ficticia")), x -> { }).build());
            assertTrue(textos(root).contains("FEMENIL · SUB 15 · 54 KG"), textos(root).toString());
            return null;
        });
    }

    // ------------------------------------------------------------------ capturas (solo con SIGEBOX_SCREENSHOTS)

    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturaLasLlavesN3N6N23EnLosDosTemas() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        FxTest.onFx(() -> {
            Theme.loadFonts();
            Theme.setReducedMotion(true);
            return null;
        });
        for (int n : List.of(3, 6, 23)) {
            for (var mode : Theme.Mode.values()) {
                String suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
                FxTest.onFx(() -> {
                    if (Theme.mode() != mode) {
                        Theme.toggle();
                    }
                    return null;
                });
                var img = FxTest.onFx(() -> {
                    return captura(new LlaveScreen(division(nombresFicticios(n)), x -> { }).build());
                });
                write(out.resolve("llave-n" + n + "-" + suffix + ".png"), img);
            }
        }
    }

    // ------------------------------------------------------------------ resultados (DSK-081)

    @Test
    void elGanadorDeUnCombateConResultadoSeMarcaConSuMetodo() throws Exception {
        FxTest.onFx(() -> {
            var cajas = Map.of(new IdCombate(1, 1), new LlaveView.Caja("Ana", "Bea", Esquina.AZUL, "WO"));
            var root = montar(new LlaveView(Llave.para(2), List.of("Ana", "Bea"), false, cajas, null));
            var ganadores = nodos(root, "llave-ganador");
            assertEquals(1, ganadores.size(), "un ganador marcado");
            assertEquals("Bea", ((Labeled) ganadores.get(0)).getText());
            assertTrue(nodos(root, "llave-insignia").stream().anyMatch(n -> "WO".equals(((Labeled) n).getText())),
                    "el método se ve en la insignia de la tarjeta: " + textos(root));
            assertEquals(1, nodos(root, "llave-palomita").size(), "la palomita marca al ganador");
            return null;
        });
    }

    @Test
    void sinResultadoNingunCombateTieneGanadorMarcado() throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(4), List.of("Ana", "Bea", "Cy", "Di"), false));
            assertTrue(nodos(root, "llave-ganador").isEmpty());
            return null;
        });
    }

    @Test
    void elCampeonSaleDelGanadorDeLaFinal() throws Exception {
        FxTest.onFx(() -> {
            var cajas = Map.of(new IdCombate(1, 1), new LlaveView.Caja("Ana", "Bea", Esquina.ROJA, "5:0"));
            var root = montar(new LlaveView(Llave.para(2), List.of("Ana", "Bea"), false, cajas, "Ana"));
            var campeon = nodos(root, "llave-campeon");
            assertEquals(1, campeon.size());
            assertTrue(textos(campeon.get(0)).contains("Ana"), "campeón: " + textos(campeon.get(0)));
            return null;
        });
    }

    /** Las acciones de la llave (DSK-081) sobre una división real: pelear en vivo, capturar papel y anular. */
    @Nested
    class AccionesDeLaLlave {

        private static final String EVENTO = "ev-acciones";

        @TempDir
        Path dir;

        private Database db;
        private TorneoQuery query;
        private TorneoService torneo;
        private CombateService combates;
        private long division;

        @BeforeEach
        void abrir() throws Exception {
            db = Database.open(dir.resolve("sigebox.db"));
            new FuncionRepository(db).save(new FuncionRepository.FuncionRow(EVENTO, "Copa Inventada", "2026-12-20", 3, 3));
            query = new TorneoQuery(db, () -> Optional.of(EVENTO));
            torneo = query.torneo();
            division = torneo.crearDivision(EVENTO, "femenil", "SUB 15", "54");
            for (int i = 1; i <= 4; i++) {
                torneo.agregarInscrito(EVENTO, division, "Inscrita Ficticia " + i, "Club Ficticio");
            }
            torneo.sortear(EVENTO, division);
            var fights = new FightService(db, new SeatTokens(), () -> LocalDate.of(2026, 12, 20));
            var resultados = new ResultService(db, new ResultService.Broadcaster() {
                @Override
                public void fightEnded(String fightId, MotivoTerminacion reason) {
                }

                @Override
                public void fightClosed(String fightId) {
                }
            });
            combates = new CombateService(db, torneo, fights, resultados);
            FxTest.onFx(() -> {
                Theme.setReducedMotion(true);
                return null;
            });
        }

        @AfterEach
        void cerrar() throws Exception {
            FxTest.onFx(() -> {
                Theme.setReducedMotion(null);
                return null;
            });
            db.close();
        }

        @Test
        void unCombateListoOfrecePelearEnVivoYCapturarPapel() throws Exception {
            var root = pantalla(new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty));
            FxTest.onFx(() -> {
                assertEquals(1, cuantos(root, "Pelear en vivo"), "un solo «Pelear en vivo»: el de la barra");
                assertEquals(1, cuantos(root, "Capturar resultado de papel"));
                assertTrue(textos(root).contains("COMBATE SELECCIONADO · SEMIFINAL 1"), textos(root).toString());
                elegirTarjeta(root, 1);
                assertTrue(textos(root).contains("COMBATE SELECCIONADO · SEMIFINAL 2"), textos(root).toString());
                assertEquals(1, cuantos(root, "Pelear en vivo"), "la barra sigue con un solo botón por acción");
                return null;
            });
        }

        @Test
        void capturarPapelGuardaElResultadoYLaLlaveMuestraAlGanador() throws Exception {
            var papel = new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL);
            var root = pantalla(new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.of(papel), Optional::empty));
            FxTest.onFx(() -> {
                botonConTexto(root, "Capturar resultado de papel").orElseThrow().fire();
                return null;
            });
            var primero = combates.llave(EVENTO, division).combates().get(0);
            assertTrue(primero.papel(), "el combate quedó con resultado de papel");
            FxTest.onFx(() -> {
                // El contenido del desplazamiento aparece tras un pase de CSS y de disposición (como en LlaveScreenTest).
                root.applyCss();
                root.layout();
                var ganadores = nodos(root, "llave-ganador");
                assertEquals(1, ganadores.size(), "el ganador del combate va en negrita; se ve: " + textos(root));
                assertEquals(nombreDe(primero.combate().roja()), ((Labeled) ganadores.get(0)).getText());
                assertTrue(textos(root).contains("WP 3:2 · papel"),
                        "el método, la votación y «papel» se ven en la insignia: " + textos(root));
                return null;
            });
        }

    /** DSK-081: una llave chica llena el alto de la ventana; una grande no pasa del 100 % (spec 011, DESIGN §5). */
    @Test
    void unaLlaveChicaLlenaElAltoDeLaVentana() throws Exception {
        FxTest.onFx(() -> {
            var llave = new LlaveView(Llave.para(4), List.of("Ana", "Bea", "Cy", "Di"), false);
            double z = LlaveScreen.escalaAjustada(llave.getPrefWidth(), llave.getPrefHeight(), 5000,
                    LlaveScreen.ALTO_LLAVE);
            assertTrue(z * llave.getPrefHeight() >= 0.9 * LlaveScreen.ALTO_LLAVE,
                    "N=4 llena el alto: escala " + z + " de " + llave.getPrefHeight() + " px");
            assertTrue(z <= LlaveScreen.ZOOM_AJUSTE_MAX, "tope del 250 %: " + z);
            return null;
        });
    }

    @Test
    void unaLlaveGrandeNoPasaDelCienPorCiento() throws Exception {
        FxTest.onFx(() -> {
            var nombres = new ArrayList<String>();
            for (int i = 1; i <= 23; i++) {
                nombres.add("Inscrita " + i);
            }
            var llave = new LlaveView(Llave.para(23), nombres, false);
            double z = LlaveScreen.escalaAjustada(llave.getPrefWidth(), llave.getPrefHeight(), 5000,
                    LlaveScreen.ALTO_LLAVE);
            assertTrue(z <= 1.0, "N=23 no pasa del 100 %: " + z);
            assertTrue(z >= LlaveScreen.ZOOM_AJUSTE_MIN, "y no baja del 85 %: " + z);
            return null;
        });
    }

        @Test
        void conUnResultadoLaLlaveEstaBloqueadaYQueSigueApuntaAlSiguienteCombate() throws Exception {
            var papel = new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL);
            var root = pantalla(new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.of(papel), Optional::empty));
            FxTest.onFx(() -> {
                botonConTexto(root, "Capturar resultado de papel").orElseThrow().fire();
                return null;
            });
            FxTest.onFx(() -> {
                root.applyCss();
                root.layout();
                var texto = textos(root);
                assertTrue(texto.contains("Con resultados la llave ya no se sortea."),
                        "con un resultado la llave se ve bloqueada: " + texto);
                assertEquals(1, nodos(root, "llave-candado").size(), "la línea de bloqueo lleva el candado");
                assertTrue(botonConTexto(root, "Volver a sortear").isEmpty(), "ya no se vuelve a sortear");
                assertTrue(texto.contains("COMBATE SELECCIONADO · SEMIFINAL 2"),
                        "la barra apunta al combate 2: " + texto);
                return null;
            });
        }

        @Test
        void elResultadoDeLaCajaDiceQuienGanoComoSeCapturo() throws Exception {
            var papel = new ResultadoCombate(Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), Origen.PAPEL);
            var root = pantalla(new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.of(papel), Optional::empty));
            FxTest.onFx(() -> {
                botonConTexto(root, "Capturar resultado de papel").orElseThrow().fire();
                return null;
            });
            FxTest.onFx(() -> {
                root.applyCss();
                root.layout();
                assertTrue(textos(root).contains("WP 3:2 · papel"),
                        "la insignia dice cómo ganó: " + textos(root));
                assertEquals(1, nodos(root, "llave-ganador").size(), "y la tarjeta marca a quién ganó");
                return null;
            });
        }

        @Test
        void anularPideMotivoYSinElNoSeAnula() throws Exception {
            var papel = new ResultadoCombate(Ganador.AZUL, Metodo.WO, null, null, Origen.PAPEL);
            var motivo = new AtomicReference<Optional<String>>(Optional.empty());
            var root = pantalla(new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.of(papel), motivo::get));
            FxTest.onFx(() -> {
                botonConTexto(root, "Capturar resultado de papel").orElseThrow().fire();
                return null;
            });
            FxTest.onFx(() -> {
                // La barra pasa al siguiente combate listo; el de papel se elige con un clic en su tarjeta.
                elegirTarjeta(root, 0);
                botonConTexto(root, "Anular resultado").orElseThrow().fire();
                return null;
            });
            assertTrue(combates.llave(EVENTO, division).combates().get(0).papel(), "sin motivo no se anula");

            motivo.set(Optional.of("se capturó el combate equivocado"));
            FxTest.onFx(() -> {
                elegirTarjeta(root, 0);
                botonConTexto(root, "Anular resultado").orElseThrow().fire();
                return null;
            });
            assertFalse(combates.llave(EVENTO, division).combates().get(0).papel(), "con motivo se anula");
        }

        /** Capturas de la llave con un combate con resultado de papel y otro listo, en los dos temas (DSK-081). */
        @Test
        @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
        void capturaLaLlaveConResultadosEnLosDosTemas() throws Exception {
            var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
            Files.createDirectories(out);
            long primero = combates.llave(EVENTO, division).combates().get(0).id();
            combates.capturarPapel(EVENTO, primero, Ganador.ROJA, Metodo.WP, null, new Votos(3, 2), null, null);
            FxTest.onFx(() -> {
                Theme.loadFonts();
                Theme.setReducedMotion(true);
                return null;
            });
            var acciones = new LlaveScreen.Acciones(combates, (r, s, m) -> Optional.empty(), Optional::empty);
            for (var mode : Theme.Mode.values()) {
                String suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
                FxTest.onFx(() -> {
                    if (Theme.mode() != mode) {
                        Theme.toggle();
                    }
                    return null;
                });
                var img = FxTest.onFx(() -> {
                    var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division)
                            .findFirst().orElseThrow();
                    // 1000 px de alto: la llave y, debajo, inscritos y combates (DSK-081).
                    return captura(new LlaveScreen(query, db, vista, x -> { }, new DivisionesScreenTest.Dialogos(),
                            MoverLugarDialog::mostrar, acciones).build(), 1280, 1000);
                });
                // Nombres de .uak-shots: 1280.png (claro) y 390.png; el oscuro va aparte.
                write(out.resolve(mode == Theme.Mode.LIGHT ? "1280.png" : "1280-oscuro.png"), img);
                if (mode == Theme.Mode.LIGHT) {
                    var movil = FxTest.onFx(() -> {
                        var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division)
                                .findFirst().orElseThrow();
                        return captura(new LlaveScreen(query, db, vista, x -> { }, new DivisionesScreenTest.Dialogos(),
                                MoverLugarDialog::mostrar, acciones).build(), 390, 844);
                    });
                    write(out.resolve("390.png"), movil);
                }
            }
        }

        /** La pantalla dentro de una escena con su tema: sin escena, el desplazamiento de la llave no se arma. */
        private Parent pantalla(LlaveScreen.Acciones acciones) throws Exception {
            return FxTest.onFx(() -> {
                var vista = query.divisiones(EVENTO).stream().filter(v -> v.division().id() == division)
                        .findFirst().orElseThrow();
                var root = new StackPane(new LlaveScreen(query, db, vista, x -> { },
                        new DivisionesScreenTest.Dialogos(), MoverLugarDialog::mostrar, acciones).build());
                root.getStyleClass().add("app-root");
                var scene = new Scene(root, 1280, 800);
                Theme.apply(scene);
                return root;
            });
        }

        /** El botón cuyo texto visible es {@code texto} (las acciones de la llave se buscan por lo que lee la mesa). */
        private Optional<Button> botonConTexto(Node root, String texto) {
            return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText()))
                    .map(Button.class::cast).findFirst();
        }

        private String nombreDe(Long inscritoId) {
            return torneo.inscritos(EVENTO).stream().filter(i -> i.id() == inscritoId).findFirst()
                    .orElseThrow().nombre();
        }

        /** Un clic en la {@code i}-ésima tarjeta de combate: la elige para la barra «Combate seleccionado». */
        private void elegirTarjeta(Node root, int i) {
            // El contenido del desplazamiento aparece tras un pase de CSS y de disposición.
            ((Parent) root).applyCss();
            ((Parent) root).layout();
            var tarjeta = nodos(root, "llave-caja").get(i);
            javafx.event.Event.fireEvent(tarjeta, new javafx.scene.input.MouseEvent(
                    javafx.scene.input.MouseEvent.MOUSE_CLICKED, 5, 5, 5, 5, javafx.scene.input.MouseButton.PRIMARY, 1,
                    false, false, false, false, true, false, false, false, false, true, null));
        }

        private long cuantos(Node root, String texto) {
            return all(root).stream().filter(n -> n instanceof Button b && texto.equals(b.getText())).count();
        }
    }

    // ------------------------------------------------------------------ auxiliares

    private static void assertRondas(int n, List<String> esperadas) throws Exception {
        FxTest.onFx(() -> {
            var root = montar(new LlaveView(Llave.para(n), List.of(), false));
            assertEquals(esperadas, rondas(root), "rondas de N = " + n);
            int cajas = nodos(root, "llave-caja").size();
            assertEquals(Math.max(0, Llave.para(n).tamano() - 1), cajas, "combates de N = " + n);
            return null;
        });
    }

    private static List<String> rondas(Node root) {
        return nodos(root, "llave-ronda-nombre").stream().map(n -> ((Labeled) n).getText()).toList();
    }

    static List<Node> nodos(Node root, String clase) {
        return all(root).stream().filter(n -> n.getStyleClass().contains(clase)).toList();
    }

    /** Textos con «…» en la pantalla: un nombre cortado por el ancho de su caja. */
    static List<String> cortados(Node root) {
        var out = new ArrayList<String>();
        for (var n : all(root)) {
            if (n instanceof Labeled l && l.getText() != null && !l.getText().isEmpty()
                    && n.lookup(".text") instanceof Text t && !t.getText().equals(l.getText())) {
                out.add(l.getText() + " -> " + t.getText());
            }
        }
        return out;
    }

    static Button boton(Node root, String accesible) {
        return all(root).stream()
                .filter(n -> n instanceof Button b && accesible.equals(b.getAccessibleText()))
                .map(Button.class::cast).findFirst().orElse(null);
    }

    /** La pantalla como la muestra la app: dentro del fondo de la ventana y de un desplazamiento de página. */
    private static WritableImage captura(Node nodo) {
        return captura(nodo, 1280, 800);
    }

    /** Una captura de {@code nodo} en una ventana de {@code ancho × alto}, con el tema activo. */
    private static WritableImage captura(Node nodo, double ancho, double alto) {
        var page = new VBox(nodo);
        page.getStyleClass().add("content");
        var scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        var root = new BorderPane(scroll);
        root.getStyleClass().add("app-root");
        var scene = new Scene(root, ancho, alto);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        return scene.snapshot(null);
    }

    private static Parent montar(Node nodo) {
        return montar(nodo, 1280, 800);
    }

    private static Parent montar(Node nodo, double ancho, double alto) {
        var root = new StackPane(nodo);
        root.getStyleClass().add("app-root");
        var scene = new Scene(root, ancho, alto);
        Theme.apply(scene);
        root.applyCss();
        root.layout();
        return root;
    }

    private static VistaDivision division(List<String> nombres) {
        var inscritos = new ArrayList<Inscrito>();
        for (int i = 0; i < nombres.size(); i++) {
            inscritos.add(new Inscrito(i + 1, 1, nombres.get(i), "Club Ficticio", false));
        }
        var d = new Division(1, "femenil", "SUB 15", "54", null, 1, nombres.size(), false);
        return new VistaDivision(d, EstadoDivision.SIN_SORTEAR, inscritos);
    }

    private static List<String> nombresFicticios(int n) {
        var out = new ArrayList<String>();
        for (int i = 1; i <= n; i++) {
            out.add("Inscrito Ficticio " + i);
        }
        return out;
    }

    private static void write(Path file, WritableImage img) throws Exception {
        int w = (int) img.getWidth();
        int h = (int) img.getHeight();
        var buf = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        var px = img.getPixelReader();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                buf.setRGB(x, y, px.getArgb(x, y));
            }
        }
        ImageIO.write(buf, "png", file.toFile());
    }
}
