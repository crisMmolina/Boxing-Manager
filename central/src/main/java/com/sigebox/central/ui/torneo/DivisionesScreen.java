package com.sigebox.central.ui.torneo;

import com.sigebox.central.export.ReporteAvance;
import com.sigebox.central.export.ReporteLlave;
import com.sigebox.central.service.CombateService;
import com.sigebox.central.service.TorneoService.Division;
import com.sigebox.central.service.TorneoService.Inscrito;
import com.sigebox.central.ui.Screens;
import com.sigebox.central.ui.theme.ActionMenu;
import com.sigebox.central.ui.theme.Icons;
import com.sigebox.central.ui.theme.Motion;
import com.sigebox.central.ui.theme.PageHeader;
import com.sigebox.central.ui.theme.Ui;
import com.sigebox.central.ui.torneo.TorneoQuery.EstadoDivision;
import com.sigebox.central.ui.torneo.TorneoQuery.VistaDivision;
import com.sigebox.core.torneo.Avance;
import com.sigebox.core.torneo.Concentrado;
import com.sigebox.core.torneo.Ronda;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.beans.value.ChangeListener;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Divisiones (spec 011 §A, DESIGN §7.8): la lista de divisiones del evento agrupada por rama y categoría, cada una con
 * sus inscritos y su estado (sin sortear, sorteada, bloqueada, en curso, con campeón). Desde aquí se crean, renombran
 * y unen divisiones, y se agregan, editan, mueven o dan de baja inscritos. Receta «lista»: filas, no tarjetas.
 */
public final class DivisionesScreen {

    public static final String ID = "divisiones";

    /** Dónde se desbloquea (spec 012 §G): la llave, no esta pantalla. */
    static final String DONDE_DESBLOQUEAR = "Ábrela y usa ⋯ › Desbloquear sorteo";
    static final String BLOQUEADA = "La llave ya está bloqueada: desbloquéala para cambiar sus inscritos.";

    private static final String FOCO = "-fx-border-color: -sg-accent; -fx-border-width: 2px; -fx-border-radius: 16px;"
            + " -fx-padding: 8px 12px 8px 12px;"; // el borde ocupa 2 px: el contenido no se mueve

    private enum Filtro { TODAS, SIN_SORTEAR, EN_CURSO, TERMINADAS }

    private final TorneoQuery query;
    private final Consumer<String> go;
    private final TorneoQuery.Dialogos dialogos;

    private final PageHeader header = new PageHeader("Divisiones");
    private final Label next = Ui.next("Abre una división para sortear su llave.");
    private final VBox body = new VBox(16);
    private final Label status = Ui.support("");
    private final VBox lista = new VBox(4);
    private final TextField buscar = new TextField();
    private final Set<Long> abiertas = new HashSet<>();
    private VBox busca;
    private Filtro filtro = Filtro.TODAS;
    private String evento;
    private List<VistaDivision> ultimas;

    public DivisionesScreen(TorneoQuery query, Consumer<String> go, TorneoQuery.Dialogos dialogos) {
        this.query = query;
        this.go = go;
        this.dialogos = dialogos;
    }

    /** Registra Divisiones con {@code dialogos} ({@link TorneoQuery#DIALOGOS} en la app). */
    public static void register(Screens<Node> screens, TorneoQuery query, Consumer<String> go,
            TorneoQuery.Dialogos dialogos) {
        screens.register(ID, "Divisiones", () -> new DivisionesScreen(query, go, dialogos).build());
    }

    Node build() {
        buscar.setPromptText("Ej. Ana Pérez");
        busca = Ui.field("Buscar", buscar);
        busca.setPrefWidth(240);
        buscar.textProperty().addListener((o, a, b) -> {
            if (ultimas != null) {
                llenar(ultimas);
            }
        });
        var root = new VBox(16, header, next, body, status);
        root.getStyleClass().add("torneo-divisiones");
        draw();
        return root;
    }

    private void draw() {
        List<VistaDivision> vistas;
        try {
            evento = query.evento().orElse(null);
            vistas = evento == null ? List.of() : query.divisiones(evento);
        } catch (RuntimeException ex) {
            error();
            return;
        }
        ultimas = vistas;
        if (evento == null) {
            header.context(null).action(null);
            Ui.next(next, "Crea el evento en Evento.");
            body.getChildren().setAll(Ui.card(Ui.cardTitle("Aún no hay evento."),
                    Ui.support("Las divisiones salen del concentrado de un evento.")));
            return;
        }
        int inscritos = vistas.stream().mapToInt(v -> v.inscritos().size()).sum();
        header.context(query.nombreEvento(evento) + " · " + (vistas.size() == 1 ? "1 división" : vistas.size()
                + " divisiones") + " · " + TorneoQuery.inscritos(inscritos));
        if (vistas.isEmpty()) {
            var subir = Ui.primary("Subir concentrado");
            subir.setOnAction(e -> go.accept(ConcentradoScreen.ID));
            header.action(subir);
            Ui.next(next, "Sube el concentrado del evento.");
            body.getChildren().setAll(Ui.card(Ui.cardTitle("Aún no hay divisiones. Salen del concentrado."),
                    Ui.support("Al revisar el concentrado, «Crear divisiones» arma una por cada rama, categoría y "
                            + "peso.")));
            return;
        }
        var nueva = Ui.primary("Nueva división");
        nueva.setGraphic(icono("plus", "on-primary"));
        nueva.setOnAction(e -> nuevaDivision());
        var concentrado = Ui.secondary("Ver concentrado");
        concentrado.setOnAction(e -> go.accept(ConcentradoScreen.ID));
        var acciones = new HBox(8, concentrado, nueva);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        header.action(acciones);
        Ui.next(next, "Abre una división para sortear su llave.");

        var filtros = new HBox(8, chip(Filtro.TODAS, "Todas", vistas), chip(Filtro.SIN_SORTEAR, "Sin sortear", vistas),
                chip(Filtro.EN_CURSO, "En curso", vistas), chip(Filtro.TERMINADAS, "Terminadas", vistas));
        filtros.setAlignment(Pos.CENTER_LEFT);
        var barra = new HBox(12, filtros, Ui.grow(), busca);
        barra.setAlignment(Pos.BOTTOM_LEFT);
        llenar(vistas);
        // DSK-084: el avance del evento va en su propia fila, a la derecha, para no apretar el encabezado.
        var avance = Ui.secondary("Avance del evento");
        avance.setOnAction(e -> descargarEvento());
        var descargas = new HBox(avance);
        descargas.setAlignment(Pos.CENTER_RIGHT);
        body.getChildren().setAll(descargas, barra, lista);
    }

    /** «No se pudieron leer las divisiones.»: la lista que ya estaba a la vista no se vacía. */
    private void error() {
        var reintentar = Ui.secondary("Reintentar");
        reintentar.setOnAction(e -> draw());
        var l = Ui.body("No se pudieron leer las divisiones.");
        l.setGraphic(icono("circle-alert", null));
        l.setGraphicTextGap(10);
        var aviso = new HBox(12, l, Ui.grow(), reintentar);
        aviso.getStyleClass().addAll("card", "hero", "compact");
        aviso.setStyle("-fx-background-radius: 12px;");
        aviso.setAlignment(Pos.CENTER_LEFT);
        Ui.next(next, "Reintenta leer las divisiones.");
        if (ultimas == null) {
            header.action(null);
            body.getChildren().setAll(aviso);
        } else {
            body.getChildren().add(0, aviso);
        }
    }

    private static Predicate<VistaDivision> pasa(Filtro f) {
        return switch (f) {
            case TODAS -> v -> true;
            case SIN_SORTEAR -> v -> v.estado() == EstadoDivision.SIN_SORTEAR;
            case EN_CURSO -> v -> v.estado() == EstadoDivision.SORTEADA || v.estado() == EstadoDivision.BLOQUEADA
                    || v.estado() == EstadoDivision.EN_CURSO;
            case TERMINADAS -> v -> v.estado() == EstadoDivision.CON_CAMPEON;
        };
    }

    private Button chip(Filtro f, String texto, List<VistaDivision> vistas) {
        var b = new Button(texto + " " + vistas.stream().filter(pasa(f)).count());
        b.getStyleClass().setAll("chip", f == filtro ? "pending" : "neutral");
        b.setOnAction(e -> {
            filtro = f;
            draw();
        });
        return b;
    }

    private void llenar(List<VistaDivision> vistas) {
        var texto = Concentrado.normalizar(buscar.getText());
        var grupos = new LinkedHashMap<String, List<VistaDivision>>();
        for (var v : vistas) {
            boolean coincide = texto.isEmpty() || Concentrado.normalizar(v.titulo()).contains(texto)
                    || v.inscritos().stream().anyMatch(i -> i.nombre().contains(texto));
            if (pasa(filtro).test(v) && coincide) {
                grupos.computeIfAbsent(v.grupo(), k -> new ArrayList<>()).add(v);
            }
        }
        var nodos = new ArrayList<Node>();
        if (grupos.isEmpty()) {
            var todas = Ui.secondary("Ver todas");
            todas.setOnAction(e -> {
                filtro = Filtro.TODAS;
                buscar.setText("");
                draw();
            });
            var vacio = new HBox(12, Ui.body(vacio()), todas);
            vacio.setAlignment(Pos.CENTER_LEFT);
            nodos.add(vacio);
        }
        grupos.forEach((grupo, suyas) -> {
            var titulo = new Label(grupo);
            titulo.getStyleClass().add("field-label");
            titulo.setPadding(new Insets(12, 0, 4, 0));
            nodos.add(titulo);
            suyas.forEach(v -> nodos.add(fila(v)));
        });
        lista.getChildren().setAll(nodos);
    }

    private String vacio() {
        if (!buscar.getText().isBlank()) {
            return "Ninguna división con ese nombre.";
        }
        return switch (filtro) {
            case SIN_SORTEAR -> "Ninguna división sin sortear.";
            case EN_CURSO -> "Ninguna división en curso.";
            case TERMINADAS -> "Ninguna división terminada.";
            case TODAS -> "Ninguna división.";
        };
    }

    private Node fila(VistaDivision v) {
        var d = v.division();
        boolean bloqueada = d.bloqueada();
        var numero = Ui.numeral(String.valueOf(v.inscritos().size()), "neutral");
        numero.setMinWidth(40);
        var nombre = Ui.body(v.titulo());
        nombre.setStyle("-fx-font-weight: bold; -fx-font-size: 16px;");
        var texto = new VBox(2, nombre, Ui.support(TorneoQuery.inscritos(v.inscritos().size())));
        var chip = estado(v);
        chip.setMinWidth(Region.USE_PREF_SIZE);
        var menu = new ActionMenu("Más acciones de la división " + v.titulo());
        boolean abierta = abiertas.contains(d.id());
        menu.add(abierta ? "Ocultar inscritos" : "Ver inscritos", () -> alternar(d.id()));
        menu.add("Ver llave", () -> LlaveScreen.abrir(query, d.id(), go));
        menu.add("Renombrar", () -> dialogos.nombre(v.titulo()).ifPresent(n -> act(() -> {
            query.torneo().renombrarDivision(evento, d.id(), n);
            return "División renombrada: " + n.strip() + ".";
        })));
        menu.add("Agregar inscrito", () -> dialogos.inscrito("Agregar inscrito", "", "").ifPresent(r -> act(() -> {
            query.torneo().agregarInscrito(evento, d.id(), r[0], r[1]);
            return "Inscrito agregado a " + v.titulo() + ".";
        }))).setDisable(bloqueada);
        menu.add("Unir con otra división", () -> unir(v)).setDisable(bloqueada);
        // DSK-084: la llave y el avance de la división se descargan en PDF o Excel (la extensión la elige la mesa).
        menu.add("Descargar llave", () -> descargar(v, true));
        menu.add("Descargar avance", () -> descargar(v, false));
        var linea = new HBox(16, numero, texto, Ui.grow(), chip, menu);
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setMinHeight(56);
        var box = new VBox(4, linea);
        box.getStyleClass().add("cartelera-row");
        box.setAccessibleText(v.titulo() + ", " + TorneoQuery.inscritos(v.inscritos().size()) + ", "
                + chip.getText());
        // DSK-086 (DESIGN §7.8): la fila entera abre su Llave con clic o Enter; ⋯ › «Ver inscritos» la expande.
        box.setCursor(Cursor.HAND);
        box.setAccessibleHelp("Enter abre su llave.");
        box.setFocusTraversable(true);
        // Foco visible (DESIGN §7.9): anillo de 2 px `accent`, como el de los botones. Sigue al dueño del foco de la
        // escena (no a la ventana activa) y suelta la escena cuando la fila sale de ella.
        ChangeListener<Node> foco = (o, a, dueno) -> box.setStyle(dueno == box ? FOCO : "");
        box.sceneProperty().addListener((o, antes, ahora) -> {
            if (antes != null) {
                antes.focusOwnerProperty().removeListener(foco);
            }
            if (ahora != null) {
                ahora.focusOwnerProperty().addListener(foco);
            }
        });
        box.setOnMouseClicked(e -> {
            if (!(e.getTarget() instanceof Node n && (esMenu(n) || n != box && enInscrito(n, box)))) {
                LlaveScreen.abrir(query, d.id(), go);
            }
        });
        box.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER && !(e.getTarget() instanceof Node n && esMenu(n))) {
                e.consume();
                LlaveScreen.abrir(query, d.id(), go);
            }
        });
        if (bloqueada) {
            var why = new VBox(2, Ui.support(BLOQUEADA), Ui.support(DONDE_DESBLOQUEAR));
            why.setPadding(new Insets(0, 0, 0, 56));
            box.getChildren().add(why);
        }
        if (abierta) {
            for (var i : v.inscritos()) {
                box.getChildren().add(inscrito(v, i));
            }
            if (v.inscritos().isEmpty()) {
                var l = Ui.support("Sin inscritos. Agrega uno desde ⋯.");
                l.setPadding(new Insets(0, 0, 0, 56));
                box.getChildren().add(l);
            }
        }
        Motion.lift(box);
        return box;
    }

    private Node inscrito(VistaDivision v, Inscrito i) {
        var nombre = TorneoQuery.bonito(i.nombre());
        var menu = new ActionMenu("Más acciones de " + nombre);
        menu.add("Editar", () -> dialogos.inscrito("Editar inscrito", nombre, TorneoQuery.bonito(i.club()))
                .ifPresent(r -> act(() -> {
                    query.torneo().editarInscrito(evento, i.id(), r[0], r[1]);
                    return "Inscrito corregido.";
                })));
        menu.add("Mover a otra división", () -> {
            var opciones = otras(v.division());
            dialogos.elegirDivision("Mover a " + nombre + " a otra división", opciones).ifPresent(destino -> act(() -> {
                query.torneo().moverInscrito(evento, i.id(), destino);
                abiertas.add(destino);
                return nombre + " pasó a " + titulo(opciones, destino) + ".";
            }));
        }).setDisable(v.division().bloqueada());
        menu.separator();
        menu.add("Dar de baja", () -> {
            if (dialogos.confirmar("Dar de baja", nombre + " sale de " + v.titulo()
                    + ". Queda marcado como baja en la bitácora; no se borra.", "Dar de baja")) {
                act(() -> {
                    query.torneo().darDeBaja(evento, i.id());
                    return nombre + " dado de baja.";
                });
            }
        });
        var club = Ui.support(TorneoQuery.bonito(i.club()));
        var linea = new HBox(12, Ui.avatar(nombre), Ui.body(nombre), club, Ui.grow(), menu);
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.setPadding(new Insets(0, 0, 0, 56));
        linea.setMinHeight(44);
        linea.getStyleClass().add("division-inscrito");
        linea.setCursor(Cursor.DEFAULT);
        return linea;
    }

    private void unir(VistaDivision v) {
        var opciones = otras(v.division());
        dialogos.elegirDivision("Unir " + v.titulo() + " con otra división", opciones).ifPresent(destino -> {
            var a = titulo(opciones, destino);
            if (dialogos.confirmar("Unir divisiones", "Los inscritos de " + v.titulo() + " pasan a " + a + " y "
                    + v.titulo() + " desaparece.", "Unir")) {
                act(() -> {
                    query.torneo().unirDivisiones(evento, destino, v.division().id());
                    abiertas.remove(v.division().id());
                    return v.titulo() + " se unió a " + a + ".";
                });
            }
        });
    }

    /** Las demás divisiones sin bloquear del evento (los destinos posibles). */
    private List<Division> otras(Division d) {
        return query.torneo().divisiones(evento).stream().filter(o -> o.id() != d.id() && !o.bloqueada()).toList();
    }

    private static String titulo(List<Division> opciones, long id) {
        return opciones.stream().filter(o -> o.id() == id).findFirst().map(TorneoQuery::titulo).orElse("otra división");
    }

    private void nuevaDivision() {
        dialogos.division().ifPresent(r -> act(() -> {
            long id = query.torneo().crearDivision(evento, r[0], r[1], r[2]);
            var d = query.torneo().divisiones(evento).stream().filter(x -> x.id() == id).findFirst();
            return "División creada: " + d.map(TorneoQuery::titulo).orElse("") + ".";
        }));
    }

    private void alternar(long id) {
        if (!abiertas.remove(id)) {
            abiertas.add(id);
        }
        draw();
    }

    private static Label estado(VistaDivision v) {
        return switch (v.estado()) {
            case SIN_SORTEAR -> Ui.chip("Sin sortear", "neutral", null);
            case SORTEADA -> Ui.chip("Sorteada", "pending", null);
            case BLOQUEADA -> Ui.chip("Bloqueada", "neutral", null);
            case EN_CURSO -> Ui.chip("En curso", "pending", null);
            case CON_CAMPEON -> Ui.chip(v.femenil() ? "Campeona sin combates" : "Campeón sin combates", "success",
                    "trophy");
        };
    }

    /** Verdadero si {@code n} está en un renglón de inscrito expandido (no en la línea de la división). */
    private static boolean enInscrito(Node n, Node box) {
        for (var x = n; x != null && x != box; x = x.getParent()) {
            if (x.getStyleClass().contains("division-inscrito")) {
                return true;
            }
        }
        return false;
    }

    private static boolean esMenu(Node n) {
        for (var x = n; x != null; x = x.getParent()) {
            if (x instanceof ActionMenu) {
                return true;
            }
        }
        return false;
    }

    private static Node icono(String nombre, String clase) {
        var i = Icons.icon(nombre, 18);
        if (clase != null) {
            i.getStyleClass().add(clase);
        }
        return i;
    }

    private void act(Supplier<String> cambio) {
        try {
            status.setText(cambio.get());
        } catch (RuntimeException ex) {
            status.setText(ConcentradoScreen.mensaje(ex));
        }
        draw();
    }

    // ---- DSK-084: descargas de la llave y del avance (PDF o Excel, según la extensión que elija la mesa) ----

    /** La llave de una división para exportar: un renglón por combate, con nombres y resultado explícito. */
    static ReporteLlave llaveDe(String evento, String fecha, VistaDivision v, CombateService.LlaveVista lv) {
        return new ReporteLlave(evento, v.titulo(), fecha, v.inscritos().size(), renglones(v, lv), campeonDe(v, lv));
    }

    /** El avance de una división: los mismos renglones que la llave, con su campeón o «En curso». */
    static ReporteAvance avanceDe(String evento, String fecha, VistaDivision v, CombateService.LlaveVista lv) {
        return new ReporteAvance(evento, v.titulo(), fecha, renglones(v, lv), campeonDe(v, lv));
    }

    /** Una división en el avance del evento: la ronda en la que va, el campeón y los totales de sus combates. */
    static ReporteAvance.Division divisionDe(VistaDivision v, CombateService.LlaveVista lv) {
        int jugados = 0;
        int enVivo = 0;
        int papel = 0;
        int wo = 0;
        int dwo = 0;
        for (var x : lv.combates()) {
            var r = x.combate().resultado();
            if (r == null) {
                continue;
            }
            switch (r.metodo()) {
                case WO -> wo++;
                case DWO -> dwo++;
                default -> {
                    jugados++;
                    if (x.papel()) {
                        papel++;
                    } else {
                        enVivo++;
                    }
                }
            }
        }
        return new ReporteAvance.Division(v.titulo(), rondaDe(lv), campeonDe(v, lv), jugados, enVivo, papel, wo, dwo);
    }

    /** Un renglón por combate: ronda, posición, nombres y el resultado tal como se lee en la llave. */
    private static List<ReporteLlave.Renglon> renglones(VistaDivision v, CombateService.LlaveVista lv) {
        return lv.combates().stream().map(x -> new ReporteLlave.Renglon(x.combate().id().ronda(),
                x.combate().id().posicion(), nombre(x.combate().roja(), v), nombre(x.combate().azul(), v),
                resultadoTexto(x))).toList();
    }

    /** «Gana Roja · WP 3:2», «Sin ganador · DWO», «Por pelear», «Por definir» o «Descanso», como en la llave. */
    static String resultadoTexto(CombateService.Vista x) {
        var c = x.combate();
        var r = c.resultado();
        if (r == null) {
            return switch (c.estado()) {
                case DESCANSO -> "Descanso";
                case PENDIENTE, VACIO -> "Por definir";
                default -> "Por pelear";
            };
        }
        String quien = switch (r.ganador()) {
            case ROJA -> "Gana Roja";
            case AZUL -> "Gana Azul";
            default -> "Sin ganador";
        };
        return quien + " · " + LlaveScreen.detalle(r) + (x.papel() ? " · Papel" : "");
    }

    private static String nombre(Long id, VistaDivision v) {
        if (id == null) {
            return "Por definir";
        }
        return v.inscritos().stream().filter(i -> i.id() == id).map(Inscrito::nombre).findFirst()
                .orElse("Por definir");
    }

    private static String campeonDe(VistaDivision v, CombateService.LlaveVista lv) {
        return lv.campeon().map(id -> nombre(id, v)).orElse(null);
    }

    /**
     * La ronda en la que va la división: la primera con un combate sin decidir; si todo está decidido, la última
     * (la final). Sin combates, «Sin empezar». El tamaño sale de la ronda más alta: la llave tiene 2^rondas.
     */
    static String rondaDe(CombateService.LlaveVista lv) {
        if (lv.combates().isEmpty()) {
            return "Sin empezar";
        }
        int ultima = lv.combates().stream().mapToInt(x -> x.combate().id().ronda()).max().orElse(1);
        int tamano = 1 << ultima;
        int ronda = lv.combates().stream()
                .filter(x -> x.combate().estado() == Avance.Estado.LISTO
                        || x.combate().estado() == Avance.Estado.PENDIENTE)
                .mapToInt(x -> x.combate().id().ronda()).min().orElse(ultima);
        return new Ronda(tamano >> (ronda - 1)).nombre();
    }

    /** Guarda la llave o el avance de una división; PDF o Excel según la extensión que elija la mesa. */
    private void descargar(VistaDivision v, boolean llave) {
        var servicio = query.combates().orElse(null);
        if (servicio == null) {
            status.setText("Sin servicio de combates: no hay nada que descargar.");
            return;
        }
        var lv = servicio.llave(evento, v.division().id());
        var evento = query.nombreEvento(this.evento);
        var fecha = query.fechaEvento(this.evento);
        var nombre = (llave ? "Llave " : "Avance ") + v.titulo();
        dialogos.guardar(ventana(), nombre + ".pdf").ifPresent(p -> act(() -> {
            byte[] bytes;
            boolean excel = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx");
            var reloj = java.time.Clock.systemDefaultZone();
            if (llave) {
                var l = llaveDe(evento, fecha, v, lv);
                bytes = excel ? l.xlsx() : l.pdf(reloj);
            } else {
                var a = avanceDe(evento, fecha, v, lv);
                bytes = excel ? a.xlsx() : a.pdf(reloj);
            }
            escribir(p, bytes);
            return nombre + " guardada en " + p.getFileName() + ".";
        }));
    }

    /** El avance del evento: una fila por división, con su ronda, su campeón y los totales. */
    private void descargarEvento() {
        var servicio = query.combates().orElse(null);
        if (servicio == null) {
            status.setText("Sin servicio de combates: no hay nada que descargar.");
            return;
        }
        var nombre = query.nombreEvento(evento);
        var fecha = query.fechaEvento(evento);
        var filas = query.divisiones(evento).stream()
                .map(v -> divisionDe(v, servicio.llave(evento, v.division().id()))).toList();
        var reporte = new ReporteAvance.Evento(nombre, fecha, filas);
        dialogos.guardar(ventana(), "Avance del evento " + nombre + ".pdf").ifPresent(p -> act(() -> {
            boolean excel = p.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".xlsx");
            escribir(p, excel ? reporte.xlsx() : reporte.pdf(java.time.Clock.systemDefaultZone()));
            return "Avance del evento guardado en " + p.getFileName() + ".";
        }));
    }

    private void escribir(Path p, byte[] bytes) {
        try {
            java.nio.file.Files.write(p, bytes);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private javafx.stage.Window ventana() {
        return body.getScene() == null ? null : body.getScene().getWindow();
    }
}
