package com.sigebox.central.ui.rounds;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.db.DivisionRepository.DivisionRow;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.PeleadorRepository;
import com.sigebox.central.db.PeleadorRepository.PeleadorRow;
import com.sigebox.central.server.JudgeHub;
import com.sigebox.central.server.JudgeHub.Enlace;
import com.sigebox.central.server.JudgeHub.Presencia;
import com.sigebox.central.server.SeatTokens;
import com.sigebox.central.server.ServerEvents;
import com.sigebox.central.service.DescuentoService;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.ResultService;
import com.sigebox.central.service.RoundService;
import com.sigebox.central.service.TerminationService;
import com.sigebox.central.ui.termination.TerminarEnVivo;
import com.sigebox.central.ui.theme.FxTest;
import com.sigebox.central.ui.theme.Theme;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.Pelea;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.WritableImage;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-110 en En vivo: el club de cada esquina va bajo su nombre, en su tarjeta (ADR 0009, guía v7 §En vivo, texto-2).
 * Sin club no se ve ni ocupa sitio; Roja y Azul no se cruzan; al pasar a una pelea sin club no queda el anterior; a
 * 1100 × 700 con cinco jueces, nombres largos y un club de 60 caracteres, las tarjetas siguen alineadas y no se
 * recorta más que sin clubes.
 */
class EnVivoClubTest {

    @TempDir
    Path dir;

    /** Ids de las etiquetas de club (solo lectura en las pruebas; no tienen estilo propio). */
    private static final String CLUB_ROJA = "envivo-club-roja";
    private static final String CLUB_AZUL = "envivo-club-azul";

    private static final String F = "pelea-1";
    private static final String F2 = "pelea-2";
    private static final List<String> JUECES_3 = List.of("Ana Torres", "María López", "Diego Cruz");
    private static final List<String> JUECES_5 = List.of("Fernanda Castillo Ramírez de la Sierra",
            "María Guadalupe López Hernández", "Diego Alejandro Cruz Mendoza", "Luis Enrique Vega Ortiz",
            "Ana Patricia Torres Gallardo");
    private static final String ROJA_LARGA = "Marco Antonio Reyes Villanueva de la Cruz";
    private static final String AZUL_LARGA = "Luis Enrique Vega Ortiz Hernández";
    private static final String CLUB_60 = "Club Deportivo Renacimiento Boxístico Colonia Santa Cruz Sur";

    @BeforeAll
    static void fx() throws Exception {
        FxTest.start();
        FxTest.onFx(() -> {
            Theme.loadFonts();
            return null;
        });
    }

    /** Una pantalla de En vivo con sus peleas, como la app: jueces, round 2 abierto y la pelea que muestra. */
    private static final class Pantalla implements AutoCloseable {

        final Database db;
        final RoundService rounds;
        final DescuentoService descuentos;
        final TerminarEnVivo terminar;
        final FuncionService funciones;
        final List<Presencia> presencias = new CopyOnWriteArrayList<>();
        final AtomicReference<String> actual = new AtomicReference<>();

        Pantalla(Path dir) throws java.io.IOException {
            java.nio.file.Files.createDirectories(dir);
            db = Database.open(dir.resolve("sigebox.db"));
            funciones = new FuncionService(db, new FightService(db, new SeatTokens(),
                    () -> LocalDate.of(2026, 12, 1)));
            rounds = new RoundService(db, new RoundService.Broadcaster() {
                @Override
                public void roundOpened(String fightId, int round) {
                }

                @Override
                public void roundClosed(String fightId, int round, boolean forced) {
                }
            }, () -> 5_000L);
            descuentos = new DescuentoService(db, ServerEvents.NONE, () -> 5_000L);
            terminar = new TerminarEnVivo(new TerminationService(db, (f, m) -> { }, () -> 65_000L),
                    new ResultService(db, new ResultService.Broadcaster() {
                        @Override
                        public void fightEnded(String fightId, MotivoTerminacion reason) {
                        }

                        @Override
                        public void fightClosed(String fightId) {
                        }
                    }), (owner, punto) -> Optional.empty(), closed -> { });
            for (int seat = 1; seat <= 5; seat++) {
                presencias.add(new Presencia(seat, Enlace.CONECTADO, 103_000));
            }
        }

        /** El combate que clubes() deja listo, a la espera de su pelea. */
        private Long combatePendiente;

        /** Una pelea en curso con sus jueces (en orden de asiento) y el round 2 abierto. */
        void pelea(String id, String roja, String azul, List<String> jueces) {
            new PeleaRepository(db).save(new Pelea(id, roja, azul, 3, jueces.size(), EstadoPelea.EN_CURSO,
                    "2026-12-01"));
            if (combatePendiente != null) { // el combate de clubes() apunta a su pelea ya guardada (clave externa)
                new CombateRepository(db).asignarPelea(combatePendiente, id);
                combatePendiente = null;
            }
            var lugares = new LugarJuezRepository(db);
            for (int seat = 1; seat <= jueces.size(); seat++) {
                lugares.save(new LugarJuez(id, seat, jueces.get(seat - 1), "D-" + seat, "fp",
                        EstadoConexion.CONECTADO, "central", 1L));
            }
            rounds.openRound(id, 1);
            rounds.closeRound(id, 1, RoundService.CONFIRM_WORD);
            rounds.openRound(id, 2);
        }

        /** El combate de la pelea en una división, con el club de cada esquina ({@code null} = sin club). */
        void clubes(String id, String roja, String azul, String clubRoja, String clubAzul) {
            var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas(roja, azul)));
            long division = new DivisionRepository(db).save(new DivisionRow(0, f.id(), "Varonil", "Juvenil", "60 kg",
                    "Varonil · Juvenil · 60 kg", 1));
            var peleadores = new PeleadorRepository(db);
            peleadores.save(new PeleadorRow(0, f.id(), roja, clubRoja, "Varonil", "Juvenil", "60 kg", false));
            peleadores.save(new PeleadorRow(0, f.id(), azul, clubAzul, "Varonil", "Juvenil", "60 kg", false));
            var combates = new CombateRepository(db);
            long combate = combates.save(new CombateRow(0, division, 1, 1, null, null, null, null, false));
            combatePendiente = combate; // se asigna en pelea(): la pelea todavía no existe, y crear el evento no debe ver una pelea abierta
        }

        /** La pantalla de En vivo; sigue la pelea que diga {@link #actual}. Se llama en el hilo de JavaFX. */
        Node pantalla() {
            return RoundsScreen.build(rounds, descuentos, new DescuentosPanel.Ask() {
                @Override
                public Optional<Integer> round(String pregunta, List<Integer> opciones, int actual) {
                    return Optional.empty();
                }

                @Override
                public Optional<String> motivo(String pregunta) {
                    return Optional.empty();
                }
            }, actual::get, () -> { }, terminar, new JudgeHub.Presencias() {
                @Override
                public List<Presencia> presencia(String fightId) {
                    return new ArrayList<>(presencias);
                }

                @Override
                public long ahora() {
                    return 105_000;
                }
            });
        }

        @Override
        public void close() {
            db.close();
        }
    }

    /** La tarjeta de una esquina: la que tiene la clase de su color. */
    private static Node tarjeta(Node pantalla, boolean roja) {
        return pantalla.lookup(roja ? ".envivo-esquina-red" : ".envivo-esquina-blue");
    }

    private static Label etiqueta(Node pantalla, String id) {
        return (Label) pantalla.lookup("#" + id);
    }

    private static Label nombre(Node tarjeta) {
        return (Label) tarjeta.lookup(".envivo-nombre");
    }

    /** {@code true} si {@code n} cuelga de {@code ancestro} en la escena. */
    private static boolean dentro(Node n, Node ancestro) {
        for (Node p = n; p != null; p = p.getParent()) {
            if (p == ancestro) {
                return true;
            }
        }
        return false;
    }

    private static double arriba(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMinY();
    }

    private static double abajo(Node n) {
        return n.localToScene(n.getBoundsInLocal()).getMaxY();
    }

    @Test
    void enVivoMuestraElClubBajoElNombre() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.clubes(F, "Marco Reyes", "Luis Vega", "Club Tlalpan", "Club Coyoacán");
            p.pelea(F, "Marco Reyes", "Luis Vega", JUECES_3);
            p.actual.set(F);
            FxTest.onFx(() -> {
                var pantalla = p.pantalla();
                var escena = EnVivoEscena.montar(pantalla, 1280, 800);
                try {
                    var roja = etiqueta(pantalla, CLUB_ROJA);
                    var azul = etiqueta(pantalla, CLUB_AZUL);
                    assertNotNull(roja, "En vivo no muestra el club de la esquina roja");
                    assertNotNull(azul, "En vivo no muestra el club de la esquina azul");
                    assertEquals("Club Tlalpan", roja.getText());
                    assertEquals("Club Coyoacán", azul.getText());
                    assertTrue(roja.isVisible() && roja.isManaged(), "el club rojo no se ve");
                    assertTrue(dentro(roja, tarjeta(pantalla, true)), "el club rojo no está en la tarjeta roja");
                    assertTrue(arriba(roja) >= abajo(nombre(tarjeta(pantalla, true))) - 1,
                            "el club rojo no va bajo el nombre rojo");
                } finally {
                    escena.desmontar();
                }
                return null;
            });
        }
    }

    @Test
    void losClubesNoSeCruzan() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.clubes(F, "Marco Reyes", "Luis Vega", "Club Tlalpan", "Club Coyoacán");
            p.pelea(F, "Marco Reyes", "Luis Vega", JUECES_3);
            p.actual.set(F);
            FxTest.onFx(() -> {
                var pantalla = p.pantalla();
                var escena = EnVivoEscena.montar(pantalla, 1280, 800);
                try {
                    var roja = tarjeta(pantalla, true);
                    var azul = tarjeta(pantalla, false);
                    assertNotNull(etiqueta(pantalla, CLUB_ROJA), "falta el club rojo");
                    assertNotNull(etiqueta(pantalla, CLUB_AZUL), "falta el club azul");
                    assertEquals("Club Tlalpan", etiqueta(pantalla, CLUB_ROJA).getText());
                    assertEquals("Club Coyoacán", etiqueta(pantalla, CLUB_AZUL).getText());
                    assertTrue(dentro(etiqueta(pantalla, CLUB_ROJA), roja), "el club rojo cae en la tarjeta azul");
                    assertTrue(dentro(etiqueta(pantalla, CLUB_AZUL), azul), "el club azul cae en la tarjeta roja");
                    assertEquals("Marco Reyes", nombre(roja).getText());
                    assertEquals("Luis Vega", nombre(azul).getText());
                } finally {
                    escena.desmontar();
                }
                return null;
            });
        }
    }

    @Test
    void sinClubLaEtiquetaNoSeVeNiOcupaSitio() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.pelea(F, "Marco Reyes", "Luis Vega", JUECES_3);
            p.actual.set(F);
            FxTest.onFx(() -> {
                var pantalla = p.pantalla();
                var escena = EnVivoEscena.montar(pantalla, 1280, 800);
                try {
                    for (var id : List.of(CLUB_ROJA, CLUB_AZUL)) {
                        var club = etiqueta(pantalla, id);
                        assertNotNull(club, "falta la etiqueta " + id + " (debe existir y estar oculta)");
                        assertFalse(club.isVisible(), id + " se ve sin club");
                        assertFalse(club.isManaged(), id + " ocupa sitio sin club");
                        assertTrue(club.getText() == null || club.getText().isEmpty(), id + " tiene texto sin club");
                    }
                } finally {
                    escena.desmontar();
                }
                return null;
            });
        }
    }

    @Test
    void alPasarAUnaPeleaSinClubNoQuedaElAnterior() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.clubes(F, "Marco Reyes", "Luis Vega", "Club Tlalpan", "Club Coyoacán");
            p.pelea(F, "Marco Reyes", "Luis Vega", JUECES_3);
            p.pelea(F2, "Sin Club Roja", "Sin Club Azul", JUECES_3);
            p.actual.set(F);
            var escena = FxTest.onFx(() -> {
                var pantalla = p.pantalla();
                var e = EnVivoEscena.montar(pantalla, 1280, 800);
                assertNotNull(etiqueta(pantalla, CLUB_ROJA), "falta el club rojo de la pelea con club");
                assertEquals("Club Tlalpan", etiqueta(pantalla, CLUB_ROJA).getText());
                return e;
            });
            try {
                p.actual.set(F2);
                // La pantalla se refresca cada 500 ms: se espera a ese refresco antes de mirar.
                Thread.sleep(1_200);
                FxTest.onFx(() -> {
                    var pantalla = escena.scene.getRoot();
                    assertEquals("Sin Club Roja", nombre(tarjeta(pantalla, true)).getText(),
                            "la pantalla no cambió de pelea: la prueba no mira lo que debe");
                    for (var id : List.of(CLUB_ROJA, CLUB_AZUL)) {
                        var club = etiqueta(pantalla, id);
                        assertNotNull(club, "falta la etiqueta " + id + " tras cambiar de pelea");
                        assertFalse(club.isVisible(), id + " conserva el club de la pelea anterior");
                        assertFalse(club.isManaged(), id + " ocupa sitio tras cambiar de pelea");
                        assertTrue(club.getText() == null || club.getText().isEmpty(),
                                id + " conserva texto: " + club.getText());
                    }
                    return null;
                });
            } finally {
                FxTest.onFx(() -> {
                    escena.desmontar();
                    return null;
                });
            }
        }
    }

    @Test
    void sinPeleaEnCursoNoQuedaNingunClub() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.clubes(F, "Marco Reyes", "Luis Vega", "Club Tlalpan", "Club Coyoacán");
            p.pelea(F, "Marco Reyes", "Luis Vega", JUECES_3);
            p.actual.set(F);
            var escena = FxTest.onFx(() -> {
                var e = EnVivoEscena.montar(p.pantalla(), 1280, 800);
                assertNotNull(etiqueta(e.scene.getRoot(), CLUB_ROJA), "falta el club rojo con pelea en curso");
                return e;
            });
            try {
                p.actual.set(null);
                Thread.sleep(1_200);
                FxTest.onFx(() -> {
                    var pantalla = escena.scene.getRoot();
                    for (var id : List.of(CLUB_ROJA, CLUB_AZUL)) {
                        var club = etiqueta(pantalla, id);
                        assertNotNull(club, "falta la etiqueta " + id + " sin pelea en curso");
                        assertFalse(club.isVisible(), id + " sigue visible sin pelea en curso: " + club.getText());
                        assertTrue(club.getText() == null || club.getText().isEmpty(),
                                id + " conserva texto sin pelea en curso: " + club.getText());
                    }
                    return null;
                });
            } finally {
                FxTest.onFx(() -> {
                    escena.desmontar();
                    return null;
                });
            }
        }
    }

    /** Lo que se mide de En vivo en 1100 × 700: qué tanto desborda, si las tarjetas van alineadas y si caben. */
    private record Medida(double desborde, boolean alineadas, boolean cabe, double anchoClub, double anchoTarjeta,
            boolean envuelto) {}

    private static Medida medir(Pantalla p, double ancho, double alto) throws Exception {
        return FxTest.onFx(() -> {
            var pantalla = p.pantalla();
            var escena = EnVivoEscena.montar(pantalla, ancho, alto);
            try {
                var roja = tarjeta(pantalla, true);
                var azul = tarjeta(pantalla, false);
                boolean alineadas = Math.abs(arriba(roja) - arriba(azul)) < 1
                        && Math.abs(abajo(roja) - abajo(azul)) < 1;
                boolean cabe = escena.cabeALoAncho(pantalla) && escena.cabeALoAncho(roja)
                        && escena.cabeALoAncho(azul);
                var club = etiqueta(pantalla, CLUB_ROJA);
                boolean envuelto = club != null && club.isVisible() && club.isWrapText();
                return new Medida(escena.desborde(), alineadas, cabe,
                        club == null ? 0 : club.getWidth(), roja.getBoundsInParent().getWidth(), envuelto);
            } finally {
                escena.desmontar();
            }
        });
    }

    @Test
    void a1100x700ConCincoJuecesYClubLargoLasTarjetasSiguenAlineadas() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.clubes(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández", CLUB_60,
                    CLUB_60);
            p.pelea(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández", JUECES_5);
            p.actual.set(F);
            assertEquals(60, CLUB_60.length());
            var m = medir(p, 1100, 700);
            assertTrue(m.alineadas(), "las tarjetas de esquina no van alineadas: " + m);
            assertTrue(m.cabe(), "algo de En vivo se sale a los lados a 1100 × 700: " + m);
            assertFalse(m.envuelto(), "el club de 60 caracteres debe ir en una línea con elipsis: " + m);
            assertTrue(m.anchoClub() <= m.anchoTarjeta(), "el club se sale de su tarjeta: " + m);
        }
    }

    @Test
    void conUnaSolaEsquinaConClubLasTarjetasSiguenAlineadas() throws Exception {
        try (var p = new Pantalla(dir)) {
            p.clubes(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández", CLUB_60,
                    null);
            p.pelea(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández", JUECES_5);
            p.actual.set(F);
            var m = medir(p, 1100, 700);
            assertTrue(m.alineadas(), "con club en una sola esquina las tarjetas no van alineadas: " + m);
            assertTrue(m.cabe(), "con club en una sola esquina algo se sale a los lados: " + m);
        }
    }

    /** El texto «Descuentos» dentro de una tarjeta de esquina. */
    private static Label descuentos(Node tarjeta) {
        for (Node n : tarjeta.lookupAll(".label")) {
            if (n instanceof Label l && "Descuentos".equals(l.getText())) {
                return l;
            }
        }
        return null;
    }

    /** Con clubes solo en una esquina: botones y «Descuentos» a la misma altura, y la otra esquina reserva su línea. */
    private void alMismoAltoConUnaSolaEsquina(String clubRoja, String clubAzul, String quien) throws Exception {
        try (var p = new Pantalla(dir.resolve(quien))) {
            p.clubes(F, ROJA_LARGA, AZUL_LARGA, clubRoja, clubAzul);
            p.pelea(F, ROJA_LARGA, AZUL_LARGA, JUECES_5);
            p.actual.set(F);
            FxTest.onFx(() -> {
                var pantalla = p.pantalla();
                var escena = EnVivoEscena.montar(pantalla, 1100, 700);
                try {
                    var botonRoja = pantalla.lookup("#" + DescuentosPanel.ROJA_ID);
                    var botonAzul = pantalla.lookup("#" + DescuentosPanel.AZUL_ID);
                    assertNotNull(botonRoja, "falta el botón de la roja");
                    assertNotNull(botonAzul, "falta el botón de la azul");
                    assertEquals(arriba(botonRoja), arriba(botonAzul), 1,
                            "con club en una sola esquina, «Aplicar −1» queda a distinta altura");
                    var dRoja = descuentos(tarjeta(pantalla, true));
                    var dAzul = descuentos(tarjeta(pantalla, false));
                    assertNotNull(dRoja, "falta «Descuentos» en la tarjeta roja");
                    assertNotNull(dAzul, "falta «Descuentos» en la tarjeta azul");
                    assertEquals(arriba(dRoja), arriba(dAzul), 1,
                            "con club en una sola esquina, «Descuentos» queda a distinta altura");
                    for (var id : List.of(CLUB_ROJA, CLUB_AZUL)) {
                        var club = etiqueta(pantalla, id);
                        assertNotNull(club, "falta la etiqueta " + id);
                        assertTrue(club.isManaged(), id + " debe reservar su línea cuando alguna esquina tiene club");
                    }
                    var vacia = (clubRoja == null ? etiqueta(pantalla, CLUB_ROJA) : etiqueta(pantalla, CLUB_AZUL));
                    assertTrue(vacia.getText() == null || vacia.getText().isEmpty(),
                            "la esquina sin club no debe tener texto: " + vacia.getText());
                } finally {
                    escena.desmontar();
                }
                return null;
            });
        }
    }

    @Test
    void conUnaSolaEsquinaConClubLosBotonesYDescuentosQuedanALaMismaAltura() throws Exception {
        alMismoAltoConUnaSolaEsquina(CLUB_60, null, "roja");
    }

    @Test
    void conSoloLaAzulConClubLosBotonesYDescuentosQuedanALaMismaAltura() throws Exception {
        alMismoAltoConUnaSolaEsquina(null, CLUB_60, "azul");
    }

    @Test
    void conClubesNoSeRecortaMasQueSinClubes() throws Exception {
        try (var sin = new Pantalla(dir.resolve("sin"))) {
            sin.pelea(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández", JUECES_5);
            sin.actual.set(F);
            var base = medir(sin, 1100, 700);
            try (var con = new Pantalla(dir.resolve("con"))) {
                con.clubes(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández",
                        CLUB_60, CLUB_60);
                con.pelea(F, "Marco Antonio Reyes Villanueva de la Cruz", "Luis Enrique Vega Ortiz Hernández",
                        JUECES_5);
                con.actual.set(F);
                var m = medir(con, 1100, 700);
                assertTrue(m.desborde() <= base.desborde() + 0.5,
                        "con club se recorta más que sin club: con " + m + " · sin " + base);
            }
        }
    }

    /**
     * Capturas de DSK-110 para revisar: En vivo con cinco jueces y nombres largos, con club, sin club y con club en una
     * sola esquina, en claro y oscuro. No corre en CI: solo con {@code SIGEBOX_SCREENSHOTS=<carpeta>}. Al final deja el
     * tema como estaba.
     */
    @Test
    @EnabledIfEnvironmentVariable(named = "SIGEBOX_SCREENSHOTS", matches = ".+")
    void capturasDeEnVivoConYSinClub() throws Exception {
        var out = Path.of(System.getenv("SIGEBOX_SCREENSHOTS"));
        Files.createDirectories(out);
        var original = FxTest.onFx(Theme::mode);
        try {
            try (var p = new Pantalla(dir.resolve("club"))) {
                p.clubes(F, ROJA_LARGA, AZUL_LARGA, CLUB_60, CLUB_60);
                p.pelea(F, ROJA_LARGA, AZUL_LARGA, JUECES_5);
                p.actual.set(F);
                capturar(out, "01-envivo-1100x700-club-largo", p, 1100, 700);
                capturar(out, "04-envivo-1280x800-club-largo", p, 1280, 800);
            }
            try (var p = new Pantalla(dir.resolve("sin"))) {
                p.pelea(F, ROJA_LARGA, AZUL_LARGA, JUECES_5);
                p.actual.set(F);
                capturar(out, "02-envivo-1100x700-sin-club", p, 1100, 700);
            }
            try (var p = new Pantalla(dir.resolve("una"))) {
                p.clubes(F, ROJA_LARGA, AZUL_LARGA, CLUB_60, null);
                p.pelea(F, ROJA_LARGA, AZUL_LARGA, JUECES_5);
                p.actual.set(F);
                capturar(out, "03-envivo-1100x700-club-solo-roja", p, 1100, 700);
            }
        } finally {
            FxTest.onFx(() -> {
                if (Theme.mode() != original) {
                    Theme.toggle();
                }
                return null;
            });
        }
    }

    private static void capturar(Path out, String nombre, Pantalla p, double ancho, double alto) throws Exception {
        for (var mode : Theme.Mode.values()) {
            FxTest.onFx(() -> {
                if (Theme.mode() != mode) {
                    Theme.toggle();
                }
                return null;
            });
            var suffix = mode == Theme.Mode.LIGHT ? "claro" : "oscuro";
            write(out.resolve(nombre + "-" + suffix + ".png"), FxTest.onFx(() -> {
                var escena = EnVivoEscena.montar(p.pantalla(), ancho, alto);
                try {
                    return escena.scene.snapshot(null);
                } finally {
                    escena.desmontar();
                }
            }));
        }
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
