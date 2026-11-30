package com.zona_acme.presentation.gui;

import com.zona_acme.application.AlertasAccesoService;
import com.zona_acme.application.AlertasAccesoService.AlertaPermanencia;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Centro de Alertas de Seguridad conectado a {@link AlertasAccesoService} y servicios reales de SICA.
 * Consolida permanencias prolongadas, incidentes recientes, solicitudes pendientes y personas
 * con restricción, con filtros por tipo, prioridad y texto/empresa, y enlace al expediente.
 */
final class CentroAlertasView {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-centro-alertas");
        t.setDaemon(true);
        return t;
    });

    enum Prioridad { ALTA, MEDIA, INFORMATIVA }

    record AlertaVisual(
            String id,
            String tipo,
            Prioridad prioridad,
            String titulo,
            String explicacion,
            LocalDateTime fecha,
            String empresa,
            Persona personaRelacionada) {}

    private final Usuario actor;
    private final AlertasAccesoService alertasService;
    private final Map<Integer, Visita> visitasPorId;
    private final List<Visita> pendientes;
    private final List<Incidente> incidentesRecientes;
    private final List<Persona> restringidas;
    private final Consumer<Persona> onAbrirExpediente;

    private final ComboBox<String> selectorUmbral = new ComboBox<>();
    private final ComboBox<String> filtroTipo = new ComboBox<>();
    private final ComboBox<String> filtroPrioridad = new ComboBox<>();
    private final TextField filtroTexto = new TextField();
    private final HBox barraKpis = new HBox(12);
    private final VBox listaAlertas = new VBox(10);
    private final Label lblConteo = new Label();
    private final VBox raiz;
    private List<AlertaVisual> todasAlertas = List.of();

    CentroAlertasView(
            Usuario actor,
            AlertasAccesoService alertasService,
            List<AlertaPermanencia> permanenciasIniciales,
            List<Visita> todasVisitas,
            List<Incidente> incidentes,
            List<Persona> personas,
            Consumer<Persona> onAbrirExpediente) {
        this.actor = Objects.requireNonNull(actor);
        this.alertasService = alertasService;
        this.onAbrirExpediente = onAbrirExpediente;
        this.visitasPorId = todasVisitas.stream()
                .collect(Collectors.toMap(Visita::id, v -> v, (a, b) -> a));
        this.pendientes = todasVisitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION
                        || v.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                .toList();
        LocalDateTime hace48h = LocalDateTime.now().minusHours(48);
        this.incidentesRecientes = incidentes.stream()
                .filter(i -> !i.fecha().isBefore(hace48h))
                .toList();
        this.restringidas = personas.stream()
                .filter(p -> p.estadoAcceso() == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO)
                .toList();

        this.raiz = construirVista();
        reconstruirLista(permanenciasIniciales);
    }

    Node nodo() {
        return raiz;
    }

    private VBox construirVista() {
        HBox cabecera = new HBox(12);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().add("entity-detail-card");
        Node ic = IconosSica.crearInsignia(
                IconosSica.Tipo.NOTIFICACION, 40, "rgba(220, 38, 38, 0.14)", "#DC2626");
        Label tit = new Label("Centro de Alertas de Seguridad");
        tit.getStyleClass().add("section-title");
        Label sub = new Label(
                "Seguimiento consolidado de permanencias prolongadas, incidentes recientes, pendientes y restricciones.");
        sub.getStyleClass().add("panel-subtitle");
        VBox tx = new VBox(2, tit, sub);
        HBox.setHgrow(tx, Priority.ALWAYS);

        selectorUmbral.getItems().addAll("Umbral: 2 horas", "Umbral: 4 horas", "Umbral: 8 horas", "Umbral: 12 horas");
        selectorUmbral.setValue("Umbral: 2 horas");
        selectorUmbral.setDisable(alertasService == null);
        selectorUmbral.valueProperty().addListener((obs, a, b) -> recalcularUmbralAsync());
        cabecera.getChildren().addAll(ic, tx, selectorUmbral);

        barraKpis.setMaxHeight(Region.USE_PREF_SIZE);

        // Filtros
        filtroTexto.getStyleClass().add("login-input");
        filtroTexto.setPromptText("Buscar por persona, empresa o detalle…");
        filtroTexto.setPrefWidth(250);
        filtroTexto.textProperty().addListener((obs, a, b) -> renderizarFiltradas());

        filtroTipo.getItems().addAll(
                "Todos los tipos", "Permanencia prolongada", "Incidente reciente",
                "Solicitud pendiente", "Acceso restringido");
        filtroTipo.setValue("Todos los tipos");
        filtroTipo.valueProperty().addListener((obs, a, b) -> renderizarFiltradas());

        filtroPrioridad.getItems().addAll("Todas las prioridades", "ALTA", "MEDIA", "INFORMATIVA");
        filtroPrioridad.setValue("Todas las prioridades");
        filtroPrioridad.valueProperty().addListener((obs, a, b) -> renderizarFiltradas());

        Button limpiar = new Button("Limpiar");
        limpiar.getStyleClass().add("quick-action-button");
        limpiar.setOnAction(e -> {
            filtroTexto.clear();
            filtroTipo.setValue("Todos los tipos");
            filtroPrioridad.setValue("Todas las prioridades");
        });

        lblConteo.getStyleClass().add("table-counter");
        HBox barraFiltros = new HBox(10, filtroTexto, filtroTipo, filtroPrioridad, limpiar, new Region(), lblConteo);
        HBox.setHgrow(barraFiltros.getChildren().get(4), Priority.ALWAYS);
        barraFiltros.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scroll = new ScrollPane(listaAlertas);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox box = new VBox(14, cabecera, barraKpis, barraFiltros, scroll);
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private void recalcularUmbralAsync() {
        if (alertasService == null) {
            return;
        }
        String sel = selectorUmbral.getValue();
        long horas = sel != null && sel.contains("12") ? 12
                : sel != null && sel.contains("8") ? 8
                : sel != null && sel.contains("4") ? 4 : 2;
        CompletableFuture.supplyAsync(
                () -> alertasService.consultarPermanenciasProlongadas(actor, Duration.ofHours(horas)), EJECUTOR)
                .whenComplete((lista, err) -> Platform.runLater(() -> {
                    if (err == null && lista != null) {
                        reconstruirLista(lista);
                    }
                }));
    }

    private void reconstruirLista(List<AlertaPermanencia> permanencias) {
        List<AlertaVisual> items = new ArrayList<>();
        if (permanencias != null) {
            for (AlertaPermanencia a : permanencias) {
                Visita v = visitasPorId.get(a.visitaId());
                Persona p = v == null ? null : v.persona();
                String emp = p != null && p.empresa() != null ? p.empresa().nombre() : "Sin empresa";
                long h = a.permanenciaRegistrada().toHours();
                long m = a.permanenciaRegistrada().toMinutesPart();
                items.add(new AlertaVisual(
                        a.clave(),
                        "Permanencia prolongada",
                        Prioridad.ALTA,
                        (p == null ? "Visita #" + a.visitaId() : p.nombre()) + " · " + h + " h " + m + " min dentro",
                        "Ingreso abierto desde " + a.entradaRegistrada().format(FECHA_HORA)
                                + " (Visita #" + a.visitaId() + "). Verificar si la salida sigue pendiente.",
                        a.entradaRegistrada(), emp, p));
            }
        }
        for (Incidente i : incidentesRecientes) {
            Persona p = i.visita().persona();
            String emp = p.empresa() == null ? "Sin empresa" : p.empresa().nombre();
            items.add(new AlertaVisual(
                    "INC:" + i.id(),
                    "Incidente reciente",
                    Prioridad.ALTA,
                    "Incidente #" + i.id() + " · " + p.nombre(),
                    i.descripcion(),
                    i.fecha(), emp, p));
        }
        for (Visita v : pendientes) {
            Persona p = v.persona();
            String emp = p.empresa() == null ? "Sin empresa" : p.empresa().nombre();
            items.add(new AlertaVisual(
                    "PEND:" + v.id(),
                    "Solicitud pendiente",
                    Prioridad.MEDIA,
                    v.estado().nombreEnCatalogo() + " · " + p.nombre(),
                    "Visita #" + v.id() + " programada para " + v.fechaVisitaProgramada().format(FECHA_HORA) + ".",
                    v.fechaVisitaProgramada(), emp, p));
        }
        for (Persona p : restringidas) {
            String emp = p.empresa() == null ? "Sin empresa" : p.empresa().nombre();
            items.add(new AlertaVisual(
                    "REST:" + p.id(),
                    "Acceso restringido",
                    Prioridad.INFORMATIVA,
                    "Prohibición vigente · " + p.nombre() + " (" + p.documentoIdentidad() + ")",
                    "Persona registrada con estado 'Con Prohibicion de Ingreso'.",
                    LocalDateTime.now(), emp, p));
        }

        items.sort(Comparator.comparing(AlertaVisual::prioridad)
                .thenComparing(AlertaVisual::fecha, Comparator.reverseOrder()));
        this.todasAlertas = List.copyOf(items);

        long altas = items.stream().filter(a -> a.prioridad() == Prioridad.ALTA).count();
        barraKpis.getChildren().setAll(
                kpi("Alertas prioritarias", Long.toString(altas), "status-danger"),
                kpi("Permanencias prolongadas", Integer.toString(permanencias == null ? 0 : permanencias.size()), "status-warning"),
                kpi("Solicitudes pendientes", Integer.toString(pendientes.size()), "status-warning"),
                kpi("Incidentes (48 h)", Integer.toString(incidentesRecientes.size()), "status-danger"),
                kpi("Personas restringidas", Integer.toString(restringidas.size()), "status-neutral"));
        renderizarFiltradas();
    }

    private void renderizarFiltradas() {
        String q = filtroTexto.getText() == null ? "" : filtroTexto.getText().trim().toLowerCase(Locale.ROOT);
        String tipo = filtroTipo.getValue();
        String prio = filtroPrioridad.getValue();

        List<AlertaVisual> visibles = todasAlertas.stream()
                .filter(a -> "Todos los tipos".equals(tipo) || a.tipo().equals(tipo))
                .filter(a -> "Todas las prioridades".equals(prio) || a.prioridad().name().equals(prio))
                .filter(a -> q.isEmpty()
                        || a.titulo().toLowerCase(Locale.ROOT).contains(q)
                        || a.explicacion().toLowerCase(Locale.ROOT).contains(q)
                        || a.empresa().toLowerCase(Locale.ROOT).contains(q))
                .limit(60)
                .toList();

        lblConteo.setText("Mostrando " + visibles.size() + " de " + todasAlertas.size() + " alertas");
        listaAlertas.getChildren().clear();

        if (visibles.isEmpty()) {
            Label vacio = new Label("No hay alertas que coincidan con los filtros seleccionados.");
            vacio.getStyleClass().add("empty-state");
            listaAlertas.getChildren().add(vacio);
            return;
        }
        for (AlertaVisual a : visibles) {
            String chipEstilo = switch (a.prioridad()) {
                case ALTA -> "status-danger";
                case MEDIA -> "status-warning";
                case INFORMATIVA -> "status-info";
            };
            String colorIcono = a.prioridad() == Prioridad.ALTA ? "#DC2626"
                    : a.prioridad() == Prioridad.MEDIA ? "#D97706" : "#2563EB";
            IconosSica.Tipo icTipo = switch (a.tipo()) {
                case "Permanencia prolongada" -> IconosSica.Tipo.RELOJ;
                case "Incidente reciente" -> IconosSica.Tipo.INCIDENTE;
                case "Acceso restringido" -> IconosSica.Tipo.ERROR;
                default -> IconosSica.Tipo.NOTIFICACION;
            };

            Node badge = IconosSica.crearInsignia(icTipo, 38, "rgba(37,99,235,0.10)", colorIcono);
            Label tit = new Label(a.titulo());
            tit.getStyleClass().add("table-person-name");
            Label exp = new Label(a.explicacion());
            exp.getStyleClass().add("panel-subtitle");
            exp.setWrapText(true);
            Label meta = new Label(a.tipo() + " · " + a.empresa() + " · " + a.fecha().format(FECHA_HORA));
            meta.getStyleClass().add("table-person-sub");
            VBox textos = new VBox(3, tit, exp, meta);
            HBox.setHgrow(textos, Priority.ALWAYS);

            Label prioChip = new Label(a.prioridad().name());
            prioChip.getStyleClass().addAll("status-chip", chipEstilo);

            HBox fila = new HBox(12, badge, textos, prioChip);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("timeline-item");
            if (a.personaRelacionada() != null && onAbrirExpediente != null) {
                Button btn = new Button("Expediente");
                btn.getStyleClass().add("quick-action-button");
                btn.setOnAction(e -> onAbrirExpediente.accept(a.personaRelacionada()));
                fila.getChildren().add(btn);
            }
            listaAlertas.getChildren().add(fila);
        }
    }

    private VBox kpi(String titulo, String valor, String estilo) {
        Label l = new Label(titulo);
        l.getStyleClass().add("entity-kv-label");
        Label v = new Label(valor);
        v.getStyleClass().add("entity-hero-title");
        v.setStyle("-fx-font-size: 22px;");
        Label b = new Label("Tiempo real");
        b.getStyleClass().addAll("status-chip", estilo);
        VBox c = new VBox(5, l, v, b);
        c.getStyleClass().add("entity-detail-card");
        c.setPadding(new Insets(10, 12, 10, 12));
        HBox.setHgrow(c, Priority.ALWAYS);
        return c;
    }
}
