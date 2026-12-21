package com.sigebox.juez.score;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.sigebox.core.model.EstadoPelea;
import com.sigebox.core.model.EstadoRound;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.FightEnded;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.RoundClosed;
import com.sigebox.core.protocol.RoundOpened;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitRound;
import com.sigebox.core.protocol.TiebreakRequest;
import com.sigebox.core.validation.ScoreValidator;
import com.sigebox.juez.net.ConnectionState;

import java.util.HashMap;
import java.util.Map;

/**
 * Captura de un round con una mano: ROJA y luego AZUL, 0–10, sin valor por defecto. Enviar solo con ambos valores
 * válidos ({@link ScoreValidator}) y el round abierto. Con el round abierto se puede corregir: cada corrección es un
 * {@code SUBMIT_ROUND} nuevo (RJ-05). Solo se llama desde el hilo principal.
 */
public class ScoreViewModel extends ViewModel {

    /** Quien entrega el mensaje a la bandeja de salida ({@code JudgeConnection::submit}). */
    public interface Submitter {
        void submit(Message message);
    }

    /**
     * AND-035: el borrador del round abierto en Room. {@code save} se llama en cada toque de − o +; la implementación
     * escribe fuera del hilo principal, en orden.
     */
    public interface Drafts {
        Drafts NONE = new Drafts() {
            @Override
            public void save(String fightId, int seat, int round, Integer red, Integer blue) {
            }

            @Override
            public void clear() {
            }
        };

        void save(String fightId, int seat, int round, Integer red, Integer blue);

        void clear();
    }

    private final Submitter submitter;
    private final Drafts drafts;
    private final MutableLiveData<ScoreUi> ui = new MutableLiveData<>();

    private String fightId;
    private int seat;
    private String judgeName = "";
    private ConnectionState.Status connection = ConnectionState.Status.DISCONNECTED;
    private int round;
    private Integer rounds;
    private EstadoRound roundStatus = EstadoRound.PENDIENTE;
    private final Map<Integer, ScoreUi.Card> cards = new HashMap<>();
    /** id del mensaje sin ACK → round; y la tarjeta anterior para restaurarla si se rechaza. */
    private final Map<String, Integer> pending = new HashMap<>();
    private final Map<String, ScoreUi.Card> previous = new HashMap<>();
    private ScoreUi.Corner selected = ScoreUi.Corner.RED;
    private Integer red;
    private Integer blue;
    private boolean editing;
    private Ack.Error lastError;
    private boolean fightEnded;
    /** Round cerrado que la central pide calificar ya ({@code mustSubmit}); lo atiende AND-006. */
    /** AND-040: rounds cerrados sin tarjeta que falta pedir tarde, en orden; ninguno se pisa con el siguiente. */
    private final java.util.TreeSet<Integer> lateRequests = new java.util.TreeSet<>();
    /** Esta instancia captura un round tardío: el round no cambia y se califica aunque esté cerrado. */
    private boolean lateMode;
    /** AND-042: la central pidió desempate y falta la elección o su {@code ACK}. */
    private boolean tiebreakAsked;
    /** AND-035: borrador leído de Room que espera a saber pelea, lugar y round para restaurarse. */
    private Integer[] draft;
    private String draftFight;
    private int draftSeat;
    private int draftRound;

    public ScoreViewModel(Submitter submitter) {
        this(submitter, Drafts.NONE);
    }

    public ScoreViewModel(Submitter submitter, Drafts drafts) {
        this.submitter = submitter;
        this.drafts = drafts;
        publish();
    }

    /** AND-035: el borrador guardado (al abrir la pantalla tras un cierre). */
    public void onDraft(String draftFight, int draftSeat, int draftRound, Integer draftRed, Integer draftBlue) {
        this.draftFight = draftFight;
        this.draftSeat = draftSeat;
        this.draftRound = draftRound;
        this.draft = new Integer[] {draftRed, draftBlue};
        publish();
    }

    /**
     * Aplica el borrador si es de esta pelea, este lugar y el round abierto sin tarjeta; si es de otra pelea, otro
     * lugar o un round ya pasado, se descarta y se borra. Mientras no se sepa el round, espera.
     */
    private void restoreDraft() {
        if (draft == null || fightId == null || round <= 0 || lateMode) {
            return;
        }
        boolean mine = draftFight.equals(fightId) && draftSeat == seat;
        if (!mine || draftRound < round) {
            discardDraft();
            return;
        }
        if (draftRound > round) {
            return; // el round del borrador todavía no llega a este teléfono
        }
        if (isRoundOpen() && cards.get(round) == null && !editing && red == null && blue == null) {
            red = draft[0];
            blue = draft[1];
            selected = red == null ? ScoreUi.Corner.RED : ScoreUi.Corner.BLUE;
            draft = null;
        } else if (cards.get(round) != null || roundStatus == EstadoRound.CERRADO) {
            discardDraft();
        }
    }

    private void discardDraft() {
        draft = null;
        drafts.clear();
    }

    /** AND-035: guarda lo que hay en pantalla del round abierto (no en tardío ni corrigiendo). */
    private void saveDraft() {
        if (fightId != null && round > 0 && !lateMode && !editing) {
            drafts.save(fightId, seat, round, red, blue);
        }
    }

    public LiveData<ScoreUi> ui() {
        return ui;
    }

    public void setSession(String fightId, int seat, String judgeName) {
        this.fightId = fightId;
        this.seat = seat;
        this.judgeName = judgeName;
        publish();
    }

    public void onConnection(ConnectionState state) {
        connection = state.status;
        if (lateMode) {
            publish();
            return;
        }
        if (state.currentRound != null && state.currentRound != round) {
            newRound(state.currentRound);
        }
        if (state.roundStatus != null) {
            roundStatus = state.roundStatus;
        }
        publish();
    }

    /** Tarjetas guardadas en la bandeja (al abrir la pantalla o volver a ella). */
    public void onOwnCards(Map<Integer, OwnCards.Row> rows) {
        for (OwnCards.Row row : rows.values()) {
            cards.put(row.round, new ScoreUi.Card(row.red, row.blue, row.status));
            if (row.status == ScoreUi.CardStatus.SENDING) {
                pending.put(row.messageId, row.round);
            }
        }
        publish();
    }

    public void onMessage(Message message) {
        if (!lateMode) {
            trackTiebreak(message);
        }
        if (message instanceof Ack ack) {
            onAck(ack);
        } else if (lateMode) {
            // La pantalla de tardío solo sigue los ACK de su round.
        } else if (message instanceof State state) {
            rounds = state.rounds();
            for (State.OwnCard own : state.cards()) {
                if (!pending.containsValue(own.round())) {
                    cards.put(own.round(),
                            new ScoreUi.Card(own.red(), own.blue(), ScoreUi.CardStatus.from(own.status())));
                }
            }
            if (state.currentRound() != null && state.currentRound() > 0 && state.currentRound() != round) {
                newRound(state.currentRound());
            }
            if (state.roundStatus() != null) {
                roundStatus = state.roundStatus();
            }
            boolean over = state.fightStatus() == EstadoPelea.TERMINADA
                    || state.fightStatus() == EstadoPelea.CERRADA;
            fightEnded = fightEnded || (over && !state.finalCardSent());
        } else if (message instanceof RoundOpened opened) {
            if (opened.round() != round) {
                newRound(opened.round());
            }
            roundStatus = EstadoRound.ABIERTO;
        } else if (message instanceof RoundClosed closed) {
            if (closed.round() == round) {
                roundStatus = EstadoRound.CERRADO;
                editing = false;
            }
            if (closed.mustSubmit()) {
                lateRequests.add(closed.round());
            }
        } else if (message instanceof FightEnded) {
            fightEnded = true;
        }
        publish();
    }

    /** AND-042: la central pidió desempate para la pelea de la sesión y aún no está resuelto. */
    public boolean tiebreakRequested() {
        return tiebreakAsked;
    }

    /**
     * AND-042: lo que dice la bandeja de salida del desempate de la pelea de la sesión. Una elección sin {@code ACK}
     * (cierre forzado) vuelve a pedir la pantalla; una confirmada o rechazada ya no.
     */
    public void onTiebreakStatus(com.sigebox.juez.tiebreak.TiebreakStatus status) {
        if (status.state == com.sigebox.juez.tiebreak.TiebreakStatus.State.SENDING) {
            tiebreakAsked = true;
        } else if (!status.needsScreen()) {
            tiebreakAsked = false;
        }
        publish();
    }

    /** {@code TIEBREAK_REQUEST} o un {@code STATE} con {@code tiebreakPending} de la pelea de la sesión. */
    private void trackTiebreak(Message message) {
        if (message instanceof TiebreakRequest request) {
            if (fightId == null || fightId.equals(request.fightId())) {
                tiebreakAsked = true;
            }
        } else if (message instanceof State state && (fightId == null || fightId.equals(state.fightId()))) {
            if (Boolean.TRUE.equals(state.tiebreakPending())) {
                tiebreakAsked = true;
            } else if (Boolean.FALSE.equals(state.tiebreakPending())) {
                tiebreakAsked = false; // la central ya no lo pide (el campo ausente no dice nada)
            }
        }
    }

    /** La pantalla ya abrió la captura tardía pedida. */
    public void lateHandled() {
        lateRequests.pollFirst();
        publish();
    }

    /** Modo tardío (AND-006): califica {@code lateRound} aunque esté cerrado; sin corrección después. */
    public void openLate(int lateRound) {
        lateMode = true;
        newRound(lateRound);
        publish();
    }

    public void selectCorner(ScoreUi.Corner corner) {
        selected = corner;
        publish();
    }

    /** Una tecla es el valor completo (el 10 tiene tecla propia); Roja pasa sola a Azul. */
    public void key(int value) {
        if (!current().inputEnabled() || ScoreValidator.validarValores(value, value).isPresent()) {
            return;
        }
        if (selected == ScoreUi.Corner.RED) {
            red = value;
            selected = ScoreUi.Corner.BLUE;
        } else {
            blue = value;
        }
        saveDraft();
        publish();
    }

    /** Tope de cada esquina en los botones − y +; también la base del primer toque. */
    public static final int MAX_VALUE = 10;

    /**
     * Botón − o + de una esquina: suma {@code delta} dentro de 0–10. Sin valor por defecto (decisión de cris, AND-017):
     * la esquina empieza vacía y el primer toque cuenta desde 10 (+ da 10, − da 9).
     */
    public void adjust(ScoreUi.Corner corner, int delta) {
        if (!current().inputEnabled()) {
            return;
        }
        Integer value = corner == ScoreUi.Corner.RED ? red : blue;
        int next = Math.max(0, Math.min(MAX_VALUE, (value == null ? MAX_VALUE : value) + delta));
        if (corner == ScoreUi.Corner.RED) {
            red = next;
        } else {
            blue = next;
        }
        selected = corner;
        saveDraft();
        publish();
    }

    public void backspace() {
        if (selected == ScoreUi.Corner.RED) {
            red = null;
        } else {
            blue = null;
        }
        saveDraft();
        publish();
    }

    /**
     * AND-049 («Borrar los dos», v7): vacía las dos esquinas del round abierto; Enviar queda desactivado hasta volver
     * a calificar las dos. Fuera de la captura no hace nada.
     */
    public void clearBoth() {
        if (!current().inputEnabled()) {
            return;
        }
        red = null;
        blue = null;
        selected = ScoreUi.Corner.RED;
        saveDraft();
        publish();
    }

    /**
     * AND-049: las tarjetas que este juez ya mandó, por round (solo las suyas: nunca totales ni ganador, principio 3).
     * Copia de solo lectura, en orden de round.
     */
    public java.util.SortedMap<Integer, ScoreUi.Card> ownCards() {
        return java.util.Collections.unmodifiableSortedMap(new java.util.TreeMap<>(cards));
    }

    public void startCorrection() {
        ScoreUi.Card card = cards.get(round);
        if (card == null || !isRoundOpen()) {
            return;
        }
        editing = true;
        red = card.red;
        blue = card.blue;
        selected = ScoreUi.Corner.RED;
        publish();
    }

    public void submit() {
        if (!current().sendEnabled) {
            return;
        }
        SubmitRound message = new SubmitRound(fightId, seat, round, red, blue);
        previous.put(message.id(), cards.get(round));
        pending.put(message.id(), round);
        cards.put(round, new ScoreUi.Card(red, blue, ScoreUi.CardStatus.SENDING));
        editing = false;
        red = null;
        blue = null;
        selected = ScoreUi.Corner.RED;
        lastError = null;
        submitter.submit(message);
        discardDraft(); // la tarjeta ya está en la Outbox
        publish();
    }

    private void onAck(Ack ack) {
        Integer ackRound = pending.remove(ack.ackId());
        if (ackRound == null) {
            return;
        }
        ScoreUi.Card before = previous.remove(ack.ackId());
        ScoreUi.Card sent = cards.get(ackRound);
        if (!ack.ok()) {
            lastError = ack.error();
            if (before == null) {
                cards.remove(ackRound);
            } else {
                cards.put(ackRound, before);
            }
            return;
        }
        ScoreUi.CardStatus status = ScoreUi.CardStatus.from(ack.status());
        if (before != null && status == ScoreUi.CardStatus.SENT) {
            status = ScoreUi.CardStatus.CORRECTED;
        }
        if (sent != null) {
            cards.put(ackRound, new ScoreUi.Card(sent.red, sent.blue, status));
        }
    }

    private void newRound(int number) {
        round = number;
        red = null;
        blue = null;
        selected = ScoreUi.Corner.RED;
        editing = false;
        lastError = null;
    }

    private boolean isRoundOpen() {
        return round > 0 && (lateMode || roundStatus == EstadoRound.ABIERTO);
    }

    private ScoreUi current() {
        ScoreUi.Card card = cards.get(round);
        boolean open = isRoundOpen();
        boolean inputOpen = open && (card == null || editing);
        boolean send = fightId != null && inputOpen && ScoreValidator.validarValores(red, blue).isEmpty();
        boolean canCorrect = open && card != null && !editing && !lateMode;
        return new ScoreUi(judgeName, seat, connection, round, rounds, open, selected, red, blue, editing, send,
                canCorrect, card, lastError, fightEnded, lateRequests.isEmpty() ? null : lateRequests.first(), lateMode);
    }

    private void publish() {
        restoreDraft();
        ui.setValue(current());
    }
}
