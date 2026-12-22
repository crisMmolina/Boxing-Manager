package com.sigebox.central.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sigebox.central.db.CombateRepository;
import com.sigebox.central.db.CombateRepository.CombateRow;
import com.sigebox.central.db.Database;
import com.sigebox.central.db.DivisionRepository;
import com.sigebox.central.db.DivisionRepository.DivisionRow;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.PeleadorRepository;
import com.sigebox.central.db.PeleadorRepository.PeleadorRow;
import com.sigebox.central.server.JudgeHubTest.FakeConn;
import com.sigebox.central.server.JudgeHubTest.Phone;
import com.sigebox.central.service.FightService;
import com.sigebox.central.service.FuncionService;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.State;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * DSK-110 (ADR 0009): el club de cada esquina sale de {@code peleador.club} del combate de la pelea y viaja en
 * {@code JOIN_APPROVED}, {@code STATE} y {@code NEXT_FIGHT}. Sin combate (evento anterior) o sin club, el campo se omite.
 */
class JudgeHubClubTest {

    @TempDir
    Path dir;

    private Database db;
    private SeatTokens tokens;
    private JudgeHub hub;
    private FuncionService funciones;
    private FightService fights;

    @BeforeEach
    void setUp() {
        db = Database.open(dir.resolve("sigebox.db"));
        tokens = new SeatTokens();
        hub = new JudgeHub(db, tokens, ServerEvents.NONE, Duration.ofSeconds(30), () -> 1_000L);
        fights = new FightService(db, tokens, () -> LocalDate.of(2026, 10, 26));
        funciones = new FuncionService(db, fights);
        funciones.alSiguiente(hub::nextFight);
    }

    @AfterEach
    void tearDown() {
        hub.close();
        db.close();
    }

    private FakeConn open() {
        var c = new FakeConn();
        hub.onOpen(c);
        return c;
    }

    private void send(FakeConn c, Message m) {
        hub.onMessage(c.id(), Messages.encode(m));
    }

    private FakeConn approvedJudge(String fightId, Phone phone, int seat) {
        var c = open();
        send(c, phone.join(fightId, seat, tokens.issue(fightId, seat), c.nonce()));
        assertInstanceOf(JoinPending.class, c.last());
        assertTrue(hub.approve(fightId, seat));
        assertInstanceOf(JoinApproved.class, c.last());
        return c;
    }

    private void cerrar(String peleaId) {
        new PeleaRepository(db).updateEstado(peleaId, EstadoPelea.CERRADA);
    }

    /** Una división de la función (la clave es rama, categoría y peso del inscrito). */
    private long division(String funcionId, String rama) {
        return new DivisionRepository(db).save(new DivisionRow(0, funcionId, rama, "Juvenil", "60 kg",
                rama + " · Juvenil · 60 kg", 1));
    }

    private void inscrito(String funcionId, String nombre, String club, String rama, String categoria, String peso) {
        new PeleadorRepository(db).save(new PeleadorRow(0, funcionId, nombre, club, rama, categoria, peso, false));
    }

    /** Un combate de la división ligado a la pelea, como lo deja {@code CombateService.pelearEnVivo}. */
    private void combate(long divisionId, String peleaId, int posicion) {
        var repo = new CombateRepository(db);
        long id = repo.save(new CombateRow(0, divisionId, 1, posicion, null, null, null, null, false));
        repo.asignarPelea(id, peleaId);
    }

    @Test
    void elClubSaleDelPeleadorDelCombate() throws Exception {
        // Una «Ana» de otro evento, en una división igual, con su combate: no cuenta para esta esquina.
        var otro = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Zoe", "Lia")));
        inscrito(otro.id(), "Ana", "Club Ajeno", "Varonil", "Juvenil", "60 kg");
        var ajena = fights.create("Ana", "Zoe", 3, 2);
        combate(division(otro.id(), "Varonil"), ajena.id(), 1);
        cerrar(ajena.id());

        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Ana", "Bea")));
        var p1 = funciones.siguiente(f.id());
        // Otras «Ana» con otra rama, categoría o peso: no cuentan.
        inscrito(f.id(), "Ana", "Club Coyoacán", "Femenil", "Juvenil", "60 kg");
        inscrito(f.id(), "Ana", "Club Adulto", "Varonil", "Adulto", "60 kg");
        inscrito(f.id(), "Ana", "Club Peso", "Varonil", "Juvenil", "70 kg");
        inscrito(f.id(), "Ana", "Club Tlalpan", "Varonil", "Juvenil", "60 kg");
        inscrito(f.id(), "Bea", "Club Norte", "Varonil", "Juvenil", "60 kg");
        combate(division(f.id(), "Varonil"), p1.id(), 1);

        var ja = assertInstanceOf(JoinApproved.class, approvedJudge(p1.id(), new Phone("A-1"), 1).last());
        assertEquals("Club Tlalpan", ja.redClub());
        assertEquals("Club Norte", ja.blueClub());
    }

    @Test
    void unEventoAnteriorNoMandaClub() throws Exception {
        // Cartelera a mano: sin divisiones ni combates. La pelea no tiene club y el campo no sale en el JSON.
        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Ana", "Bea")));
        var p1 = funciones.siguiente(f.id());
        var ja = assertInstanceOf(JoinApproved.class, approvedJudge(p1.id(), new Phone("A-1"), 1).last());
        assertNull(ja.redClub());
        assertNull(ja.blueClub());
        assertFalse(Messages.encode(ja).contains("redClub"));
        cerrar(p1.id());

        // Dentro de un torneo, un inscrito con el club en blanco no manda club, y tampoco uno cuyo nombre se repite en su división
        // con otro club (no se sabe cuál es).
        var t = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Caro", "Dani"),
                new FuncionService.Esquinas("Eva", "Fer")));
        var pc = funciones.siguiente(t.id());
        inscrito(t.id(), "Caro", "   ", "Varonil", "Juvenil", "60 kg");
        inscrito(t.id(), "Dani", "Club Sur", "Varonil", "Juvenil", "60 kg");
        combate(division(t.id(), "Varonil"), pc.id(), 1);
        var sinClub = assertInstanceOf(JoinApproved.class, approvedJudge(pc.id(), new Phone("C-1"), 1).last());
        assertNull(sinClub.redClub());
        assertEquals("Club Sur", sinClub.blueClub());
        assertFalse(Messages.encode(sinClub).contains("redClub"));

        // Otro evento, para que la pelea nueva no herede a los jueces de la anterior (LugaresCopiados).
        cerrar(pc.id());
        var e = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Eva", "Fer")));
        var pe = funciones.siguiente(e.id());
        inscrito(e.id(), "Eva", "Club Norte", "Femenil", "Juvenil", "60 kg");
        inscrito(e.id(), "Fer", "Club A", "Femenil", "Juvenil", "60 kg");
        inscrito(e.id(), "Fer", "Club B", "Femenil", "Juvenil", "60 kg");
        combate(division(e.id(), "Femenil"), pe.id(), 1);
        var repetido = assertInstanceOf(JoinApproved.class, approvedJudge(pe.id(), new Phone("E-1"), 1).last());
        assertEquals("Club Norte", repetido.redClub());
        assertNull(repetido.blueClub());

        // Un club nulo, vacío o de más de 60 caracteres no se manda (el protocolo acepta de 1 a 60).
        assertNull(JudgeHub.clubValido(null));
        assertNull(JudgeHub.clubValido("  "));
        assertNull(JudgeHub.clubValido("x".repeat(61)));
        assertEquals("x".repeat(60), JudgeHub.clubValido("x".repeat(60)));
        assertNull(JudgeHub.clubValido("Club\tTlalpan"));
        assertNull(JudgeHub.clubValido("Club\u200BTlalpan"));
        assertEquals("Club Tlalpan", JudgeHub.clubValido("Club Tlalpan"));
    }

    @Test
    void elHubMandaElClubEnLosTresMensajes() throws Exception {
        var f = funciones.crear(3, 2, List.of(new FuncionService.Esquinas("Ana", "Bea"),
                new FuncionService.Esquinas("Caro", "Dani")));
        var p1 = funciones.siguiente(f.id());
        inscrito(f.id(), "Ana", "Club Tlalpan", "Varonil", "Juvenil", "60 kg");
        inscrito(f.id(), "Bea", "Club Norte", "Varonil", "Juvenil", "60 kg");
        inscrito(f.id(), "Caro", "Club Coyoacán", "Varonil", "Juvenil", "60 kg");
        inscrito(f.id(), "Dani", "Club Sur", "Varonil", "Juvenil", "60 kg");
        long division = division(f.id(), "Varonil");
        combate(division, p1.id(), 1);

        // JOIN_APPROVED de la pelea 1.
        var a = new Phone("A-1");
        var c1 = approvedJudge(p1.id(), a, 1);
        var ja = assertInstanceOf(JoinApproved.class, c1.last());
        assertEquals("Club Tlalpan", ja.redClub());
        assertEquals("Club Norte", ja.blueClub());

        // La pelea 2 nace al cerrar la 1 y su combate se liga antes de avisar, como en pelearEnVivo; el aviso
        // se arma con lo que hay en la base al mandarlo, así que se vuelve a avisar con el combate ya ligado.
        cerrar(p1.id());
        var p2 = funciones.siguiente(f.id());
        combate(division, p2.id(), 2);
        hub.nextFight(p1.id(), p2.id());
        var aviso = assertInstanceOf(NextFight.class, c1.last());
        assertEquals("Club Coyoacán", aviso.redClub());
        assertEquals("Club Sur", aviso.blueClub());

        // NEXT_FIGHT por HELLO: el teléfono reconecta con la pelea cerrada y la central le manda la nueva.
        hub.onClose(c1.id());
        var r = open();
        send(r, a.hello(p1.id(), 1, r.nonce()));
        var porHello = assertInstanceOf(NextFight.class, r.last());
        assertEquals("Club Coyoacán", porHello.redClub());
        assertEquals("Club Sur", porHello.blueClub());

        // STATE de la pelea 2 al reconectar con ella.
        var r2 = open();
        send(r2, a.hello(p2.id(), 1, r2.nonce()));
        var state = assertInstanceOf(State.class, r2.last());
        assertEquals("Club Coyoacán", state.redClub());
        assertEquals("Club Sur", state.blueClub());
    }
}
