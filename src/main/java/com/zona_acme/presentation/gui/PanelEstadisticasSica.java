package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Graficos analiticos nativos de JavaFX calculados estrictamente a partir de registros
 * reales persistidos en MySQL (sin cifras estaticas ni datos inventados).
 */
final class PanelEstadisticasSica {
    private static final DateTimeFormatter MES_FMT =
            DateTimeFormatter.ofPattern("MMM yy", Locale.forLanguageTag("es-CO"));

    private PanelEstadisticasSica() {}

    static VBox crearActividadMensual(List<Visita> visitas) {
        YearMonth actual = YearMonth.now();
        Map<YearMonth, Long> conteos = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            conteos.put(actual.minusMonths(i), 0L);
        }
        for (Visita v : visitas) {
            YearMonth ym = YearMonth.from(v.fechaVisitaProgramada());
            if (conteos.containsKey(ym)) {
                conteos.merge(ym, 1L, Long::sum);
            }
        }
        BarChart<String, Number> chart = crearBarChartVertical("Visitas");
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName("Visitas");
        conteos.forEach((mes, total) -> serie.getData().add(new XYChart.Data<>(mes.format(MES_FMT), total)));
        chart.getData().add(serie);
        chart.setLegendVisible(false);
        return envolverPanel("Actividad mensual (6 meses)", "Visitas registradas por mes según fecha programada", chart);
    }

    static VBox crearHorariosPico(List<Visita> visitas) {
        String[] franjas = {"06–09h", "09–12h", "12–15h", "15–18h", "18–22h"};
        long[] conteos = new long[franjas.length];
        for (Visita v : visitas) {
            if (v.fechaEntrada() == null) {
                continue;
            }
            int h = v.fechaEntrada().getHour();
            if (h >= 6 && h < 9) conteos[0]++;
            else if (h >= 9 && h < 12) conteos[1]++;
            else if (h >= 12 && h < 15) conteos[2]++;
            else if (h >= 15 && h < 18) conteos[3]++;
            else if (h >= 18 && h < 22) conteos[4]++;
        }
        BarChart<String, Number> chart = crearBarChartVertical("Entradas");
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.setName("Entradas");
        for (int i = 0; i < franjas.length; i++) {
            serie.getData().add(new XYChart.Data<>(franjas[i], conteos[i]));
        }
        chart.getData().add(serie);
        chart.setLegendVisible(false);
        return envolverPanel("Horarios de mayor movimiento", "Distribución real de entradas por franja horaria", chart);
    }

    static VBox crearDistribucionTipo(List<Visita> visitas) {
        long trabajadores = visitas.stream()
                .filter(v -> v.persona().tipoPersona() == Persona.TipoPersona.TRABAJADOR).count();
        long invitados = visitas.size() - trabajadores;
        BarChart<String, Number> chart = crearBarChartVertical("Visitas");
        XYChart.Series<String, Number> serie = new XYChart.Series<>();
        serie.getData().add(new XYChart.Data<>("Trabajadores", trabajadores));
        serie.getData().add(new XYChart.Data<>("Invitados", invitados));
        chart.getData().add(serie);
        chart.setLegendVisible(false);
        return envolverPanel("Trabajadores vs. Invitados",
                "Trabajadores: " + trabajadores + " · Invitados: " + invitados, chart);
    }

    static HBox crearFilaAnaliticaCompleta(List<Visita> visitas) {
        VBox mensual = crearActividadMensual(visitas);
        VBox horarios = crearHorariosPico(visitas);
        VBox tipos = crearDistribucionTipo(visitas);
        HBox.setHgrow(mensual, Priority.ALWAYS);
        HBox.setHgrow(horarios, Priority.ALWAYS);
        HBox.setHgrow(tipos, Priority.ALWAYS);
        return new HBox(14, mensual, horarios, tipos);
    }

    private static BarChart<String, Number> crearBarChartVertical(String etiqueta) {
        CategoryAxis ejeX = new CategoryAxis();
        NumberAxis ejeY = new NumberAxis();
        ejeY.setMinorTickVisible(false);
        ejeY.setForceZeroInRange(true);
        BarChart<String, Number> chart = new BarChart<>(ejeX, ejeY);
        chart.setAnimated(false);
        chart.setCategoryGap(14);
        chart.setPrefHeight(215);
        chart.setMinWidth(0);
        chart.getStyleClass().add("movement-chart");
        return chart;
    }

    private static VBox envolverPanel(String titulo, String subtitulo, BarChart<String, Number> chart) {
        Label t = new Label(titulo);
        t.getStyleClass().add("section-title");
        Label s = new Label(subtitulo);
        s.getStyleClass().add("panel-subtitle");
        s.setWrapText(true);
        VBox panel = new VBox(8, t, s, chart);
        panel.getStyleClass().add("data-panel");
        panel.setMaxWidth(Double.MAX_VALUE);
        return panel;
    }
}
