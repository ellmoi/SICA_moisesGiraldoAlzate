package com.zona_acme.presentation.gui;

import com.zona_acme.application.ExpedienteDigitalService.Permanencia;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Visita;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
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
import javafx.scene.layout.VBox;

/**
 * Calendario de asistencia y movimientos individuales para expedientes de personas.
 * Utiliza exclusivamente permanencias y visitas reales persistidas; nunca etiqueta días sin
 * movimientos como ausencias laborales ni presenta permanencia registrada como horas trabajadas.
 */
final class CalendarioAsistenciaView {
    private static final Locale ES_CO = Locale.forLanguageTag("es-CO");
    private static final DateTimeFormatter MES_FMT = DateTimeFormatter.ofPattern("MMMM yyyy", ES_CO);
    private static final DateTimeFormatter DIA_FMT = DateTimeFormatter.ofPattern("EEEE dd 'de' MMMM 'de' yyyy", ES_CO);
    private static final DateTimeFormatter HORA_FMT = DateTimeFormatter.ofPattern("HH:mm");
    private static final String[] DIAS = {"Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"};

    private final Map<LocalDate, List<Permanencia>> permanenciasPorFecha;
    private final Map<LocalDate, List<Incidente>> incidentesPorFecha;
    private YearMonth mesActual;
    private LocalDate diaSeleccionado;

    private final Label lblMes = new Label();
    private final HBox resumenPeriodo = new HBox(10);
    private final GridPane rejilla = new GridPane();
    private final VBox panelDia = new VBox(10);
    private final VBox raiz;

    CalendarioAsistenciaView(List<Permanencia> permanencias, List<Incidente> incidentes) {
        Objects.requireNonNull(permanencias, "Las permanencias son obligatorias.");
        this.permanenciasPorFecha = permanencias.stream()
                .collect(Collectors.groupingBy(p -> p.entrada().toLocalDate()));
        this.incidentesPorFecha = (incidentes == null ? List.<Incidente>of() : incidentes).stream()
                .collect(Collectors.groupingBy(i -> i.fecha().toLocalDate()));

        LocalDate inicial = permanencias.stream()
                .map(p -> p.entrada().toLocalDate())
                .max(Comparator.naturalOrder())
                .orElse(LocalDate.now());
        this.diaSeleccionado = inicial;
        this.mesActual = YearMonth.from(inicial);
        this.raiz = construirVista();
        renderizarMes();
        renderizarDia(diaSeleccionado);
    }

    Node nodo() {
        return raiz;
    }

    private VBox construirVista() {
        Button btnAnt = new Button("← Mes anterior");
        btnAnt.getStyleClass().add("quick-action-button");
        btnAnt.setOnAction(e -> {
            mesActual = mesActual.minusMonths(1);
            renderizarMes();
        });
        Button btnHoy = new Button("Periodo actual");
        btnHoy.getStyleClass().add("quick-action-button");
        btnHoy.setOnAction(e -> {
            LocalDate hoy = LocalDate.now();
            mesActual = YearMonth.from(hoy);
            diaSeleccionado = hoy;
            renderizarMes();
            renderizarDia(hoy);
        });
        Button btnSig = new Button("Mes siguiente →");
        btnSig.getStyleClass().add("quick-action-button");
        btnSig.setOnAction(e -> {
            mesActual = mesActual.plusMonths(1);
            renderizarMes();
        });

        lblMes.getStyleClass().add("section-title");
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);
        HBox barra = new HBox(10, lblMes, esp, btnAnt, btnHoy, btnSig);
        barra.setAlignment(Pos.CENTER_LEFT);

        HBox leyenda = new HBox(8,
                chip("■ Finalizado", "status-success"),
                chip("● Abierto", "status-info"),
                chip("◆ Múltiples", "status-info"),
                chip("! Regularizado", "status-warning"),
                chip("○ Sin movimientos registrados", "status-neutral"));
        leyenda.setAlignment(Pos.CENTER_LEFT);

        rejilla.setHgap(6);
        rejilla.setVgap(6);
        for (int c = 0; c < 7; c++) {
            ColumnConstraints col = new ColumnConstraints();
            col.setPercentWidth(100.0 / 7.0);
            rejilla.getColumnConstraints().add(col);
        }

        VBox izq = new VBox(10, barra, leyenda, rejilla);
        izq.getStyleClass().add("entity-detail-card");
        HBox.setHgrow(izq, Priority.ALWAYS);

        panelDia.getStyleClass().add("entity-detail-card");
        panelDia.setPrefWidth(360);
        panelDia.setMinWidth(300);

        HBox cuerpo = new HBox(14, izq, panelDia);
        VBox interior = new VBox(12, resumenPeriodo, cuerpo);
        ScrollPane scroll = new ScrollPane(interior);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox box = new VBox(scroll);
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private void renderizarMes() {
        String nombre = mesActual.format(MES_FMT);
        lblMes.setText(nombre.substring(0, 1).toUpperCase(ES_CO) + nombre.substring(1));

        // Resumen del periodo mensual (indicadores estrictamente verificables)
        List<Permanencia> delMes = permanenciasPorFecha.entrySet().stream()
                .filter(e -> YearMonth.from(e.getKey()).equals(mesActual))
                .flatMap(e -> e.getValue().stream())
                .toList();
        long diasConMov = permanenciasPorFecha.keySet().stream()
                .filter(d -> YearMonth.from(d).equals(mesActual)).count();
        long salidas = delMes.stream().filter(p -> p.salidaRegistrada().isPresent()).count();
        long abiertos = delMes.stream().filter(p -> p.estado() == Visita.EstadoVisita.DENTRO).count();
        Duration totalCalculable = delMes.stream()
                .flatMap(p -> p.duracionRegistrada().stream())
                .reduce(Duration.ZERO, Duration::plus);

        resumenPeriodo.getChildren().setAll(
                kpi("Días con movimientos", Long.toString(diasConMov)),
                kpi("Entradas del mes", Integer.toString(delMes.size())),
                kpi("Salidas registradas", Long.toString(salidas)),
                kpi("Movimientos abiertos", Long.toString(abiertos)),
                kpi("Permanencia calculable", formatearDuracion(totalCalculable)));

        rejilla.getChildren().clear();
        for (int i = 0; i < 7; i++) {
            Label h = new Label(DIAS[i]);
            h.getStyleClass().add("entity-kv-label");
            h.setMaxWidth(Double.MAX_VALUE);
            h.setAlignment(Pos.CENTER);
            rejilla.add(h, i, 0);
        }

        LocalDate primero = mesActual.atDay(1);
        int offset = primero.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
        int totalDias = mesActual.lengthOfMonth();
        LocalDate hoy = LocalDate.now();
        int fila = 1;
        int col = offset;
        for (int d = 1; d <= totalDias; d++) {
            LocalDate fecha = mesActual.atDay(d);
            List<Permanencia> lista = permanenciasPorFecha.getOrDefault(fecha, List.of());
            rejilla.add(crearCeldaDia(fecha, lista, fecha.equals(hoy), fecha.equals(diaSeleccionado)), col, fila);
            col++;
            if (col == 7) {
                col = 0;
                fila++;
            }
        }
    }

    private VBox crearCeldaDia(LocalDate fecha, List<Permanencia> lista, boolean esHoy, boolean sel) {
        Label num = new Label(Integer.toString(fecha.getDayOfMonth()));
        num.getStyleClass().add("calendar-day-num");
        if (esHoy) {
            num.getStyleClass().add("calendar-day-today");
        }
        VBox celda = new VBox(4, num);
        celda.setMinHeight(58);
        celda.setPrefHeight(62);
        celda.getStyleClass().add("calendar-day-cell");
        if (sel) {
            celda.getStyleClass().add("calendar-day-selected");
        }
        if (!lista.isEmpty()) {
            boolean abierto = lista.stream().anyMatch(p -> p.estado() == Visita.EstadoVisita.DENTRO);
            boolean reg = lista.stream().anyMatch(p -> p.cierreAutomatico().isPresent());
            String texto = abierto ? "● Abierto"
                    : lista.size() > 1 ? "◆ " + lista.size() + " mov."
                    : reg ? "! Regul." : "■ Fin.";
            String estilo = abierto ? "status-info"
                    : reg ? "status-warning" : "status-success";
            Label b = chip(texto, estilo);
            b.setStyle("-fx-font-size: 10px; -fx-padding: 1 5;");
            celda.getChildren().add(b);
        }
        celda.setOnMouseClicked(e -> {
            diaSeleccionado = fecha;
            renderizarMes();
            renderizarDia(fecha);
        });
        return celda;
    }

    private void renderizarDia(LocalDate fecha) {
        String tit = fecha.format(DIA_FMT);
        Label lTit = new Label(tit.substring(0, 1).toUpperCase(ES_CO) + tit.substring(1));
        lTit.getStyleClass().add("section-title");
        lTit.setWrapText(true);

        List<Permanencia> delDia = permanenciasPorFecha.getOrDefault(fecha, List.of());
        List<Incidente> incsDia = incidentesPorFecha.getOrDefault(fecha, List.of());

        panelDia.getChildren().setAll(lTit);
        if (delDia.isEmpty()) {
            Label vacio = new Label(
                    "Sin movimientos registrados en esta fecha. La ausencia de registros no implica automáticamente una ausencia laboral.");
            vacio.setWrapText(true);
            vacio.getStyleClass().add("empty-state");
            panelDia.getChildren().add(vacio);
            return;
        }

        LocalDateTime primeraEntrada = delDia.stream()
                .map(Permanencia::entrada).min(Comparator.naturalOrder()).orElse(null);
        LocalDateTime ultimaSalida = delDia.stream()
                .flatMap(p -> p.salidaRegistrada().stream())
                .max(Comparator.naturalOrder()).orElse(null);

        Label resumen = new Label(
                "Primera entrada: " + (primeraEntrada == null ? "—" : primeraEntrada.format(HORA_FMT))
                        + "  ·  Última salida física: " + (ultimaSalida == null ? "Sin registro" : ultimaSalida.format(HORA_FMT)));
        resumen.getStyleClass().add("panel-subtitle");
        resumen.setWrapText(true);
        panelDia.getChildren().add(resumen);

        for (Permanencia p : delDia) {
            String descSalida = p.salidaRegistrada().map(s -> "Salida " + s.format(HORA_FMT))
                    .or(() -> p.cierreAutomatico().map(c -> "Cierre sistema " + c.format(HORA_FMT)))
                    .orElse("Ingreso abierto");
            String dur = p.duracionRegistrada().map(d -> " · Permanencia: " + formatearDuracion(d)).orElse("");
            Label item = new Label("Visita #" + p.visitaId() + " · Entrada " + p.entrada().format(HORA_FMT)
                    + " → " + descSalida + dur);
            item.setWrapText(true);
            item.getStyleClass().add("incident-description-box");
            item.setMaxWidth(Double.MAX_VALUE);
            panelDia.getChildren().add(item);
        }

        if (!incsDia.isEmpty()) {
            Label lInc = new Label("Incidentes autorizados (" + incsDia.size() + ")");
            lInc.getStyleClass().add("entity-kv-label");
            panelDia.getChildren().add(lInc);
            for (Incidente i : incsDia) {
                Label item = new Label("Incidente #" + i.id() + " · " + i.descripcion());
                item.setWrapText(true);
                item.getStyleClass().add("incident-description-box");
                panelDia.getChildren().add(item);
            }
        }
    }

    private static VBox kpi(String k, String v) {
        Label lk = new Label(k);
        lk.getStyleClass().add("entity-kv-label");
        Label lv = new Label(v);
        lv.getStyleClass().add("entity-hero-title");
        lv.setStyle("-fx-font-size: 18px;");
        VBox b = new VBox(2, lk, lv);
        b.getStyleClass().add("entity-detail-card");
        b.setPadding(new Insets(8, 12, 8, 12));
        HBox.setHgrow(b, Priority.ALWAYS);
        return b;
    }

    private static Label chip(String t, String estilo) {
        Label l = new Label(t);
        l.getStyleClass().addAll("status-chip", estilo);
        l.setStyle("-fx-font-size: 11px; -fx-padding: 2 7;");
        return l;
    }

    private static String formatearDuracion(Duration d) {
        if (d == null || d.isZero() || d.isNegative()) {
            return "0 min";
        }
        long h = d.toHours();
        long m = d.toMinutesPart();
        return h > 0 ? h + " h " + m + " min" : m + " min";
    }
}
