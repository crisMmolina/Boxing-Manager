package com.sigebox.central.server;

import com.sigebox.central.db.Database;
import com.sigebox.central.db.DbException;
import com.sigebox.central.db.DesempateRepository;
import com.sigebox.central.db.EventLog;
import com.sigebox.central.db.FuncionRepository;
import com.sigebox.central.db.LugarJuezRepository;
import com.sigebox.central.db.PeleaRepository;
import com.sigebox.central.db.ProcessedMessages;
import com.sigebox.central.db.RoundRepository;
import com.sigebox.central.db.TarjetaFinalRepository;
import com.sigebox.central.db.TarjetaRoundRepository;
import com.sigebox.central.db.TerminacionRepository;
import com.sigebox.central.db.VersionTarjetaRepository;
import com.sigebox.central.service.FightService;
import com.sigebox.core.model.EstadoConexion;
import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.model.EstadoTarjeta;
import com.sigebox.core.model.LugarJuez;
import com.sigebox.core.model.MotivoTerminacion;
import com.sigebox.core.model.OrigenTarjeta;
import com.sigebox.core.model.Pelea;
import com.sigebox.core.model.Round;
import com.sigebox.core.model.TarjetaFinal;
import com.sigebox.core.model.TarjetaRound;
import com.sigebox.core.model.VersionTarjeta;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.Challenge;
import com.sigebox.core.protocol.DeviceProof;
import com.sigebox.core.protocol.CodeInfo;
import com.sigebox.core.protocol.CodeLookup;
import com.sigebox.core.protocol.CodeUnknown;
import com.sigebox.core.protocol.DivisionEnded;
import com.sigebox.core.protocol.EventEnded;
import com.sigebox.core.protocol.FightClosed;
import com.sigebox.core.protocol.FightEnded;
import com.sigebox.core.protocol.FinalCardHash;
import com.sigebox.core.protocol.Hello;
import com.sigebox.core.protocol.Join;
import com.sigebox.core.protocol.JoinApproved;
import com.sigebox.core.protocol.JoinPending;
import com.sigebox.core.protocol.JoinRejected;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.Messages;
import com.sigebox.core.protocol.NextFight;
import com.sigebox.core.protocol.Ping;
import com.sigebox.core.protocol.Pong;
import com.sigebox.core.protocol.ProtocolException;
import com.sigebox.core.protocol.RoundClosed;
import com.sigebox.core.protocol.RoundOpened;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitFinalCard;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.core.protocol.SubmitTiebreak;
import com.sigebox.core.protocol.TiebreakRequest;
import com.sigebox.core.validation.ScoreValidator;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Lógica del protocolo de jueces (core/schemas/README.md), sin depender del transporte.
 *
 * <ul>
 *   <li>Cada conexión recibe un {@code CHALLENGE} y debe autenticarse con un {@code JOIN} o
 *       {@code HELLO} firmado sobre ese nonce antes de que venza {@code authTimeout}.
 *   <li>{@code fightId} y lugar salen siempre de la sesión, nunca del mensaje.
 *   <li>Antes del {@code JOIN}, {@code CODE_LOOKUP} dice a qué lugar libre pertenece un código (ADR 0004): a
 *       lo más una búsqueda por segundo y la conexión se cierra al {@value #MAX_UNKNOWN_CODES}.º
 *       {@code CODE_UNKNOWN}.
 *   <li>DSK-066: un {@code JOIN} equivocado no inutiliza la invitación del lugar. El token se compara siempre; el
 *       código, solo si esa conexión ya lo encontró con {@code CODE_LOOKUP} o hay cupo de comprobaciones por lugar y
 *       global. Los fallos se anotan a lo más una vez por minuto por lugar.
 *   <li>DSK-067: en toda la central se consultan a lo más {@value #GLOBAL_LOOKUPS_PER_SECOND} búsquedas por segundo.
 *       La que no alcanza cupo espera su turno en orden de llegada, una por conexión, en vez de recibir
 *       {@code CODE_UNKNOWN}: una inundación de códigos inventados retrasa la búsqueda de un juez, no la hace fallar.
 *       Límite: quien espera sigue sin autenticar, así que si tras la suya entran {@value #MAX_UNAUTHENTICATED}
 *       conexiones nuevas se cierra como cualquier otra (el teléfono reconecta y vuelve a buscar).
 *   <li>El {@code ACK} sale después de persistir; un repetido (lugar, {@code id}) recibe el mismo.
 *   <li>DSK-071: con el desempate pedido, {@code SUBMIT_TIEBREAK} firmado se guarda antes del {@code ACK} y el
 *       {@code STATE} dice con {@code tiebreakPending} si el juez aún debe elegir.
 *   <li>Solo difunde: quien cambia el estado de rounds o pelea lo persiste antes de llamar a
 *       {@link #roundOpened}, {@link #roundClosed}, {@link #fightEnded} o {@link #fightClosed}.
 * </ul>
 *
 * <p>Todos los métodos públicos son {@code synchronized}: el tráfico es de 1–5 jueces.
 */
public final class JudgeHub implements AutoCloseable, FightService.Puerta {

    /** Mismo límite que {@code Messages.decode}. */
    public static final int MAX_MESSAGE_CHARS = 16 * 1024;

    /** Cuánto se espera, tras avisar {@code NEXT_FIGHT}, a que el teléfono entregue su bandeja y cierre. */
    static final Duration HANDOFF_GRACE = Duration.ofSeconds(15);
    public static final Duration DEFAULT_AUTH_TIMEOUT = Duration.ofSeconds(10);

    /**
     * Una búsqueda de código por segundo y conexión; la que llega antes, o mientras la anterior espera cupo, no se
     * consulta y cuenta como desconocida.
     */
    static final long LOOKUP_INTERVAL_MS = 1_000;
    /** {@code CODE_UNKNOWN} por conexión antes de cerrarla. */
    public static final int MAX_UNKNOWN_CODES = 5;
    /**
     * Búsquedas que se consultan por segundo en toda la central: abrir muchas conexiones no multiplica los intentos
     * (revisión de seguridad de DSK-033). Las que sobran esperan su turno en orden de llegada (DSK-067).
     */
    static final int GLOBAL_LOOKUPS_PER_SECOND = 5;
    /**
     * Conexiones abiertas sin {@code JOIN}/{@code HELLO} válido. Al llegar otra se cierra la más vieja sin autenticar:
     * quien acapara conexiones no deja fuera el {@code HELLO} de un juez, que se autentica en cuanto abre.
     */
    static final int MAX_UNAUTHENTICATED = 16;
    /** El bloqueo por códigos se anota a lo más una vez por minuto, para no inundar la bitácora. */
    static final long LIMIT_LOG_INTERVAL_MS = 60_000;
    /**
     * DSK-066: cada cuánto se repone una comprobación de código por {@code JOIN} en un lugar; caben a lo más
     * {@link SeatTokens#MAX_FAILURES} seguidas. Además, en toda la central caben {@link #GLOBAL_LOOKUPS_PER_SECOND}
     * por segundo. Sin cupo el código no se compara: es un {@code TOKEN_INVALID} más.
     */
    static final long JOIN_CODE_REFILL_MS = 1_000;
    /** DSK-066: el detalle con el que se anotan los fallos de un lugar en la bitácora. */
    static final String JOIN_FAILURES_LOG = "intentos con token o código equivocado";

    private static final String APPROVED_BY = "central";

    private static final class Session {
        final Conn conn;
        final String nonce;
        boolean nonceUsed;
        boolean authenticated;
        boolean approved;
        /** Conexión a una pelea cerrada solo para entregar lo pendiente antes de pasar a la siguiente. */
        boolean handoff;
        int lookups;
        long lastLookupMs;
        /** Su búsqueda está en {@link #waitingLookups}: aún no se consulta ni se contesta (DSK-067). */
        boolean lookupWaiting;
        int unknownCodes;
        /** Código que esta conexión ya encontró con {@code CODE_INFO}: su {@code JOIN} no gasta cupo (DSK-066). */
        String foundCode;
        String foundFightId;
        int foundSeat;
        String fightId;
        int seat;

        Session(Conn conn, String nonce) {
            this.conn = conn;
            this.nonce = nonce;
        }
    }

    private record SeatKey(String fightId, int seat) {}

    /**
     * Otro teléfono que pidió quedarse con un lugar ya aprobado usando su código de vuelta (DSK-055). Espera en
     * memoria, sin tocar el registro del lugar, hasta que el operador lo cambie o lo rechace.
     */
    private record Candidate(Session session, String judgeName, String deviceId, String publicKey,
            String fingerprint) {}

    private final Map<SeatKey, Candidate> candidates = new HashMap<>();

    private final Database db;
    private final SeatTokens tokens;
    private final ServerEvents events;
    private final Duration authTimeout;
    private final LongSupplier clock;
    private final SecureRandom random = new SecureRandom();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        var t = new Thread(r, "judge-hub-timer");
        t.setDaemon(true);
        return t;
    });

    private final PeleaRepository peleas;
    private final LugarJuezRepository lugares;
    private final FuncionRepository funciones;
    private final RoundRepository rounds;
    private final TarjetaRoundRepository tarjetas;
    private final VersionTarjetaRepository versiones;
    private final TarjetaFinalRepository finales;
    private final TerminacionRepository terminaciones;
    private final ProcessedMessages processed;
    private final DesempateRepository desempates;
    private final EventLog log;

    private final Map<String, Session> sessions = new HashMap<>();
    /** Ids de las sesiones sin autenticar, de la más vieja a la más nueva. */
    private final Set<String> unauthenticated = new LinkedHashSet<>();
    /** Momentos de las búsquedas consultadas en el último segundo (toda la central). */
    private final ArrayDeque<Long> recentLookups = new ArrayDeque<>();
    private long lastLimitLogMs;
    private boolean limitLogged;
    /** Búsquedas consultadas de verdad desde que se creó; para probar que la fuerza bruta está acotada (DSK-067). */
    private long lookupsChecked;

    /** Una búsqueda que espera cupo (DSK-067). */
    private record WaitingLookup(Session session, CodeLookup lookup) {}

    /** Búsquedas sin cupo, de la que más lleva esperando a la más nueva; a lo más una por conexión (DSK-067). */
    private final ArrayDeque<WaitingLookup> waitingLookups = new ArrayDeque<>();
    /** Ya hay una tarea del temporizador que atenderá {@link #waitingLookups}. */
    private boolean lookupDrainScheduled;

    /** Cubo de fichas de comprobaciones de código por {@code JOIN} de un lugar (DSK-066). */
    private static final class CodeBudget {
        int left = SeatTokens.MAX_FAILURES;
        long refilledMs;

        CodeBudget(long now) {
            refilledMs = now;
        }
    }

    private final Map<SeatKey, CodeBudget> joinCodeBudgets = new HashMap<>();
    /** Momentos de las comprobaciones de código por {@code JOIN} del último segundo (toda la central). */
    private final ArrayDeque<Long> recentJoinCodeChecks = new ArrayDeque<>();
    /** Última vez que se anotaron los fallos de cada lugar. */
    private final Map<SeatKey, Long> failuresLoggedMs = new HashMap<>();
    private final Map<SeatKey, Session> holders = new HashMap<>();
    /** DSK-059: hora del último mensaje de cada lugar; se queda tras el cierre para decir "desde hace". */
    private final Map<SeatKey, Long> vistos = new HashMap<>();
    /** DSK-059: hora del primer mensaje tras un hueco o una reconexión de cada lugar. */
    private final Map<SeatKey, Long> recuperados = new HashMap<>();

    public JudgeHub(Database db, SeatTokens tokens, ServerEvents events) {
        this(db, tokens, events, DEFAULT_AUTH_TIMEOUT, System::currentTimeMillis);
    }

    public JudgeHub(Database db, SeatTokens tokens, ServerEvents events, Duration authTimeout, LongSupplier clock) {
        this.db = db;
        this.tokens = tokens;
        this.events = events == null ? ServerEvents.NONE : events;
        this.authTimeout = authTimeout;
        this.clock = clock;
        this.peleas = new PeleaRepository(db);
        this.lugares = new LugarJuezRepository(db);
        this.funciones = new FuncionRepository(db);
        this.rounds = new RoundRepository(db);
        this.tarjetas = new TarjetaRoundRepository(db);
        this.versiones = new VersionTarjetaRepository(db);
        this.finales = new TarjetaFinalRepository(db);
        this.terminaciones = new TerminacionRepository(db);
        this.processed = new ProcessedMessages(db);
        this.desempates = new DesempateRepository(db);
        this.log = new EventLog(db);
    }

    // ---- transporte ----

    public synchronized void onOpen(Conn conn) {
        if (unauthenticated.size() >= MAX_UNAUTHENTICATED) {
            var oldest = sessions.get(unauthenticated.iterator().next());
            if (oldest != null) {
                drop(oldest, Conn.POLICY, "busy");
            }
        }
        var s = new Session(conn, DeviceProof.newNonce(random));
        sessions.put(conn.id(), s);
        unauthenticated.add(conn.id());
        conn.send(Messages.encode(new Challenge(s.nonce)));
        timer.schedule(() -> expireIfUnauthenticated(conn.id()), authTimeout.toMillis(), TimeUnit.MILLISECONDS);
    }

    public synchronized void onMessage(String connId, String text) {
        var s = sessions.get(connId);
        if (s == null) {
            return;
        }
        if (text == null || text.length() > MAX_MESSAGE_CHARS) {
            drop(s, Conn.TOO_BIG, "too big");
            return;
        }
        Message msg;
        try {
            msg = Messages.decode(text);
        } catch (ProtocolException e) {
            if (!s.authenticated) {
                drop(s, Conn.POLICY, "malformed");
            } else {
                logSeat(s, "MALFORMED", null); // nunca el contenido recibido
            }
            return;
        }
        switch (msg) {
            case Join m -> onJoin(s, m);
            case Hello m -> onHello(s, m);
            case CodeLookup m -> onCodeLookup(s, m);
            case Ping m -> {
                // DSK-067: el latido de un teléfono cuya búsqueda espera cupo no es una falta; se ignora.
                boolean esperaTurno = s.lookupWaiting && !s.authenticated;
                if (!esperaTurno && requireAuth(s)) {
                    send(s, new Pong(m.ts()));
                }
            }
            case Pong m -> requireAuth(s);
            case NextFight m -> {
                // NEXT_FIGHT solo va de la central al juez (ADR 0002).
                if (requireAuth(s)) {
                    logSeat(s, "NEXT_FIGHT_REJECTED", null);
                    send(s, new Ack(m.id(), false, null, Ack.Error.MALFORMED));
                }
            }
            case DivisionEnded m -> {
                // DIVISION_ENDED solo va de la central al juez (spec 012, ADR 0008 §3).
                if (requireAuth(s)) {
                    logSeat(s, "DIVISION_ENDED_REJECTED", null);
                    send(s, new Ack(m.id(), false, null, Ack.Error.MALFORMED));
                }
            }
            case SubmitRound m -> {
                if (requireAuth(s)) {
                    onSubmitRound(s, m);
                }
            }
            case SubmitFinalCard m -> {
                if (requireAuth(s)) {
                    onSubmitFinalCard(s, m);
                }
            }
            case SubmitTiebreak m -> {
                if (requireAuth(s)) {
                    onSubmitTiebreak(s, m);
                }
            }
            default -> {
                // Mensajes de control (ROUND_OPENED, STATE, ACK…) solo los emite la central.
                if (requireAuth(s)) {
                    logSeat(s, "CONTROL_REJECTED", msg.getClass().getSimpleName());
                    send(s, new Ack(msg.id(), false, null, Ack.Error.MALFORMED));
                }
            }
        }
        visto(s);
    }

    /**
     * DSK-059: anota la hora del mensaje que acaba de leer el lugar que {@code s} ocupa (los PING cuentan). Un
     * mensaje tras {@link #RECONECTANDO_MS} o más de silencio abre la ventana de {@link #ESTABLE_MS}.
     */
    private void visto(Session s) {
        if (s.fightId == null || !s.authenticated) {
            return;
        }
        var key = new SeatKey(s.fightId, s.seat);
        if (holders.get(key) != s) {
            return; // un candidato o una sesión que se cerró no dice nada del lugar
        }
        long now = clock.getAsLong();
        var antes = vistos.get(key);
        if (antes != null && now - antes >= RECONECTANDO_MS) {
            recuperados.put(key, now);
        }
        vistos.put(key, now);
    }

    public synchronized void onClose(String connId) {
        var s = sessions.remove(connId);
        unauthenticated.remove(connId);
        if (s != null) {
            forgetLookup(s);
        }
        if (s == null || s.fightId == null) {
            return;
        }
        var key = new SeatKey(s.fightId, s.seat);
        var candidate = candidates.get(key);
        if (candidate != null && candidate.session() == s) {
            candidates.remove(key);
        }
        if (holders.get(key) == s) {
            holders.remove(key);
            if (s.approved) {
                setConexion(s.fightId, s.seat, EstadoConexion.DESCONECTADO);
                log.append(s.fightId, "JUDGE_DISCONNECTED", "lugar " + s.seat);
                events.onJudgeDisconnected(s.fightId, s.seat);
            }
        }
    }

    // ---- API para la UI y los servicios ----

    /** Emite el token de un solo uso del lugar (va en el QR). */
    public String issueToken(String fightId, int seat) {
        return tokens.issue(fightId, seat);
    }

    /** Aprueba un lugar pendiente. {@code false} si no hay solicitud pendiente. */
    public synchronized boolean approve(String fightId, int seat) {
        var lugar = lugares.find(fightId, seat).orElse(null);
        var pelea = peleas.find(fightId).orElse(null);
        if (lugar == null || pelea == null || pelea.estado() == EstadoPelea.CERRADA || lugar.aprobadoEnMs() != null
                || lugar.conexion() == EstadoConexion.RECHAZADO) {
            return false;
        }
        var holder = holders.get(new SeatKey(fightId, seat));
        var estado = holder != null ? EstadoConexion.CONECTADO : EstadoConexion.DESCONECTADO;
        lugares.save(new LugarJuez(fightId, seat, lugar.nombre(), lugar.dispositivo(), lugar.huellaCredencial(),
                estado, APPROVED_BY, clock.getAsLong()));
        log.append(fightId, "JOIN_APPROVED", "lugar " + seat);
        if (holder != null) {
            holder.approved = true;
            send(holder, state(holder)); // sin esto el teléfono se queda en el esqueleto hasta reconectar
            send(holder, approvedMessage(pelea, seat, lugar.nombre()));
            events.onJudgeConnected(fightId, seat);
        }
        return true;
    }

    /** Huella corta del teléfono que pide quedarse con un lugar ya aprobado (DSK-055), si hay. */
    public synchronized Optional<String> replacementFingerprint(String fightId, int seat) {
        return Optional.ofNullable(candidates.get(new SeatKey(fightId, seat)))
                .map(c -> FightService.shortFingerprint(c.fingerprint()));
    }

    /**
     * DSK-103: la huella completa ({@code DeviceProof.fingerprint}) del juez aprobado de este lugar, si hay uno. Solo
     * lee; la pantalla la muestra en 4 grupos (la misma cadena que el teléfono). {@link #replacementFingerprint} no
     * cambia: su forma corta la usan las pruebas de DSK-055.
     */
    public synchronized Optional<String> huellaDelLugar(String fightId, int seat) {
        return lugares.find(fightId, seat).map(LugarJuez::huellaCredencial);
    }

    /** DSK-103: la huella completa del teléfono que pide cambiar el lugar (DSK-055), si hay. Solo lee. */
    public synchronized Optional<String> replacementHuella(String fightId, int seat) {
        return Optional.ofNullable(candidates.get(new SeatKey(fightId, seat))).map(Candidate::fingerprint);
    }

    /** Aprueba el cambio de teléfono del lugar. {@code false} si no hay cambio pendiente. */
    public synchronized boolean approveReplacement(String fightId, int seat) {
        var key = new SeatKey(fightId, seat);
        var candidate = candidates.get(key);
        var lugar = lugares.find(fightId, seat).orElse(null);
        var pelea = peleas.find(fightId).orElse(null);
        if (candidate == null || lugar == null || pelea == null || pelea.estado() == EstadoPelea.CERRADA
                || lugar.aprobadoEnMs() == null || holders.containsKey(key)
                || sessions.get(candidate.session().conn.id()) != candidate.session()) {
            return false;
        }
        candidates.remove(key);
        var before = FightService.shortFingerprint(lugar.huellaCredencial());
        var after = FightService.shortFingerprint(candidate.fingerprint());
        var cambiado = new LugarJuez(fightId, seat, lugar.nombre(), candidate.deviceId(), candidate.fingerprint(),
                EstadoConexion.CONECTADO, APPROVED_BY, clock.getAsLong());
        db.inTransaction(c -> {
            // La llave anterior deja de servir: su HELLO ya no coincide. Las tarjetas recibidas no cambian.
            lugares.save(cambiado);
            lugares.savePublicKey(fightId, seat, candidate.publicKey());
            log.append(fightId, "JOIN_APPROVED", "lugar " + seat + " · teléfono cambiado: " + before + " → " + after);
            return null;
        });
        var s = candidate.session();
        bind(s, fightId, seat);
        s.approved = true;
        send(s, state(s));
        send(s, approvedMessage(pelea, seat, lugar.nombre()));
        events.onJudgeConnected(fightId, seat);
        return true;
    }

    /** Rechaza el cambio de teléfono; el lugar sigue con el teléfono anterior. */
    public synchronized boolean rejectReplacement(String fightId, int seat) {
        var candidate = candidates.remove(new SeatKey(fightId, seat));
        if (candidate == null) {
            return false;
        }
        log.append(fightId, "JOIN_REJECTED", "lugar " + seat + " · cambio de teléfono");
        send(candidate.session(), new JoinRejected(fightId, seat, JoinRejected.Reason.REJECTED));
        drop(candidate.session(), 1000, "rejected");
        return true;
    }

    /** Rechaza un lugar pendiente y cierra su conexión. */
    public synchronized boolean reject(String fightId, int seat) {
        var lugar = lugares.find(fightId, seat).orElse(null);
        if (lugar == null || lugar.aprobadoEnMs() != null) {
            return false;
        }
        lugares.save(new LugarJuez(fightId, seat, lugar.nombre(), lugar.dispositivo(), lugar.huellaCredencial(),
                EstadoConexion.RECHAZADO, null, null));
        log.append(fightId, "JOIN_REJECTED", "lugar " + seat);
        var holder = holders.remove(new SeatKey(fightId, seat));
        if (holder != null) {
            send(holder, new JoinRejected(fightId, seat, JoinRejected.Reason.REJECTED));
            drop(holder, 1000, "rejected");
        }
        return true;
    }

    public synchronized void roundOpened(String fightId, int round) {
        for (var s : approvedSessions(fightId)) {
            send(s, new RoundOpened(fightId, round));
        }
    }

    /** Difunde el cierre; {@code mustSubmit} es verdadero para cada juez sin tarjeta en ese round. */
    public synchronized void roundClosed(String fightId, int round, boolean forced) {
        for (var s : approvedSessions(fightId)) {
            boolean missing = tarjetas.find(fightId, s.seat, round).isEmpty();
            send(s, new RoundClosed(fightId, round, forced, missing));
        }
    }

    public synchronized void fightEnded(String fightId, MotivoTerminacion reason) {
        for (var s : approvedSessions(fightId)) {
            send(s, new FightEnded(fightId, reason));
        }
    }

    /** Texto que el teléfono muestra antes de pedir la elección (spec 010). */
    public static final String TIEBREAK_REASON =
            "La suma de los jueces quedó empatada. Las reglas no permiten empate: elige quién gana.";

    /**
     * Difunde {@code TIEBREAK_REQUEST} a los jueces aprobados conectados que aún no eligieron. Quien lo persiste
     * ({@code ResultService.pedirDesempate}) lo hace antes; el mensaje no lleva totales ni ganador (principio 3).
     */
    public synchronized void tiebreakRequested(String fightId) {
        for (var s : approvedSessions(fightId)) {
            if (desempates.find(fightId, s.seat).isEmpty()) {
                send(s, new TiebreakRequest(fightId, TIEBREAK_REASON));
            }
        }
    }

    /**
     * Difunde {@code FIGHT_CLOSED}, descarta los códigos sin usar de la pelea y, si era la última del evento (no
     * queda ninguna sin cerrar ni saltar en su función), manda además {@code EVENT_ENDED}.
     */
    public synchronized void fightClosed(String fightId) {
        tokens.forget(fightId);
        rechazarCandidatos(fightId);
        boolean lastOfEvent = lastOfEvent(fightId);
        for (var s : approvedSessions(fightId)) {
            send(s, new FightClosed(fightId));
            if (lastOfEvent) {
                send(s, new EventEnded(fightId));
            }
        }
    }

    /** DSK-055: ningún cambio de teléfono queda por aprobar en una pelea cerrada. */
    private void rechazarCandidatos(String fightId) {
        candidates.entrySet().removeIf(e -> {
            if (!e.getKey().fightId().equals(fightId)) {
                return false;
            }
            var c = e.getValue().session();
            send(c, new JoinRejected(fightId, e.getKey().seat(), JoinRejected.Reason.REJECTED));
            sessions.remove(c.conn.id());
            c.conn.close(1000, "fight closed");
            return true;
        });
    }

    /**
     * DSK-132: la pelea se cambió por otra antes de su primer round. A los aprobados ya les avisó {@link #nextFight} o
     * {@link #divisionTerminada}; aquí, quien esperaba aprobación (o cambiar de teléfono) recibe que su código ya no
     * sirve, y su lugar no se puede aprobar después. No manda {@code FIGHT_CLOSED} ni {@code EVENT_ENDED}: no terminó nada.
     */
    @Override
    public synchronized void peleaDescartada(String fightId) {
        for (var key : candidates.keySet().stream().filter(k -> k.fightId().equals(fightId)).toList()) {
            var espera = candidates.remove(key);
            sinLugar(espera.session(), key);
        }
        for (var l : lugares.byPelea(fightId)) {
            if (l.aprobadoEnMs() != null || l.conexion() == EstadoConexion.RECHAZADO) {
                continue;
            }
            var key = new SeatKey(fightId, l.numero());
            sinLugar(holders.remove(key), key);
            try {
                setConexion(fightId, l.numero(), EstadoConexion.RECHAZADO);
            } catch (RuntimeException e) { // el lugar queda sin marcar, pero la pelea cerrada no aprueba a nadie
            }
        }
    }

    /** Dice a quien esperaba {@code key} que su código ya no sirve; si falla uno, los demás se avisan igual. */
    private void sinLugar(Session espera, SeatKey key) {
        try {
            if (espera != null) {
                rejectAndDrop(espera, key.fightId(), key.seat(), JoinRejected.Reason.TOKEN_INVALID);
            }
        } catch (RuntimeException e) { // el cambio ya se guardó y la pelea cerrada no aprueba a nadie
            cerrar(espera);
        }
        try {
            log.append(key.fightId(), "JOIN_REJECTED", "lugar " + key.seat() + " · la pelea se cambió");
        } catch (RuntimeException e) { // sin bitácora (p. ej. disco lleno) los demás se avisan igual
        }
    }

    /**
     * Avisa a cada teléfono aprobado de {@code fightId} que la función sigue con {@code nextFightId}:
     * su lugar en la nueva pelea, o {@code null} si no participa. Los lugares ya se copiaron y
     * persistieron ({@code FuncionService.siguiente}) antes de llamar a este método.
     */
    public synchronized void nextFight(String fightId, String nextFightId) {
        var next = peleas.find(nextFightId).orElse(null);
        if (next == null) {
            return;
        }
        for (var s : approvedSessions(fightId)) {
            var seat = lugares.find(nextFightId, s.seat).filter(l -> l.aprobadoEnMs() != null)
                    .map(LugarJuez::numero).orElse(null);
            try { // la pelea nueva ya se guardó: un teléfono que falla no deja sin aviso a los demás
                send(s, new NextFight(fightId, nextFightId, seat, next.esquinaRoja(), next.esquinaAzul(), next.rounds(),
                        clubDe(db, next.id(), next.esquinaRoja()), clubDe(db, next.id(), next.esquinaAzul())));
                logSeat(s, "NEXT_FIGHT_SENT", seat == null ? "sin lugar" : "lugar " + seat);
            } catch (RuntimeException e) {
                sinAviso(s, "siguiente pelea");
            }
        }
    }

    /** Un aviso que no salió: se cierra la conexión para que el teléfono vuelva y lo reciba al saludar ({@code HELLO}). */
    private void sinAviso(Session s, String aviso) {
        try {
            logSeat(s, "CONTROL_REJECTED", aviso);
        } catch (RuntimeException e) { // sin bitácora (p. ej. disco lleno) los demás teléfonos se avisan igual
        }
        cerrar(s);
    }

    /** Cierra como error del servidor, para que el teléfono reintente; si la conexión ya no existe, no pasa nada. */
    private static void cerrar(Session s) {
        try {
            s.conn.close(1011, "control rejected");
        } catch (RuntimeException e) { // ya estaba cerrada
        }
    }

    /**
     * Avisa a cada teléfono aprobado de {@code fightId} que su división terminó ({@code DIVISION_ENDED}, spec 012,
     * ADR 0008 §3): entrega lo pendiente, muestra {@code division} y vuelve a Unirse. A diferencia de
     * {@link #nextFight}, no copia lugares: la pelea nueva pide códigos nuevos. Deja {@code DIVISION_ENDED_SENT}
     * en la bitácora por teléfono; los de otras peleas no reciben nada.
     */
    public synchronized void divisionTerminada(String fightId, String division) {
        for (var s : approvedSessions(fightId)) {
            try { // un teléfono que falla no deja sin aviso a los demás
                send(s, finDeDivision(fightId, division));
                logSeat(s, "DIVISION_ENDED_SENT", division);
            } catch (RuntimeException e) {
                sinAviso(s, "fin de división");
            }
        }
    }

    /**
     * Corre {@code trabajo} con el candado del hub (spec 005, DSK-040): mientras se revisan y quitan lugares no se
     * atiende ningún {@code JOIN}, {@code HELLO} ni {@code CODE_LOOKUP}. Orden de candados: hub → base de datos.
     */
    @Override
    public synchronized <T> T exclusivo(Supplier<T> trabajo) {
        return trabajo.get();
    }

    /**
     * La pelea {@code fightId} quedó con {@code jueces} lugares: se cierra cualquier conexión ligada a un lugar que
     * sobra (no debería haber: solo se quitan lugares sin juez) y, si cambiaron los rounds, cada juez aprobado recibe
     * un {@code STATE} nuevo (el teléfono usa {@code rounds} para pedir la tarjeta final).
     */
    @Override
    public synchronized void peleaCambiada(String fightId, int jueces, boolean roundsCambiaron) {
        for (var s : new ArrayList<>(holders.values())) {
            if (s.fightId.equals(fightId) && s.seat > jueces) {
                drop(s, Conn.POLICY, "seat removed");
            }
        }
        if (roundsCambiaron) {
            for (var s : approvedSessions(fightId)) {
                try { // el cambio ya se guardó: un teléfono que falla no deja sin STATE a los demás
                    send(s, state(s));
                } catch (RuntimeException e) {
                    logSeat(s, "CONTROL_REJECTED", "STATE tras cambiar rounds");
                }
            }
        }
    }

    /**
     * DSK-151: la base entera se reemplazó. Cierra todas las conexiones, también las que no tienen lugar (sin entrar,
     * esperando aprobación o pasando a la siguiente pelea): su aprobación era de la base anterior. Los teléfonos vuelven a
     * conectar y la mesa los aprueba otra vez. Si una falla al cerrar, las demás se cierran igual.
     */
    public synchronized void soltarTodo() {
        RuntimeException error = null;
        for (var s : new ArrayList<>(sessions.values())) {
            try {
                drop(s, Conn.POLICY, "restored");
            } catch (RuntimeException e) {
                error = error == null ? e : error;
            }
        }
        vistos.clear();
        recuperados.clear();
        if (error != null) {
            throw error;
        }
    }

    /** DSK-059: cómo se ve el enlace de un lugar, con forma y texto en la pantalla. */
    public enum Enlace { CONECTADO, RECONECTANDO, SIN_CONEXION }

    /** DSK-059: el enlace de un lugar y la hora de su último mensaje ({@code -1} si nunca llegó uno). */
    public record Presencia(int seat, Enlace enlace, long vistoMs) {}

    /** DSK-059: lo que las pantallas leen del hub para decir el estado de cada teléfono y desde cuándo. */
    public interface Presencias {
        List<Presencia> presencia(String fightId);

        long ahora();
    }

    /** Este hub visto como {@link Presencias}, para las pantallas. */
    public Presencias presencias() {
        var hub = this;
        return new Presencias() {
            @Override
            public List<Presencia> presencia(String fightId) {
                return hub.presencia(fightId);
            }

            @Override
            public long ahora() {
                return hub.ahora();
            }
        };
    }

    /** Sin mensajes por este tiempo (dos PING de 5 s perdidos), el lugar pasa a Reconectando…. */
    public static final long RECONECTANDO_MS = 10_000;
    /**
     * Histéresis: tras un silencio o una reconexión el lugar sigue en Reconectando… hasta que el tráfico dura este
     * tiempo sin otro hueco. Así un teléfono que manda a saltos no parpadea entre los dos estados.
     */
    public static final long ESTABLE_MS = 10_000;

    /** La hora del reloj del hub, para medir la antigüedad de {@link Presencia#vistoMs()}. */
    public long ahora() {
        return clock.getAsLong();
    }

    /** DSK-059: el enlace de cada lugar de la pelea que alguna vez mandó un mensaje o tiene conexión. */
    public synchronized List<Presencia> presencia(String fightId) {
        long now = clock.getAsLong();
        var seats = new java.util.TreeSet<Integer>();
        for (var k : vistos.keySet()) {
            if (k.fightId().equals(fightId)) {
                seats.add(k.seat());
            }
        }
        for (var k : holders.keySet()) {
            if (k.fightId().equals(fightId)) {
                seats.add(k.seat());
            }
        }
        var out = new ArrayList<Presencia>();
        for (int seat : seats) {
            var key = new SeatKey(fightId, seat);
            var visto = vistos.get(key);
            var recuperado = recuperados.get(key);
            Enlace enlace;
            if (!holders.containsKey(key)) {
                enlace = Enlace.SIN_CONEXION;
            } else if (visto != null && now - visto >= RECONECTANDO_MS) {
                enlace = Enlace.RECONECTANDO;
            } else if (recuperado != null && now - recuperado < ESTABLE_MS) {
                enlace = Enlace.RECONECTANDO; // histéresis: volvió hace poco, aún no se da por estable
            } else {
                enlace = Enlace.CONECTADO;
            }
            out.add(new Presencia(seat, enlace, visto == null ? -1 : visto));
        }
        return List.copyOf(out);
    }

    /**
     * DSK-103: la hora ({@code ms} del reloj del hub) del último mensaje del lugar, o {@code -1} si nunca llegó uno.
     * Solo lee: no toca el orden de persistir y responder con ACK.
     */
    public synchronized long ultimoMensajeMs(String fightId, int seat) {
        return vistos.getOrDefault(new SeatKey(fightId, seat), -1L);
    }

    /** Lugares con conexión abierta en este momento. */
    public synchronized List<Integer> connectedSeats(String fightId) {
        return holders.keySet().stream()
                .filter(k -> k.fightId().equals(fightId))
                .map(SeatKey::seat)
                .sorted()
                .toList();
    }

    @Override
    public void close() {
        timer.shutdownNow();
    }

    // ---- autenticación ----

    private void onCodeLookup(Session s, CodeLookup m) {
        if (s.authenticated) {
            // Solo antes del JOIN: un juez ya unido no busca lugares.
            logSeat(s, "CONTROL_REJECTED", "CodeLookup");
            send(s, new Ack(m.id(), false, null, Ack.Error.MALFORMED));
            return;
        }
        long now = clock.getAsLong();
        serveWaitingLookups(now); // las que ya esperaban van primero
        if (sessions.get(s.conn.id()) != s) {
            return; // la búsqueda que esta conexión tenía en espera fue su último fallo: ya se cerró
        }
        boolean tooSoon = s.lookupWaiting || (s.lookups > 0 && now - s.lastLookupMs < LOOKUP_INTERVAL_MS);
        s.lookups++;
        s.lastLookupMs = now;
        if (tooSoon) {
            unknown(s, m, now);
        } else if (waitingLookups.isEmpty() && takeGlobalLookup(now)) {
            consult(s, m, now);
        } else {
            // DSK-067: sin cupo no se contesta CODE_UNKNOWN (un intruso que gasta el cupo haría fallar el código de un
            // juez): la búsqueda espera en la fila y se consulta cuando le toca.
            s.lookupWaiting = true;
            waitingLookups.addLast(new WaitingLookup(s, m));
            scheduleLookupDrain(now);
        }
    }

    /** Consulta de verdad el código de {@code m}, con cupo ya tomado, y contesta. */
    private void consult(Session s, CodeLookup m, long now) {
        lookupsChecked++;
        var info = codeInfo(m.code());
        if (info == null) {
            unknown(s, m, now);
            return;
        }
        s.foundCode = info.code();
        s.foundFightId = info.fightId();
        s.foundSeat = info.seat();
        send(s, info);
    }

    /** Contesta {@code CODE_UNKNOWN} y lo cuenta: al {@value #MAX_UNKNOWN_CODES}.º la conexión se cierra. */
    private void unknown(Session s, CodeLookup m, long now) {
        // No dice si no existe, ya se usó o es de una pelea cerrada.
        send(s, new CodeUnknown(m.code()));
        if (++s.unknownCodes >= MAX_UNKNOWN_CODES) {
            if (!limitLogged || now - lastLimitLogMs >= LIMIT_LOG_INTERVAL_MS) {
                limitLogged = true;
                lastLimitLogMs = now;
                // Tipo con etiqueta ya existente; del código solo los 2 últimos dígitos.
                log.append(null, "JOIN_REJECTED", "búsqueda de código bloqueada tras " + MAX_UNKNOWN_CODES
                        + " intentos · …" + m.code().substring(m.code().length() - 2));
            }
            drop(s, Conn.POLICY, "codes");
        }
    }

    /** Consulta las búsquedas en espera, en orden de llegada, mientras haya cupo (DSK-067). */
    private void serveWaitingLookups(long now) {
        while (!waitingLookups.isEmpty()) {
            var s = waitingLookups.peekFirst().session();
            if (!s.authenticated && !takeGlobalLookup(now)) {
                return;
            }
            var waiting = waitingLookups.pollFirst();
            s.lookupWaiting = false;
            if (!s.authenticated) { // quien se unió mientras esperaba ya no busca lugar, y no gastó cupo
                s.lastLookupMs = now;
                consult(s, waiting.lookup(), now);
            }
        }
    }

    /** Pide al temporizador que atienda la fila en cuanto la búsqueda consultada más vieja salga de la ventana. */
    private void scheduleLookupDrain(long now) {
        if (lookupDrainScheduled || waitingLookups.isEmpty()) {
            return;
        }
        lookupDrainScheduled = true;
        long wait = recentLookups.isEmpty() ? 0 : recentLookups.peekFirst() + LOOKUP_INTERVAL_MS - now;
        timer.schedule(this::drainWaitingLookups, Math.max(1, wait), TimeUnit.MILLISECONDS);
    }

    /** Atiende la fila de búsquedas; lo llama el temporizador (y las pruebas, que mueven el reloj a mano). */
    synchronized void drainWaitingLookups() {
        lookupDrainScheduled = false;
        long now = clock.getAsLong();
        serveWaitingLookups(now);
        scheduleLookupDrain(now);
    }

    /** La búsqueda en espera de una conexión que se cierra sale de la fila: no gasta cupo ni recibe respuesta. */
    private void forgetLookup(Session s) {
        if (s.lookupWaiting) {
            s.lookupWaiting = false;
            waitingLookups.removeIf(w -> w.session() == s);
        }
    }

    private boolean takeGlobalLookup(long now) {
        return takeFromWindow(recentLookups, now);
    }

    /** Búsquedas consultadas (no las que llegaron antes de tiempo ni las que no tuvieron cupo) desde que se creó. */
    synchronized long lookupsChecked() {
        return lookupsChecked;
    }

    /** Toma un lugar de la ventana de un segundo con {@link #GLOBAL_LOOKUPS_PER_SECOND}; {@code false} si está llena. */
    private static boolean takeFromWindow(ArrayDeque<Long> window, long now) {
        while (!window.isEmpty() && now - window.peekFirst() >= LOOKUP_INTERVAL_MS) {
            window.pollFirst();
        }
        if (window.size() >= GLOBAL_LOOKUPS_PER_SECOND) {
            return false;
        }
        window.addLast(now);
        return true;
    }

    /**
     * Cupo para comparar el código del {@code JOIN} de {@code s} (DSK-066). Si la conexión ya encontró ese código con
     * {@code CODE_LOOKUP}, la comprobación ya se pagó con el cupo de búsquedas; si no, gasta una ficha del lugar y
     * una del segundo global. El cupo es del lugar y no de la conexión: abrir conexiones o llaves no lo multiplica.
     */
    private boolean codeBudget(Session s, String fightId, int seat, String given) {
        if (given != null && given.equals(s.foundCode) && fightId.equals(s.foundFightId) && seat == s.foundSeat) {
            return true;
        }
        long now = clock.getAsLong();
        var budget = joinCodeBudgets.computeIfAbsent(new SeatKey(fightId, seat), k -> new CodeBudget(now));
        long refills = (now - budget.refilledMs) / JOIN_CODE_REFILL_MS;
        if (refills > 0) {
            budget.left = (int) Math.min(SeatTokens.MAX_FAILURES, budget.left + refills);
            budget.refilledMs += refills * JOIN_CODE_REFILL_MS;
        }
        if (budget.left == SeatTokens.MAX_FAILURES) {
            budget.refilledMs = now; // lleno: no se acumulan fichas
        }
        if (budget.left == 0 || !takeFromWindow(recentJoinCodeChecks, now)) {
            return false;
        }
        budget.left--;
        return true;
    }

    /** Anota los fallos de un lugar a lo más una vez por {@link #LIMIT_LOG_INTERVAL_MS}, sin el token ni el código. */
    private void logJoinFailure(String fightId, int seat) {
        long now = clock.getAsLong();
        var key = new SeatKey(fightId, seat);
        var last = failuresLoggedMs.get(key);
        if (last == null || now - last >= LIMIT_LOG_INTERVAL_MS) {
            failuresLoggedMs.put(key, now);
            log.append(fightId, "JOIN_REJECTED", "lugar " + seat + " · " + JOIN_FAILURES_LOG);
        }
    }

    /** {@code CODE_INFO} si el código es de un lugar libre y sin registrar de una pelea abierta. */
    private CodeInfo codeInfo(String code) {
        var seat = tokens.lookup(code).orElse(null);
        if (seat == null) {
            return null;
        }
        var pelea = peleas.find(seat.fightId()).orElse(null);
        if (pelea == null || pelea.estado() == EstadoPelea.CERRADA || seat.seat() > pelea.jueces()) {
            return null;
        }
        var lugar = lugares.find(seat.fightId(), seat.seat()).orElse(null);
        if (lugar != null && lugar.conexion() != EstadoConexion.RECHAZADO) {
            // Lugar registrado: solo con su código de vuelta, aprobado, sin conexión y sin otro cambio pendiente.
            var key = new SeatKey(seat.fightId(), seat.seat());
            if (lugar.aprobadoEnMs() == null || !tokens.rejoinOpen(seat.fightId(), seat.seat())
                    || holders.containsKey(key) || candidates.containsKey(key)) {
                return null;
            }
        }
        return new CodeInfo(code, pelea.id(), seat.seat(), pelea.esquinaRoja(), pelea.esquinaAzul());
    }

    /** Sin función, la pelea es todo el evento; con función, no queda otra sin cerrar ni saltar. */
    private boolean lastOfEvent(String fightId) {
        var funcionId = funcionOf(fightId);
        if (funcionId == null) {
            return true;
        }
        for (var row : funciones.card(funcionId)) {
            if (row.saltada() || fightId.equals(row.peleaId())) {
                continue;
            }
            if (row.peleaId() == null || peleas.find(row.peleaId()).map(p -> p.estado() != EstadoPelea.CERRADA)
                    .orElse(false)) {
                return false;
            }
        }
        return true;
    }

    private String funcionOf(String fightId) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("SELECT funcion_id FROM funcion_card WHERE fight_id = ?")) {
                ps.setString(1, fightId);
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? rs.getString(1) : null;
                }
            }
        });
    }

    private void onJoin(Session s, Join m) {
        if (s.authenticated || !consumeNonce(s, m.nonce())) {
            drop(s, Conn.POLICY, "nonce");
            return;
        }
        String fightId = m.fightId();
        int seat = m.seat();
        var pelea = peleas.find(fightId).orElse(null);
        if (pelea == null || pelea.estado() == EstadoPelea.CERRADA || seat > pelea.jueces()) {
            if (pelea != null && aprobadoSinSaberlo(s, m)) {
                return;
            }
            rejectAndDrop(s, fightId, seat, JoinRejected.Reason.TOKEN_INVALID);
            return;
        }
        var text = DeviceProof.joinText(fightId, seat, m.token(), m.deviceId(), s.nonce);
        if (!verify(m.publicKey(), text, m.sig())) {
            rejectAndDrop(s, fightId, seat, JoinRejected.Reason.BAD_SIGNATURE);
            return;
        }
        var lugar = lugares.find(fightId, seat).orElse(null);
        var storedKey = lugares.publicKey(fightId, seat).orElse(null);
        boolean sameDevice = storedKey != null && storedKey.equals(m.publicKey())
                && lugar != null && Objects.equals(lugar.dispositivo(), m.deviceId());
        // Un lugar que el organizador rechazó queda libre para otro teléfono con una invitación nueva: se consume el
        // token como en un lugar vacío y se reemplaza la llave. El teléfono rechazado sigue rechazado.
        boolean reopened = lugar != null && lugar.conexion() == EstadoConexion.RECHAZADO && !sameDevice;
        if (lugar != null && storedKey != null && !reopened) {
            // Lugar ya registrado: nunca se reemplaza la llave.
            if (!sameDevice) {
                var key = new SeatKey(fightId, seat);
                boolean replaceable = lugar.aprobadoEnMs() != null && lugar.conexion() != EstadoConexion.RECHAZADO
                        && !holders.containsKey(key) && !candidates.containsKey(key);
                if (replaceable && tokens.consumeRejoin(fightId, seat, m.token(),
                        () -> codeBudget(s, fightId, seat, m.token()))) {
                    // Otro teléfono con el código de vuelta: espera a que el operador lo cambie; la llave no cambia.
                    s.authenticated = true;
                    unauthenticated.remove(s.conn.id());
                    s.fightId = fightId;
                    s.seat = seat;
                    candidates.put(key, new Candidate(s, m.judgeName(), m.deviceId(), m.publicKey(),
                            DeviceProof.fingerprint(m.publicKey())));
                    log.append(fightId, "JOIN_REQUESTED", "lugar " + seat + " · cambio de teléfono");
                    send(s, new JoinPending(fightId, seat));
                } else {
                    if (replaceable) {
                        logJoinFailure(fightId, seat);
                    }
                    rejectAndDrop(s, fightId, seat, JoinRejected.Reason.SEAT_TAKEN);
                }
            } else if (lugar.conexion() == EstadoConexion.RECHAZADO) {
                rejectAndDrop(s, fightId, seat, JoinRejected.Reason.REJECTED);
            } else if (lugar.aprobadoEnMs() != null) {
                bind(s, fightId, seat);
                markApprovedAndConnected(s, lugar);
                send(s, state(s)); // la tarjeta final automática necesita pelea y rounds
                send(s, approvedMessage(pelea, seat, lugar.nombre()));
            } else {
                bind(s, fightId, seat); // el teléfono reenvía el JOIN tras reconectar; no se consulta el token
                send(s, new JoinPending(fightId, seat));
            }
            return;
        }
        switch (tokens.consume(fightId, seat, m.token(), () -> codeBudget(s, fightId, seat, m.token()))) {
            case INVALID -> {
                logJoinFailure(fightId, seat);
                rejectAndDrop(s, fightId, seat, JoinRejected.Reason.TOKEN_INVALID);
            }
            case USED -> rejectAndDrop(s, fightId, seat, JoinRejected.Reason.TOKEN_USED);
            case OK -> {
                var fingerprint = DeviceProof.fingerprint(m.publicKey());
                db.inTransaction(c -> {
                    lugares.save(new LugarJuez(fightId, seat, m.judgeName(), m.deviceId(), fingerprint,
                            EstadoConexion.PENDIENTE, null, null));
                    lugares.savePublicKey(fightId, seat, m.publicKey());
                    log.append(fightId, "JOIN_REQUESTED", "lugar " + seat);
                    return null;
                });
                bind(s, fightId, seat);
                send(s, new JoinPending(fightId, seat));
                events.onJoinRequested(
                        new ServerEvents.JoinRequest(fightId, seat, m.judgeName(), m.deviceId(), fingerprint));
            }
        }
    }

    private void onHello(Session s, Hello m) {
        if (s.authenticated || !consumeNonce(s, m.nonce())) {
            drop(s, Conn.POLICY, "nonce");
            return;
        }
        var lugar = lugares.find(m.fightId(), m.seat()).orElse(null);
        var key = lugar == null ? null : lugares.publicKey(lugar.peleaId(), lugar.numero()).orElse(null);
        if (lugar == null || key == null || lugar.aprobadoEnMs() == null
                || lugar.conexion() == EstadoConexion.RECHAZADO || !Objects.equals(lugar.dispositivo(), m.deviceId())) {
            drop(s, Conn.POLICY, "hello");
            return;
        }
        // Texto firmado con los datos del registro aprobado y el nonce de esta conexión.
        var text = DeviceProof.helloText(lugar.peleaId(), lugar.numero(), lugar.dispositivo(), s.nonce);
        if (!verify(key, text, m.sig())) {
            drop(s, Conn.POLICY, "signature");
            return;
        }
        if (traspasar(s, lugar, key, false)) {
            return;
        }
        bind(s, lugar.peleaId(), lugar.numero());
        markApprovedAndConnected(s, lugar);
        send(s, state(s));
    }

    /**
     * DSK-132: el teléfono pidió su lugar, se quedó sin conexión y no supo que la mesa lo aprobó antes de cambiar la
     * pelea. Reenvía el mismo {@code JOIN}; si es el del lugar aprobado (misma llave, mismo dispositivo y firma válida),
     * se entera de que lo aprobaron y sigue como quien vuelve con {@code HELLO}. No gasta ni valida ningún código.
     */
    private boolean aprobadoSinSaberlo(Session s, Join m) {
        var lugar = lugares.find(m.fightId(), m.seat()).orElse(null);
        var key = lugares.publicKey(m.fightId(), m.seat()).orElse(null);
        if (lugar == null || key == null || lugar.aprobadoEnMs() == null
                || lugar.conexion() == EstadoConexion.RECHAZADO || !key.equals(m.publicKey())
                || !Objects.equals(lugar.dispositivo(), m.deviceId()) || !descartada(m.fightId())
                || !verify(key, DeviceProof.joinText(m.fightId(), m.seat(), m.token(), m.deviceId(), s.nonce), m.sig())) {
            return false;
        }
        return traspasar(s, lugar, key, true);
    }

    /**
     * Si la pelea cerrada de {@code lugar} ya tiene otra en vivo, manda al teléfono a la que sigue; {@code false} si no
     * aplica. Con {@code avisarAprobado}, antes le dice que su lugar se aprobó.
     */
    private boolean traspasar(Session s, LugarJuez lugar, String key, boolean avisarAprobado) {
        Message next = nextFightFor(lugar, key);
        if (next == null) {
            next = divisionTerminadaPara(lugar);
        }
        if (next == null) {
            return false;
        }
        // Pelea cerrada y la función ya sigue. El teléfono solo vacía su bandeja mientras está "sincronizado" (tras
        // un STATE) y difiere NEXT_FIGHT mientras le queden envíos sin ACK. Por eso va primero el STATE de la
        // pelea cerrada (sin totales ni ganador) y luego NEXT_FIGHT; la conexión sigue abierta, ligada a la pelea
        // cerrada y sin tomar el lugar, hasta que el teléfono cierre o venza HANDOFF_GRACE.
        s.authenticated = true;
        unauthenticated.remove(s.conn.id());
        s.approved = true;
        s.handoff = true;
        s.fightId = lugar.peleaId();
        s.seat = lugar.numero();
        log.append(lugar.peleaId(), next instanceof NextFight ? "NEXT_FIGHT_SENT" : "DIVISION_ENDED_SENT",
                "lugar " + lugar.numero() + " al reconectar");
        send(s, state(s));
        if (avisarAprobado) {
            send(s, approvedMessage(peleas.find(lugar.peleaId()).orElseThrow(), lugar.numero(), lugar.nombre()));
        }
        send(s, next);
        timer.schedule(() -> expireHandoff(s.conn.id()), HANDOFF_GRACE.toMillis(), TimeUnit.MILLISECONDS);
        return true;
    }

    /**
     * {@code NEXT_FIGHT} para un {@code HELLO} válido de una pelea cerrada, si la misma llave está en un
     * lugar aprobado de la pelea activa de la misma función; {@code null} si no aplica (se atiende como hoy).
     */
    private NextFight nextFightFor(LugarJuez lugar, String key) {
        var closed = peleas.find(lugar.peleaId()).orElse(null);
        if (closed == null || closed.estado() != EstadoPelea.CERRADA) {
            return null;
        }
        for (var active : siguientes(closed.id())) {
            for (var candidate : lugares.byPelea(active.id())) {
                if (candidate.aprobadoEnMs() != null && candidate.conexion() != EstadoConexion.RECHAZADO
                        && key.equals(lugares.publicKey(active.id(), candidate.numero()).orElse(null))) {
                    return new NextFight(closed.id(), active.id(), candidate.numero(), active.esquinaRoja(),
                            active.esquinaAzul(), active.rounds(), clubDe(db, active.id(), active.esquinaRoja()),
                            clubDe(db, active.id(), active.esquinaAzul()));
                }
            }
        }
        return null;
    }

    /**
     * Las peleas sin cerrar a las que pudo pasar un teléfono de la pelea cerrada {@code fightId}: las de su cartelera o,
     * si es de un combate del torneo, la que está en vivo (DSK-132). Quién tiene lugar en ella lo decide su llave.
     */
    private List<Pelea> siguientes(String fightId) {
        var funcionId = funcionOf(fightId);
        if (funcionId == null) {
            return peleas.findActive().stream().toList();
        }
        return funciones.card(funcionId).stream()
                .filter(row -> row.peleaId() != null && !row.peleaId().equals(fightId))
                .flatMap(row -> peleas.find(row.peleaId()).stream())
                .filter(p -> p.estado() != EstadoPelea.CERRADA).toList();
    }

    /**
     * {@code DIVISION_ENDED} para un {@code HELLO} válido de una pelea que se cambió por otra (DSK-132) en la que ese
     * teléfono no tiene lugar: vuelve a Unirse. {@code null} si la pelea no se cambió o si todavía no hay otra en vivo.
     * DSK-149: también si se cambió la pelea que heredó su lugar después de esta (ver {@link #descartadaSucesora}).
     */
    private DivisionEnded divisionTerminadaPara(LugarJuez lugar) {
        if (peleas.findActive().isEmpty()) {
            return null;
        }
        var propia = log.byPelea(lugar.peleaId()).stream().filter(e -> FightService.DESCARTADA.equals(e.tipo()))
                .findFirst();
        if (propia.isPresent()) {
            return finDeDivision(lugar.peleaId(), propia.get().detalle());
        }
        return descartadaSucesora(lugar).map(division -> finDeDivision(lugar.peleaId(), division)).orElse(null);
    }

    /**
     * DSK-149: la división (el detalle de su {@code DESCARTADA}) de la última pelea que se cambió y que heredó el lugar
     * de {@code lugar}: se creó después de ella y tiene la misma llave y la misma hora de aprobación, que es lo que
     * copian {@link com.sigebox.central.service.LugaresCopiados}. Solo aplica si la pelea de {@code lugar} ya está
     * cerrada, como en {@link #nextFightFor}. Lee solo la base, así que sobrevive a un reinicio. Orden de candados:
     * hub → base de datos.
     */
    private Optional<String> descartadaSucesora(LugarJuez lugar) {
        var cerrada = peleas.find(lugar.peleaId()).filter(p -> p.estado() == EstadoPelea.CERRADA).isPresent();
        var key = lugares.publicKey(lugar.peleaId(), lugar.numero()).orElse(null);
        if (!cerrada || key == null || lugar.aprobadoEnMs() == null) {
            return Optional.empty();
        }
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    SELECT e.detail
                    FROM judge_seat l
                    JOIN fight f ON f.id = l.fight_id
                    JOIN event_log e ON e.fight_id = f.id AND e.type = ?
                    WHERE l.public_key = ? AND l.approved_ms = ? AND l.connection <> ?
                      AND f.rowid > (SELECT rowid FROM fight WHERE id = ?)
                    ORDER BY f.rowid DESC, e.id DESC
                    LIMIT 1
                    """)) {
                ps.setString(1, FightService.DESCARTADA);
                ps.setString(2, key);
                ps.setLong(3, lugar.aprobadoEnMs());
                ps.setString(4, EstadoConexion.RECHAZADO.name());
                ps.setString(5, lugar.peleaId());
                try (var rs = ps.executeQuery()) {
                    return rs.next() ? Optional.of(rs.getString(1)) : Optional.<String>empty();
                }
            }
        });
    }

    /** {@code true} si la pelea se cambió por otra antes de su primer round (DSK-132). */
    private boolean descartada(String fightId) {
        return log.byPelea(fightId).stream().anyMatch(e -> FightService.DESCARTADA.equals(e.tipo()));
    }

    /**
     * El protocolo admite 120 caracteres y ninguno invisible (llegan al pegar desde Excel): el nombre de la división se
     * limpia y se recorta en vez de dejar al teléfono sin aviso.
     */
    private static DivisionEnded finDeDivision(String fightId, String division) {
        var limpio = division.replaceAll("[\\p{Cc}\\p{Cf}]", "").strip();
        if (limpio.isEmpty()) {
            limpio = "Tu división";
        }
        return new DivisionEnded(fightId, limpio.length() > 120 ? limpio.substring(0, 119) + "…" : limpio);
    }

    private boolean consumeNonce(Session s, String nonce) {
        if (s.nonceUsed || !s.nonce.equals(nonce)) {
            return false;
        }
        s.nonceUsed = true;
        return true;
    }

    /** Antes de un JOIN/HELLO válido, cualquier otro mensaje cierra la conexión. */
    private boolean requireAuth(Session s) {
        if (!s.authenticated) {
            drop(s, Conn.POLICY, "unauthenticated");
            return false;
        }
        return true;
    }

    private void bind(Session s, String fightId, int seat) {
        s.authenticated = true;
        unauthenticated.remove(s.conn.id());
        s.fightId = fightId;
        s.seat = seat;
        var old = holders.put(new SeatKey(fightId, seat), s);
        if (old != null && old != s) {
            // Una conexión más nueva toma el lugar; la vieja se cierra sin marcar desconexión.
            sessions.remove(old.conn.id());
            old.conn.close(1000, "replaced");
        }
        // DSK-055: el teléfono ya está en su lugar; su código de vuelta y cualquier cambio pendiente sobran.
        tokens.forgetRejoin(fightId, seat);
        var candidate = candidates.get(new SeatKey(fightId, seat));
        if (candidate != null && candidate.session() != s) {
            candidates.remove(new SeatKey(fightId, seat));
            send(candidate.session(), new JoinRejected(fightId, seat, JoinRejected.Reason.SEAT_TAKEN));
            drop(candidate.session(), Conn.POLICY, "seat back");
        }
    }

    private void markApprovedAndConnected(Session s, LugarJuez lugar) {
        s.approved = true;
        setConexion(lugar.peleaId(), lugar.numero(), EstadoConexion.CONECTADO);
        log.append(lugar.peleaId(), "JUDGE_CONNECTED", "lugar " + lugar.numero());
        events.onJudgeConnected(lugar.peleaId(), lugar.numero());
    }

    // ---- tarjetas ----

    private void onSubmitRound(Session s, SubmitRound m) {
        if (!s.approved) {
            send(s, new Ack(m.id(), false, null, Ack.Error.NOT_APPROVED));
            return;
        }
        // Idempotencia primero: un reenvío tras perder el ACK recibe el mismo ACK aunque el round ya cerró.
        if (processed.seen(s.fightId, s.seat, m.id())) {
            var stored = m.round() == null ? Optional.<TarjetaRound>empty()
                    : tarjetas.find(s.fightId, s.seat, m.round());
            send(s, new Ack(m.id(), true, stored.map(TarjetaRound::estado).orElse(null), null));
            return;
        }
        var pelea = peleas.find(s.fightId).orElseThrow();
        var error = ScoreValidator.validar(new ScoreValidator.Sesion(s.fightId, s.seat, pelea.rounds()), m);
        if (error.isPresent()) {
            send(s, new Ack(m.id(), false, null, error.get()));
            return;
        }
        // Una conexión de traspaso entrega a la pelea cerrada lo que el teléfono no alcanzó a mandar (principio 1).
        // La pelea termina sola al cerrar el último round: su tarjeta tardía aún entra, salvo que una terminación la cortó.
        boolean accepts = pelea.estado() == EstadoPelea.EN_CURSO
                || (pelea.estado() == EstadoPelea.TERMINADA && terminaciones.find(s.fightId).isEmpty())
                || (s.handoff && pelea.estado() == EstadoPelea.CERRADA);
        if (!accepts) {
            send(s, new Ack(m.id(), false, null, Ack.Error.FIGHT_NOT_ACTIVE));
            return;
        }
        int roundNo = m.round();
        var round = rounds.find(s.fightId, roundNo).map(Round::estado).orElse(EstadoRound.PENDIENTE);
        var existing = tarjetas.find(s.fightId, s.seat, roundNo).orElse(null);
        EstadoTarjeta estado;
        if (round == EstadoRound.ABIERTO && (existing == null || existing.origen() == OrigenTarjeta.JUEZ)) {
            estado = EstadoTarjeta.ENVIADA; // también una corrección del juez con el round abierto
        } else if (round == EstadoRound.CERRADO && existing == null) {
            estado = EstadoTarjeta.TARDIA;
        } else {
            if (existing != null && existing.estado() == EstadoTarjeta.CAPTURADA) {
                // Lo capturado manda, pero el organizador debe ver que el juez puntuó distinto o igual.
                logSeat(s, "CARD_OVER_CAPTURE", "round " + roundNo + " juez " + m.red() + "-" + m.blue()
                        + " capturada " + existing.rojo() + "-" + existing.azul());
            }
            send(s, new Ack(m.id(), false, null, Ack.Error.ROUND_NOT_OPEN));
            return;
        }
        long now = clock.getAsLong();
        var card = new TarjetaRound(s.fightId, s.seat, roundNo, m.red(), m.blue(), estado, OrigenTarjeta.JUEZ, now);
        db.inTransaction(c -> {
            processed.markIfNew(s.fightId, s.seat, m.id());
            tarjetas.save(card);
            versiones.append(new VersionTarjeta(s.fightId, s.seat, roundNo,
                    existing == null ? null : existing.rojo(), existing == null ? null : existing.azul(),
                    m.red(), m.blue(), OrigenTarjeta.JUEZ, null, now));
            log.append(s.fightId, "SUBMIT_ROUND", "lugar " + s.seat + " round " + roundNo + " " + estado);
            return null;
        });
        send(s, new Ack(m.id(), true, estado, null));
        events.onCardReceived(card);
    }

    private void onSubmitFinalCard(Session s, SubmitFinalCard m) {
        if (!s.approved) {
            send(s, new Ack(m.id(), false, null, Ack.Error.NOT_APPROVED));
            return;
        }
        if (processed.seen(s.fightId, s.seat, m.id())) {
            send(s, new Ack(m.id(), true, null, null));
            return;
        }
        if (!s.fightId.equals(m.fightId()) || s.seat != m.seat()) {
            send(s, new Ack(m.id(), false, null, Ack.Error.WRONG_SESSION));
            return;
        }
        var pelea = peleas.find(s.fightId).orElseThrow();
        if (pelea.estado() != EstadoPelea.TERMINADA && !(s.handoff && pelea.estado() == EstadoPelea.CERRADA
                && !descartada(s.fightId))) { // una pelea que se cambió por otra no tuvo rounds que firmar
            send(s, new Ack(m.id(), false, null, Ack.Error.FIGHT_NOT_ACTIVE));
            return;
        }
        if (finales.byPelea(s.fightId).stream().anyMatch(f -> f.juez() == s.seat)) {
            send(s, new Ack(m.id(), false, null, Ack.Error.ALREADY_FINAL));
            return;
        }
        // Se reconstruye con lo guardado; nunca con lo que dice el mensaje.
        var cards = ownCards(s.fightId, s.seat);
        var hash = FinalCardHash.of(s.fightId, s.seat, cards);
        var key = lugares.publicKey(s.fightId, s.seat).orElse(null);
        boolean valid = hash.equals(m.hash()) && key != null
                && verify(key, DeviceProof.finalCardText(s.fightId, s.seat, cards), m.sig());
        if (!valid) {
            log.append(s.fightId, "FINAL_CARD_REJECTED", "lugar " + s.seat);
            send(s, new Ack(m.id(), false, null, Ack.Error.BAD_SIGNATURE));
            events.onFinalCardRejected(s.fightId, s.seat);
            return;
        }
        long now = clock.getAsLong();
        db.inTransaction(c -> {
            processed.markIfNew(s.fightId, s.seat, m.id());
            finales.save(new TarjetaFinal(s.fightId, s.seat, hash, now), m.sig());
            log.append(s.fightId, "SUBMIT_FINAL_CARD", "lugar " + s.seat);
            return null;
        });
        send(s, new Ack(m.id(), true, null, null));
        events.onFinalCard(s.fightId, s.seat);
    }

    /** Elección de desempate (DSK-071): como la tarjeta final, firmada, de la sesión y guardada antes del ACK. */
    private void onSubmitTiebreak(Session s, SubmitTiebreak m) {
        if (!s.approved) {
            send(s, new Ack(m.id(), false, null, Ack.Error.NOT_APPROVED));
            return;
        }
        if (processed.seen(s.fightId, s.seat, m.id())) {
            send(s, new Ack(m.id(), true, null, null));
            return;
        }
        if (!s.fightId.equals(m.fightId()) || s.seat != m.seat()) {
            send(s, new Ack(m.id(), false, null, Ack.Error.WRONG_SESSION));
            return;
        }
        var pelea = peleas.find(s.fightId).orElseThrow();
        if (pelea.estado() != EstadoPelea.TERMINADA || !desempates.pedido(s.fightId)) {
            send(s, new Ack(m.id(), false, null, Ack.Error.FIGHT_NOT_ACTIVE));
            return;
        }
        if (desempates.find(s.fightId, s.seat).isPresent()) {
            send(s, new Ack(m.id(), false, null, Ack.Error.ALREADY_FINAL));
            return;
        }
        // El texto firmado se arma con el lugar y la pelea de la sesión.
        var key = lugares.publicKey(s.fightId, s.seat).orElse(null);
        if (key == null || !verify(key, DeviceProof.tiebreakText(s.fightId, s.seat, m.winner()), m.sig())) {
            log.append(s.fightId, "TIEBREAK_REJECTED", "lugar " + s.seat);
            send(s, new Ack(m.id(), false, null, Ack.Error.BAD_SIGNATURE));
            return;
        }
        long now = clock.getAsLong();
        try {
            db.inTransaction(c -> {
                processed.markIfNew(s.fightId, s.seat, m.id());
                desempates.guardar(s.fightId, s.seat, m.winner(), false, m.sig(), now);
                // Sin la esquina: nadie ve qué eligió cada juez mientras falten votos (principio 3).
                log.append(s.fightId, "SUBMIT_TIEBREAK", "lugar " + s.seat);
                return null;
            });
        } catch (DbException e) {
            // La central capturó la elección de este lugar entre la revisión de arriba y el guardado.
            if (desempates.find(s.fightId, s.seat).isEmpty()) {
                throw e;
            }
            send(s, new Ack(m.id(), false, null, Ack.Error.ALREADY_FINAL));
            return;
        }
        send(s, new Ack(m.id(), true, null, null));
    }

    // ---- STATE ----

    private State state(Session s) {
        var pelea = peleas.find(s.fightId).orElseThrow();
        var lugar = lugares.find(s.fightId, s.seat).orElseThrow();
        var current = currentRound(rounds.byPelea(s.fightId));
        boolean finalSent = finales.byPelea(s.fightId).stream().anyMatch(f -> f.juez() == s.seat);
        // Sin desempate pedido el campo se omite, como en un STATE de antes del desempate.
        Boolean tiebreakPending = pelea.estado() == EstadoPelea.TERMINADA && desempates.pedido(s.fightId)
                ? desempates.find(s.fightId, s.seat).isEmpty() : null;
        return new State(s.fightId, s.seat, lugar.nombre(), pelea.esquinaRoja(), pelea.esquinaAzul(), pelea.rounds(),
                pelea.estado(), current.map(Round::numero).orElse(0), current.map(Round::estado).orElse(null),
                ownCards(s.fightId, s.seat), finalSent, tiebreakPending,
                clubDe(db, pelea.id(), pelea.esquinaRoja()), clubDe(db, pelea.id(), pelea.esquinaAzul()));
    }

    /** Solo las tarjetas del juez {@code seat}: un juez nunca ve las de otro ni totales. */
    private List<State.OwnCard> ownCards(String fightId, int seat) {
        var out = new ArrayList<State.OwnCard>();
        for (var t : tarjetas.byPelea(fightId)) {
            if (t.juez() == seat) {
                out.add(new State.OwnCard(t.round(), t.rojo(), t.azul(), t.estado()));
            }
        }
        return out;
    }

    /** El round abierto; si no hay, el último cerrado. */
    private static Optional<Round> currentRound(List<Round> rs) {
        var open = rs.stream().filter(r -> r.estado() == EstadoRound.ABIERTO).findFirst();
        return open.isPresent() ? open
                : rs.stream().filter(r -> r.estado() == EstadoRound.CERRADO).max(Comparator.comparingInt(Round::numero));
    }

    // ---- utilidades ----

    /**
     * El club tal como va en el protocolo (de 1 a 60 caracteres, sin control ni formato, como {@code Fields.text}), o
     * {@code null} si no es válido: el campo se omite.
     */
    static String clubValido(String club) {
        if (club == null || club.isBlank() || club.length() > 60) {
            return null;
        }
        for (int i = 0; i < club.length(); i++) {
            char c = club.charAt(i);
            if (Character.isISOControl(c) || Character.getType(c) == Character.FORMAT) {
                return null;
            }
        }
        return club;
    }

    /**
     * El club de la esquina {@code nombre} de la pelea {@code fightId} (ADR 0009): el {@code peleador.club} del inscrito
     * con ese nombre en la división del combate de la pelea (su rama, categoría y peso). Sin combate (evento anterior),
     * sin club o con un nombre repetido en la división que no da un solo club, {@code null}.
     */
    public static String clubDe(Database db, String fightId, String nombre) {
        return db.inTransaction(c -> {
            try (var ps = c.prepareStatement("""
                    SELECT p.club FROM combate cb
                    JOIN division d ON d.id = cb.division_id
                    JOIN peleador p ON p.funcion_id = d.funcion_id AND p.nombre = ?
                        AND p.rama = d.rama AND p.categoria = d.categoria AND p.peso = d.peso
                    WHERE cb.fight_id = ?
                    """)) {
                ps.setString(1, nombre);
                ps.setString(2, fightId);
                try (var rs = ps.executeQuery()) {
                    String club = null;
                    int clubes = 0;
                    while (rs.next()) {
                        club = rs.getString(1);
                        clubes++;
                    }
                    return clubes == 1 ? clubValido(club) : null;
                }
            }
        });
    }

    private JoinApproved approvedMessage(Pelea pelea, int seat, String judgeName) {
        return new JoinApproved(pelea.id(), seat, judgeName, pelea.esquinaRoja(), pelea.esquinaAzul(), pelea.rounds(),
                clubDe(db, pelea.id(), pelea.esquinaRoja()), clubDe(db, pelea.id(), pelea.esquinaAzul()));
    }

    private List<Session> approvedSessions(String fightId) {
        return holders.values().stream().filter(s -> s.approved && s.fightId.equals(fightId)).toList();
    }

    private void setConexion(String fightId, int seat, EstadoConexion estado) {
        lugares.find(fightId, seat).ifPresent(l -> lugares.save(new LugarJuez(l.peleaId(), l.numero(), l.nombre(),
                l.dispositivo(), l.huellaCredencial(), estado, l.aprobadoPor(), l.aprobadoEnMs())));
    }

    private void rejectAndDrop(Session s, String fightId, int seat, JoinRejected.Reason reason) {
        send(s, new JoinRejected(fightId, seat, reason));
        drop(s, Conn.POLICY, "join rejected");
    }

    private void drop(Session s, int code, String reason) {
        sessions.remove(s.conn.id());
        unauthenticated.remove(s.conn.id());
        forgetLookup(s);
        if (s.fightId != null) {
            holders.remove(new SeatKey(s.fightId, s.seat), s);
            var key = new SeatKey(s.fightId, s.seat);
            var candidate = candidates.get(key);
            if (candidate != null && candidate.session() == s) {
                candidates.remove(key); // un candidato que se cae no queda pendiente
            }
        }
        s.conn.close(code, reason);
    }

    private synchronized void expireIfUnauthenticated(String connId) {
        var s = sessions.get(connId);
        if (s != null && !s.authenticated) {
            drop(s, Conn.POLICY, "timeout");
        }
    }

    private synchronized void expireHandoff(String connId) {
        var s = sessions.get(connId);
        if (s != null && s.handoff) {
            drop(s, 1000, "next fight");
        }
    }

    private void logSeat(Session s, String type, String detail) {
        log.append(s.fightId, type, "lugar " + s.seat + (detail == null ? "" : " " + detail));
    }

    private static void send(Session s, Message m) {
        s.conn.send(Messages.encode(m));
    }

    private static boolean verify(String publicKey, String text, String sig) {
        try {
            return DeviceProof.verify(publicKey, text, sig);
        } catch (RuntimeException e) {
            return false;
        }
    }
}
