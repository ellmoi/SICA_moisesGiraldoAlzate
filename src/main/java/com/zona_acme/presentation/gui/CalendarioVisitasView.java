package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Calendario empresarial de visitas construido sobre las visitas reales autorizadas en MySQL.
 * Permite navegar por meses y fechas, diferenciar estados mediante icono + texto + color,
 * inspeccionar la ficha individual de cada visita y regresar en un clic a la vista tabular.
 */
final class CalendarioVisitasView {
    private static final Locale ES_CO = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter MES_ANIO = DateTimeFormatter.ofPattern("MMMM yyyy", ES_CO);
    private static final DateTimeFormatter FECHA_LARGA = DateTimeFormatter.ofPattern("EEEE dd 'de' MMMM 'de' yyyy", ES_CO);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIAS = {"Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"};

    private final Map<LocalDate, List<Visita>> porFecha;
    private final CredencialQrService qrService;
    private final Consumer<Persona> onAbrirExpediente;
    private final Consumer<Visita> onVerPase;
    private final Runnable onAbrirTabla;

    private YearMonth mesActual;
    private LocalDate fechaSeleccionada;

    private final Label lblMes = new Label();
    private final GridPane rejillaMes = new GridPane();
    private final Label lblFechaPanel = new Label();
    private final Label lblConteoPanel = new Label();
    private final VBox listaVisitasDia = new VBox(8);
    private final StackPane slotFichaVisita = new StackPane();
    private final VBox raiz;

    CalendarioVisitasView(
            List<Visita> visitas,
            CredencialQrService qrService,
            Consumer<Persona> onAbrirExpediente,
            Consumer<Visita> onVerPase,
            Runnable onAbrirTabla) {
        Objects.requireNonNull(visitas, "El listado de visitas es obligatorio.");
        this.qrService = qrService;
        this.onAbrirExpediente = onAbrirExpediente;
        this.onVerPase = onVerPase;
        this.onAbrirTabla = onAbrirTabla;
        this.porFecha = visitas.stream()
                .collect(Collectors.groupingBy(v -> v.fechaVisitaProgramada().toLocalDate()));

        LocalDate hoy = LocalDate.now();
        this.fechaSeleccionada = hoy;
        this.mesActual = YearMonth.from(hoy);
        this.raiz = construirVista();
        renderizarMes();
        renderizarDia(fechaSeleccionada);
    }

    Node nodo() {
        return raiz;
    }

    void seleccionarFecha(LocalDate fecha) {
        if (fecha == null) {
            return;
        }
        this.fechaSeleccionada = fecha;
        this.mesActual = YearMonth.from(fecha);
        renderizarMes();
        renderizarDia(fecha);
    }

    private VBox construirVista() {
        // Barra superior de navegación del calendario
        HBox barra = new HBox(10);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("entity-detail-card");

        Button btnAnt = new Button("← Mes anterior");
        btnAnt.getStyleClass().add("quick-action-button");
        btnAnt.setOnAction(e -> {
            mesActual = mesActual.minusMonths(1);
            renderizarMes();
        });

        Button btnHoy = new Button("Hoy");
        btnHoy.getStyleClass().add("quick-action-button");
        btnHoy.setOnAction(e -> seleccionarFecha(LocalDate.now()));

        Button btnSig = new Button("Mes siguiente →");
        btnSig.getStyleClass().add("quick-action-button");
        btnSig.setOnAction(e -> {
            mesActual = mesActual.plusMonths(1);
            renderizarMes();
        });

        lblMes.getStyleClass().add("entity-hero-title");
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);

        barra.getChildren().addAll(
                IconosSica.crearInsignia(IconosSica.Tipo.RELOJ, 38, "rgba(37, 99, 235, 0.14)", "#2563EB"),
                lblMes, esp, btnAnt, btnHoy, btnSig);
        if (onAbrirTabla != null) {
            Button btnTabla = new Button("Ver tabla completa");
            btnTabla.getStyleClass().add("login-submit");
            btnTabla.setStyle("-fx-font-size: 12px; -fx-padding: 7 14;");
            btnTabla.setOnAction(e -> onAbrirTabla.run());
            barra.getChildren().add(btnTabla);
        }

        // Rejilla mensual izquierda
        rejillaMes.setHgap(6);
        rejillaMes.setVgap(6);
        for (int c = 0; c < 7; c++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(100.0 / 7.0);
            rejillaMes.getColumnConstraints().add(col);
        }
        VBox panelCalendario = new VBox(10, crearLeyendaEstados(), rejillaMes);
        panelCalendario.getStyleClass().add("entity-detail-card");
        HBox.setHgrow(panelCalendario, Priority.ALWAYS);

        // Panel lateral derecho: agenda del día seleccionado
        lblFechaPanel.getStyleClass().add("section-title");
        lblFechaPanel.setWrapText(true);
        lblConteoPanel.getStyleClass().add("panel-subtitle");

        ScrollPane scrollDia = new ScrollPane(listaVisitasDia);
        scrollDia.setFitToWidth(true);
        scrollDia.setPrefViewportHeight(320);
        scrollDia.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scrollDia, Priority.ALWAYS);

        VBox panelDia = new VBox(10, new VBox(2, lblFechaPanel, lblConteoPanel), scrollDia);
        panelDia.getStyleClass().add("entity-detail-card");
        panelDia.setPrefWidth(390);
        panelDia.setMinWidth(320);

        HBox cuerpo = new HBox(16, panelCalendario, panelDia);
        VBox.setVgrow(cuerpo, Priority.ALWAYS);

        VBox interior = new VBox(14, barra, cuerpo, slotFichaVisita);
        ScrollPane scrollGeneral = new ScrollPane(interior);
        scrollGeneral.setFitToWidth(true);
        scrollGeneral.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scrollGeneral, Priority.ALWAYS);
        VBox contenedor = new VBox(scrollGeneral);
        VBox.setVgrow(contenedor, Priority.ALWAYS);
        return contenedor;
    }

    private HBox crearLeyendaEstados() {
        HBox ley = new HBox(10,
                crearChipLeyenda("✓ Aprobada", "status-info"),
                crearChipLeyenda("● Dentro", "status-success"),
                crearChipLeyenda("… Pendiente", "status-warning"),
                crearChipLeyenda("■ Finalizada", "status-neutral"),
                crearChipLeyenda("✕ Rechazada", "status-danger"));
        ley.setAlignment(Pos.CENTER_LEFT);
        return ley;
    }

    private Label crearChipLeyenda(String texto, String clase) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("status-chip", clase);
        l.setStyle("-fx-font-size: 11px; -fx-padding: 2 8;");
        return l;
    }

    private void renderizarMes() {
        String nombreMes = mesActual.format(MES_ANIO);
        lblMes.setText(nombreMes.substring(0, 1).toUpperCase(ES_CO) + nombreMes.substring(1));

        rejillaMes.getChildren().clear();
        for (int i = 0; i < 7; i++) {
            Label h = new Label(DIAS[i]);
            h.getStyleClass().add("entity-kv-label");
            h.setMaxWidth(Double.MAX_VALUE);
            h.setAlignment(Pos.CENTER);
            rejillaMes.add(h, i, 0);
        }

        LocalDate primero = mesActual.atDay(1);
        int desplazamiento = primero.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
        int diasMes = mesActual.lengthOfMonth();
        LocalDate hoy = LocalDate.now();

        int fila = 1;
        int col = desplazamiento;
        for (int dia = 1; dia <= diasMes; dia++) {
            LocalDate fecha = mesActual.atDay(dia);
            List<Visita> delDia = porFecha.getOrDefault(fecha, List.of());
            VBox celda = crearCeldaDia(fecha, delDia, fecha.equals(hoy), fecha.equals(fechaSeleccionada));
            rejillaMes.add(celda, col, fila);
            col++;
            if (col == 7) {
                col = 0;
                fila++;
            }
        }
    }

    private VBox crearCeldaDia(LocalDate fecha, List<Visita> delDia, boolean esHoy, boolean seleccionada) {
        Label num = new Label(Integer.toString(fecha.getDayOfMonth()));
        num.getStyleClass().add("calendar-day-num");
        if (esHoy) {
            num.getStyleClass().add("calendar-day-today");
        }

        HBox top = new HBox(num);
        top.setAlignment(Pos.CENTER_LEFT);
        if (!delDia.isEmpty()) {
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Label total = new Label(Integer.toString(delDia.size()));
            total.getStyleClass().add("calendar-day-count");
            top.getChildren().addAll(sp, total);
        }

        VBox badges = new VBox(3);
        if (!delDia.isEmpty()) {
            long aprobadas = contarEstado(delDia, Visita.EstadoVisita.APROBADO);
            long dentro = contarEstado(delDia, Visita.EstadoVisita.DENTRO);
            long pendientes = contarEstado(delDia, Visita.EstadoVisita.PENDIENTE_APROBACION)
                    + contarEstado(delDia, Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO);
            long finalizadas = contarEstado(delDia, Visita.EstadoVisita.FUERA)
                    + contarEstado(delDia, Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA);
            long rechazadas = contarEstado(delDia, Visita.EstadoVisita.RECHAZADO);

            if (dentro > 0) badges.getChildren().add(miniPill("● " + dentro + " dentro", "status-success"));
            if (aprobadas > 0 && badges.getChildren().size() < 2) badges.getChildren().add(miniPill("✓ " + aprobadas + " aprob.", "status-info"));
            if (pendientes > 0 && badges.getChildren().size() < 2) badges.getChildren().add(miniPill("… " + pendientes + " pend.", "status-warning"));
            if (finalizadas > 0 && badges.getChildren().size() < 2) {
                badges.getChildren().add(miniPill("■ " + finalizadas + " fin.", "status-neutral"));
            }
            if (rechazadas > 0 && badges.getChildren().size() < 2) {
                badges.getChildren().add(miniPill("✕ " + rechazadas + " rech.", "status-danger"));
            }
        }

        VBox celda = new VBox(5, top, badges);
        celda.setMinHeight(74);
        celda.setPrefHeight(78);
        celda.getStyleClass().add("calendar-day-cell");
        if (seleccionada) {
            celda.getStyleClass().add("calendar-day-selected");
        }
        celda.setOnMouseClicked(e -> {
            fechaSeleccionada = fecha;
            renderizarMes();
            renderizarDia(fecha);
        });
        return celda;
    }

    private Label miniPill(String texto, String clase) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("status-chip", clase);
        l.setStyle("-fx-font-size: 10px; -fx-padding: 1 6;");
        l.setMaxWidth(Double.MAX_VALUE);
        return l;
    }

    private void renderizarDia(LocalDate fecha) {
        String tituloFecha = fecha.format(FECHA_LARGA);
        lblFechaPanel.setText(tituloFecha.substring(0, 1).toUpperCase(ES_CO) + tituloFecha.substring(1));

        List<Visita> delDia = porFecha.getOrDefault(fecha, List.of()).stream()
                .sorted(Comparator.comparing(Visita::fechaVisitaProgramada))
                .toList();
        lblConteoPanel.setText(delDia.size() == 1
                ? "1 visita autorizada en esta fecha"
                : delDia.size() + " visitas autorizadas en esta fecha");

        listaVisitasDia.getChildren().clear();
        slotFichaVisita.getChildren().clear();

        if (delDia.isEmpty()) {
            Label vacio = new Label("No existen visitas registradas para esta fecha.");
            vacio.getStyleClass().add("empty-state");
            vacio.setWrapText(true);
            listaVisitasDia.getChildren().add(vacio);
            return;
        }

        for (Visita v : delDia) {
            Node foto = AvataresSica.crearMiniaturaTabla(v.persona());
            Label nombre = new Label(v.persona().nombre());
            nombre.getStyleClass().add("table-person-name");
            String emp = v.persona().empresa() == null ? "Independiente" : v.persona().empresa().nombre();
            Label sub = new Label(v.fechaVisitaProgramada().format(HORA) + " · " + emp);
            sub.getStyleClass().add("table-person-sub");
            VBox textos = new VBox(2, nombre, sub);
            HBox.setHgrow(textos, Priority.ALWAYS);

            Label estado = new Label(v.estado().nombreEnCatalogo());
            estado.getStyleClass().addAll("status-chip",
                    v.estado() == Visita.EstadoVisita.DENTRO ? "status-success"
                            : v.estado() == Visita.EstadoVisita.APROBADO ? "status-info"
                            : v.estado() == Visita.EstadoVisita.RECHAZADO ? "status-danger"
                            : v.estado() == Visita.EstadoVisita.FUERA ? "status-neutral"
                            : "status-warning");
            estado.setStyle("-fx-font-size: 10.5px;");

            HBox item = new HBox(10, foto, textos, estado);
            item.setAlignment(Pos.CENTER_LEFT);
            item.getStyleClass().add("timeline-item");
            item.setOnMouseClicked(e -> mostrarFicha(v));
            listaVisitasDia.getChildren().add(item);
        }
        mostrarFicha(delDia.getFirst());
    }

    private void mostrarFicha(Visita v) {
        slotFichaVisita.getChildren().setAll(FichasDetalleSica.fichaVisita(
                v,
                qrService,
                onAbrirExpediente == null ? null : () -> onAbrirExpediente.accept(v.persona()),
                onVerPase == null ? null : () -> onVerPase.accept(v)));
    }

    private static long contarEstado(List<Visita> lista, Visita.EstadoVisita estado) {
        return lista.stream().filter(v -> v.estado() == estado).count();
    }
}
