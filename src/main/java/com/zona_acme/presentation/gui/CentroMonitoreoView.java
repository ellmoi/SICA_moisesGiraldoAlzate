package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Centro de monitoreo operativo construido estrictamente sobre los servicios reales de SICA.
 * Presenta indicadores, alertas, gráficos nativos, actividad reciente y actualización discreta
 * en segundo plano sin bloquear el hilo de JavaFX.
 */
final class CentroMonitoreoView {
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-monitoreo-refresh");
        t.setDaemon(true);
        return t;
    });

    record DatosMonitoreo(
            List<Visita> visitas,
            List<Visita> dentro,
            List<Incidente> incidentes,
            List<Persona> personas,
            LocalDateTime corte) {}

    private final Supplier<DatosMonitoreo> proveedorDatos;
    private final Consumer<Persona> onAbrirExpediente;
    private final Runnable onAbrirEmergencias;
    private final Runnable onAbrirCalendario;
    private final VBox contenedorDinamico = new VBox(16);
    private final Label lblSync = new Label();
    private final Button btnActualizar = new Button("Actualizar ahora");
    private final CheckBox chkAuto = new CheckBox("Actualización discreta (15 s)");
    private final Timeline temporizador;
    private final VBox raiz;
    private volatile boolean refrescando = false;

    CentroMonitoreoView(
            DatosMonitoreo inicial,
            Supplier<DatosMonitoreo> proveedorDatos,
            Consumer<Persona> onAbrirExpediente,
            Runnable onAbrirEmergencias,
            Runnable onAbrirCalendario) {
        this.proveedorDatos = proveedorDatos;
        this.onAbrirExpediente = onAbrirExpediente;
        this.onAbrirEmergencias = onAbrirEmergencias;
        this.onAbrirCalendario = onAbrirCalendario;

        this.temporizador = new Timeline(new KeyFrame(Duration.seconds(15), e -> refrescarAsync()));
        this.temporizador.setCycleCount(Timeline.INDEFINITE);

        this.raiz = construirShell();
        renderizar(Objects.requireNonNull(inicial));
    }

    Node nodo() {
        return raiz;
    }

    void detener() {
        temporizador.stop();
    }

    private VBox construirShell() {
        HBox barra = new HBox(10);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("entity-detail-card");

        Node icono = IconosSica.crearInsignia(
                IconosSica.Tipo.SEGURIDAD, 40, "rgba(21, 128, 61, 0.14)", "#15803D");
        Label titulo = new Label("Centro de Monitoreo Operativo");
        titulo.getStyleClass().add("section-title");
        lblSync.getStyleClass().add("panel-subtitle");
        VBox textos = new VBox(2, titulo, lblSync);
        HBox.setHgrow(textos, Priority.ALWAYS);

        chkAuto.setSelected(false);
        chkAuto.selectedProperty().addListener((obs, a, activo) -> {
            if (activo && proveedorDatos != null) {
                temporizador.play();
            } else {
                temporizador.stop();
            }
        });

        btnActualizar.getStyleClass().add("quick-action-button");
        btnActualizar.setGraphic(IconosSica.crear(IconosSica.Tipo.RELOJ, 14, "#2563EB"));
        btnActualizar.setDisable(proveedorDatos == null);
        btnActualizar.setOnAction(e -> refrescarAsync());

        barra.getChildren().addAll(icono, textos, chkAuto, btnActualizar);
        if (onAbrirEmergencias != null) {
            Button btnEmerg = new Button("Emergencias");
            btnEmerg.getStyleClass().addAll("quick-action-button", "action-reject");
            btnEmerg.setGraphic(IconosSica.crear(IconosSica.Tipo.INCIDENTE, 14, "#DC2626"));
            btnEmerg.setOnAction(e -> onAbrirEmergencias.run());
            barra.getChildren().add(btnEmerg);
        }
        if (onAbrirCalendario != null) {
            Button btnCal = new Button("Calendario");
            btnCal.getStyleClass().add("quick-action-button");
            btnCal.setGraphic(IconosSica.crear(IconosSica.Tipo.RELOJ, 14, "#2563EB"));
            btnCal.setOnAction(e -> onAbrirCalendario.run());
            barra.getChildren().add(btnCal);
        }

        ScrollPane scroll = new ScrollPane(contenedorDinamico);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox box = new VBox(14, barra, scroll);
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private void refrescarAsync() {
        if (proveedorDatos == null || refrescando) {
            return;
        }
        refrescando = true;
        btnActualizar.setDisable(true);
        CompletableFuture.supplyAsync(proveedorDatos, EJECUTOR)
                .whenComplete((datos, error) -> Platform.runLater(() -> {
                    refrescando = false;
                    btnActualizar.setDisable(false);
                    if (error == null && datos != null) {
                        renderizar(datos);
                    } else {
                        lblSync.setText("Actualización temporalmente no disponible · Reintento manual habilitado");
                    }
                }));
    }

    private void renderizar(DatosMonitoreo datos) {
        LocalDate hoy = datos.corte().toLocalDate();
        long ocupacionDistinta = datos.dentro().stream()
                .map(v -> v.persona().id())
                .distinct().count();
        long entradasHoy = datos.visitas().stream()
                .filter(v -> v.fechaEntrada() != null && v.fechaEntrada().toLocalDate().equals(hoy))
                .count();
        long salidasHoy = datos.visitas().stream()
                .filter(v -> v.fechaSalida() != null && v.fechaSalida().toLocalDate().equals(hoy)
                        && v.estado() == Visita.EstadoVisita.FUERA)
                .count();
        long aprobadas = datos.visitas().stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.APROBADO)
                .count();
        long pendientes = datos.visitas().stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION
                        || v.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                .count();
        LocalDateTime hace48h = datos.corte().minusHours(48);
        long incidentes48h = datos.incidentes().stream()
                .filter(i -> !i.fecha().isBefore(hace48h))
                .count();
        long restringidas = datos.personas().stream()
                .filter(p -> p.estadoAcceso() == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO)
                .count();
        long cierresAuto = datos.visitas().stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA)
                .count();

        lblSync.setText("Conectado a MySQL · Última sincronización: " + datos.corte().format(HORA));

        // 1. Tira de KPIs
        HBox kpis = new HBox(12,
                crearKpi("Ocupación registrada", Long.toString(ocupacionDistinta), "Personas distintas dentro", "status-success", IconosSica.Tipo.PERSONA),
                crearKpi("Entradas hoy", Long.toString(entradasHoy), "Ingresos del día", "status-info", IconosSica.Tipo.ENTRADA),
                crearKpi("Salidas hoy", Long.toString(salidasHoy), "Egresos registrados", "status-neutral", IconosSica.Tipo.SALIDA),
                crearKpi("Visitas aprobadas", Long.toString(aprobadas), "Listas para portería", "status-info", IconosSica.Tipo.EXITO),
                crearKpi("Solicitudes pendientes", Long.toString(pendientes), "Por decisión de anfitrión", "status-warning", IconosSica.Tipo.RELOJ),
                crearKpi("Incidentes (48 h)", Long.toString(incidentes48h), "Novedades recientes", incidentes48h > 0 ? "status-danger" : "status-neutral", IconosSica.Tipo.INCIDENTE));
        kpis.setMaxHeight(Region.USE_PREF_SIZE);

        // 2. Alertas operativas reales
        VBox panelAlertas = construirPanelAlertas(ocupacionDistinta, pendientes, incidentes48h, restringidas, cierresAuto);

        // 3. Gráficos reales sobre MySQL
        HBox graficos = PanelEstadisticasSica.crearFilaAnaliticaCompleta(datos.visitas());

        // 4. Actividad reciente (últimos 10 movimientos reales)
        VBox actividadReciente = construirActividadReciente(datos.visitas());

        contenedorDinamico.getChildren().setAll(kpis, panelAlertas, graficos, actividadReciente);
    }

    private VBox crearKpi(String titulo, String valor, String nota, String estiloChip, IconosSica.Tipo icono) {
        String color = switch (estiloChip) {
            case "status-success" -> "#15803D";
            case "status-danger" -> "#DC2626";
            case "status-warning" -> "#D97706";
            case "status-info" -> "#2563EB";
            default -> "#64748B";
        };
        HBox top = new HBox(8, IconosSica.crear(icono, 16, color), new Label(titulo));
        top.setAlignment(Pos.CENTER_LEFT);
        ((Label) top.getChildren().get(1)).getStyleClass().add("entity-kv-label");

        Label v = new Label(valor);
        v.setStyle("-fx-font-size: 24px; -fx-font-weight: bold;");
        v.getStyleClass().add("entity-hero-title");

        Label n = new Label(nota);
        n.getStyleClass().add("panel-subtitle");
        n.setWrapText(true);

        VBox card = new VBox(6, top, v, n);
        card.getStyleClass().add("entity-detail-card");
        card.setPadding(new Insets(12, 14, 12, 14));
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private VBox construirPanelAlertas(
            long ocupacion, long pendientes, long incidentes48h, long restringidas, long cierresAuto) {
        FlowPane alertas = new FlowPane(10, 8);
        alertas.setAlignment(Pos.CENTER_LEFT);
        if (pendientes > 0) {
            alertas.getChildren().add(crearAlerta(
                    IconosSica.Tipo.RELOJ, pendientes + " solicitudes pendientes de aprobación", "status-warning"));
        }
        if (incidentes48h > 0) {
            alertas.getChildren().add(crearAlerta(
                    IconosSica.Tipo.INCIDENTE, incidentes48h + " incidentes registrados en las últimas 48 h", "status-danger"));
        }
        if (restringidas > 0) {
            alertas.getChildren().add(crearAlerta(
                    IconosSica.Tipo.ERROR, restringidas + " personas con prohibición de ingreso vigente", "status-danger"));
        }
        if (cierresAuto > 0) {
            alertas.getChildren().add(crearAlerta(
                    IconosSica.Tipo.SEGURIDAD, cierresAuto + " salidas regularizadas por sistema en el historial", "status-info"));
        }
        if (alertas.getChildren().isEmpty()) {
            alertas.getChildren().add(crearAlerta(
                    IconosSica.Tipo.EXITO, "Operación estable · " + ocupacion + " personas registradas dentro", "status-success"));
        }

        Label titulo = new Label("Alertas y seguimiento operativo");
        titulo.getStyleClass().add("section-title");
        VBox box = new VBox(10, titulo, alertas);
        box.getStyleClass().add("entity-detail-card");
        return box;
    }

    private Label crearAlerta(IconosSica.Tipo icono, String texto, String estilo) {
        String color = switch (estilo) {
            case "status-danger" -> "#DC2626";
            case "status-warning" -> "#B45309";
            case "status-success" -> "#15803D";
            default -> "#1D4ED8";
        };
        Label chip = new Label(texto, IconosSica.crear(icono, 14, color));
        chip.setGraphicTextGap(6);
        chip.getStyleClass().addAll("status-chip", estilo);
        return chip;
    }

    private VBox construirActividadReciente(List<Visita> visitas) {
        Label titulo = new Label("Actividad reciente registrada");
        titulo.getStyleClass().add("section-title");
        Label sub = new Label("Últimos movimientos efectivos persistidos en MySQL.");
        sub.getStyleClass().add("panel-subtitle");

        VBox lista = new VBox(8);
        List<Visita> recientes = visitas.stream()
                .sorted(Comparator.comparing(CentroMonitoreoView::fechaRelevante).reversed())
                .limit(8)
                .toList();

        if (recientes.isEmpty()) {
            Label vacio = new Label("No hay movimientos registrados para mostrar.");
            vacio.getStyleClass().add("empty-state");
            lista.getChildren().add(vacio);
        } else {
            for (Visita v : recientes) {
                Node foto = AvataresSica.crearMiniaturaTabla(v.persona());
                Label nombre = new Label(v.persona().nombre());
                nombre.getStyleClass().add("table-person-name");
                String emp = v.persona().empresa() == null ? "Visitante independiente" : v.persona().empresa().nombre();
                Label meta = new Label(v.persona().documentoIdentidad() + " · " + emp
                        + " · " + fechaRelevante(v).format(FECHA_HORA));
                meta.getStyleClass().add("table-person-sub");
                VBox textos = new VBox(2, nombre, meta);
                HBox.setHgrow(textos, Priority.ALWAYS);

                Label estado = new Label(v.estado().nombreEnCatalogo());
                estado.getStyleClass().addAll("status-chip",
                        v.estado() == Visita.EstadoVisita.DENTRO ? "status-success"
                                : v.estado() == Visita.EstadoVisita.APROBADO ? "status-info"
                                : v.estado() == Visita.EstadoVisita.RECHAZADO ? "status-danger"
                                : v.estado() == Visita.EstadoVisita.FUERA ? "status-neutral"
                                : "status-warning");

                HBox fila = new HBox(12, foto, textos, estado);
                fila.setAlignment(Pos.CENTER_LEFT);
                fila.getStyleClass().add("timeline-item");
                if (onAbrirExpediente != null) {
                    Button btn = new Button("Expediente");
                    btn.getStyleClass().add("quick-action-button");
                    btn.setOnAction(e -> onAbrirExpediente.accept(v.persona()));
                    fila.getChildren().add(btn);
                }
                lista.getChildren().add(fila);
            }
        }
        VBox panel = new VBox(10, new VBox(2, titulo, sub), lista);
        panel.getStyleClass().add("entity-detail-card");
        return panel;
    }

    private static LocalDateTime fechaRelevante(Visita v) {
        if (v.fechaSalida() != null) {
            return v.fechaSalida();
        }
        if (v.fechaEntrada() != null) {
            return v.fechaEntrada();
        }
        return v.fechaVisitaProgramada();
    }
}
