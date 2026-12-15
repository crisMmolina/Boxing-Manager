package com.sigebox.juez.tiebreak;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.sigebox.core.model.Esquina;
import com.sigebox.core.protocol.Ack;
import com.sigebox.core.protocol.Message;
import com.sigebox.core.protocol.State;
import com.sigebox.core.protocol.SubmitTiebreak;

/**
 * Desempate (AND-042, spec 010): el juez elige Roja o Azul, sin puntos. La elección se firma con la pelea y el lugar
 * de la sesión (nunca los de un mensaje) y va a la bandeja de salida, que la reenvía hasta su {@code ACK}.
 */
public class TiebreakViewModel extends ViewModel {

    /** Quien entrega el mensaje a la bandeja de salida ({@code JudgeConnection::submit}). */
    public interface Submitter {
        void submit(Message message);
    }

    private final TiebreakChoice.Signer signer;
    private final Submitter submitter;
    private final MutableLiveData<TiebreakUi> ui = new MutableLiveData<>();

    private String fightId;
    private int seat;
    private TiebreakUi.Phase phase = TiebreakUi.Phase.LOADING;
    private Esquina selected;
    private String pendingId;

    public TiebreakViewModel(TiebreakChoice.Signer signer, Submitter submitter) {
        this.signer = signer;
        this.submitter = submitter;
        publish();
    }

    public LiveData<TiebreakUi> ui() {
        return ui;
    }

    /** La sesión guardada y lo que ya hay en la bandeja para su pelea. */
    public void onSession(String sessionFight, int sessionSeat, TiebreakStatus status) {
        fightId = sessionFight;
        seat = sessionSeat;
        if (phase == TiebreakUi.Phase.LOADING || phase == TiebreakUi.Phase.CHOOSING) {
            switch (status.state) {
                case SENDING:
                    phase = TiebreakUi.Phase.SENDING;
                    pendingId = status.messageId;
                    break;
                case SENT:
                    phase = TiebreakUi.Phase.SENT;
                    break;
                case REJECTED:
                    phase = TiebreakUi.Phase.REJECTED;
                    break;
                case NOT_SENT:
                default:
                    phase = TiebreakUi.Phase.CHOOSING;
                    break;
            }
        }
        publish();
    }

    public void select(Esquina corner) {
        if (phase != TiebreakUi.Phase.CHOOSING) {
            return;
        }
        selected = corner;
        publish();
    }

    /** Firma y guarda la elección. Solo una vez: después se espera el {@code ACK}. */
    public void submit() {
        if (phase != TiebreakUi.Phase.CHOOSING || selected == null || fightId == null) {
            return;
        }
        SubmitTiebreak choice = TiebreakChoice.build(fightId, seat, selected, signer);
        pendingId = choice.id();
        phase = TiebreakUi.Phase.SENDING;
        publish();
        submitter.submit(choice);
    }

    public void onMessage(Message message) {
        if (message instanceof Ack ack) {
            if (phase == TiebreakUi.Phase.SENDING && ack.ackId().equals(pendingId)) {
                phase = Boolean.TRUE.equals(ack.ok()) ? TiebreakUi.Phase.SENT : TiebreakUi.Phase.REJECTED;
                pendingId = null;
                publish();
            }
        } else if (message instanceof State state) {
            // La central ya no pide desempate (p. ej. el supervisor capturó la elección): nada que elegir.
            if (phase == TiebreakUi.Phase.CHOOSING && state.fightId().equals(fightId)
                    && Boolean.FALSE.equals(state.tiebreakPending())) {
                phase = TiebreakUi.Phase.RESOLVED;
                publish();
            }
        }
    }

    private void publish() {
        boolean send = phase == TiebreakUi.Phase.CHOOSING && selected != null && fightId != null;
        ui.setValue(new TiebreakUi(phase, selected, send));
    }
}
