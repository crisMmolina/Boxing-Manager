package com.sigebox.central.ui.inicio;

import com.sigebox.central.ui.funcion.FuncionScreen;
import com.sigebox.central.ui.log.LogScreen;
import com.sigebox.central.ui.result.ResultStepScreen;
import com.sigebox.central.ui.rounds.RoundsScreen;
import com.sigebox.central.ui.terms.TermsScreen;
import com.sigebox.central.ui.torneo.ConcentradoScreen;
import com.sigebox.central.ui.torneo.DivisionesScreen;
import com.sigebox.central.ui.torneo.LlaveScreen;
import com.sigebox.central.ui.torneo.SesionesScreen;
import com.sigebox.central.ui.theme.PageHeader.NavBar;
import com.sigebox.central.ui.theme.SideNav;
import com.sigebox.central.ui.theme.StepsBar;
import com.sigebox.central.service.FuncionService;
import com.sigebox.central.service.PeleasDelEvento;
import com.sigebox.central.ui.theme.Motion;
import java.util.List;
import java.util.Set;
import javafx.animation.Animation;
import javafx.scene.Node;
import javafx.scene.layout.StackPane;

/** La barra de la central (DESIGN §5.11). Ningún id se repite, así nunca hay dos activos. */
public final class Nav {

    /** El paso "Jueces" muestra la pantalla de emparejar de la pelea activa. */
    public static final String JUECES = "jueces";

    /** Los pasos de una pelea, en orden. La barra de la app es {@link #STEPS_CON_TORNEO}. */
    public static final List<StepsBar.Item> STEPS = List.of(
            new StepsBar.Item(FuncionScreen.ID, "Evento"),
            new StepsBar.Item(JUECES, "Jueces"),
            new StepsBar.Item(RoundsScreen.ID, "En vivo"),
            new StepsBar.Item(ResultStepScreen.ID, "Resultado"));

    /**
     * «Divisiones» (spec 012 §E): su id es el de la entrada {@link ConcentradoScreen#TORNEO}, que sin divisiones abre
     * Concentrado y con ellas Divisiones. Concentrado y Llave se abren desde ahí.
     */
    public static final StepsBar.Item DIVISIONES = new StepsBar.Item(ConcentradoScreen.TORNEO, "Divisiones");

    /** DSK-082 (DESIGN §7.6): «Sesiones», la ronda de todo el evento en orden. */
    public static final StepsBar.Item SESIONES = new StepsBar.Item(SesionesScreen.ID, "Sesiones");

    /**
     * La barra lateral de la app, en el orden del evento (spec 012 §E): Evento, Divisiones, Sesiones, Jueces, En vivo,
     * Resultado.
     */
    public static final List<StepsBar.Item> STEPS_CON_TORNEO = List.of(STEPS.get(0), DIVISIONES, SESIONES,
            STEPS.get(1), STEPS.get(2), STEPS.get(3));

    /** Enlaces a la derecha: Inicio primero, para volver desde cualquier pantalla. */
    public static final List<StepsBar.Item> LINKS = List.of(
            new StepsBar.Item(InicioScreen.ID, "Inicio"),
            new StepsBar.Item(LogScreen.ID, "Bitácora"));

    /** Pantallas fuera de un evento (spec 005): Inicio, Nuevo evento, la cartelera de consulta y los términos. */
    private static final Set<String> FUERA = Set.of(InicioScreen.ID, NuevoEventoScreen.ID, CarteleraScreen.ID,
            TermsScreen.ID);

    /** Pantallas que se abren desde «Divisiones» y la dejan activa. */
    private static final Set<String> DE_DIVISIONES = Set.of(ConcentradoScreen.ID, DivisionesScreen.ID, LlaveScreen.ID);

    /** {@code true} si la pantalla pertenece al evento en curso y lleva la barra del evento. */
    public static boolean inEvent(String screenId) {
        return !FUERA.contains(screenId);
    }

    /**
     * Ajusta la barra a la pantalla visible: barra del evento dentro de uno; fuera, solo "?" y tema, y el enlace
     * "Inicio" si no se está ya en Inicio.
     */
    public static void apply(NavBar bar, String screenId) {
        boolean in = inEvent(screenId);
        bar.showEvent(in, in || InicioScreen.ID.equals(screenId) ? null : InicioScreen.ID);
        bar.select(stepOf(screenId));
    }

    /**
     * Avance del evento: la pelea en curso o la siguiente programada, contada desde 1 ({@code [n, total]}); con todas
     * cerradas o saltadas, {@code [total, total]}; sin peleas, {@code [0, 0]}.
     */
    public static int[] progress(List<FuncionService.Fila> cartelera) {
        int total = cartelera.size();
        for (int i = 0; i < total; i++) {
            var e = cartelera.get(i).estado();
            if (e == FuncionService.Estado.EN_CURSO) {
                return new int[] {i + 1, total};
            }
        }
        for (int i = 0; i < total; i++) {
            if (cartelera.get(i).estado() == FuncionService.Estado.PROGRAMADA) {
                return new int[] {i + 1, total};
            }
        }
        return new int[] {total, total};
    }

    /** Pasos ya recorridos: los anteriores al paso de {@code screenId}; ninguno si la pantalla no es un paso. */
    public static List<String> doneBefore(String screenId) {
        return doneBefore(STEPS, screenId);
    }

    private static List<String> doneBefore(List<StepsBar.Item> steps, String screenId) {
        var ids = steps.stream().map(StepsBar.Item::id).toList();
        int i = ids.indexOf(stepOf(screenId));
        return i < 0 ? List.of() : ids.subList(0, i);
    }

    /** El paso de la barra que queda activo en {@code screenId}. */
    public static String stepOf(String screenId) {
        return DE_DIVISIONES.contains(screenId) ? DIVISIONES.id() : screenId;
    }

    /** «N de M» de la barra lateral: las peleas del evento, no la cartelera a mano (spec 012 §A). */
    public static void showProgress(SideNav bar, PeleasDelEvento peleas, String evento, String nombre) {
        var avance = peleas.progreso(evento);
        bar.showProgress(nombre, avance.actual(), avance.total());
    }

    /** ✓ en los pasos de la barra anteriores al de {@code screenId}. */
    public static void markDone(SideNav bar, String screenId) {
        bar.markDone(doneBefore(STEPS_CON_TORNEO, screenId));
    }

    /** Cambia la pantalla visible con la entrada de {@link Motion#enter} (solo fundido si se reduce el movimiento). */
    public static Animation swap(StackPane content, Node next) {
        content.getChildren().setAll(next);
        return Motion.enter(next);
    }

    private Nav() {
    }
}
