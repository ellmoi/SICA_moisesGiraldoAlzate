package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Visita;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import javafx.geometry.Pos;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.StrokeLineCap;
import javafx.scene.shape.StrokeLineJoin;
import javafx.scene.text.Font;
import javafx.scene.text.TextAlignment;

/**
 * Gráficos vectoriales minimalistas en JavaFX Canvas nativo (estilo Linear / Shadcn UI).
 * Representa exclusivamente series calculadas desde los registros reales de MySQL,
 * con escalas enteras limpias, curvas suaves Bezier, rellenos degradados sutiles y soporte claro/oscuro.
 */
final class GraficosSica {
    private static final DateTimeFormatter DIA_CORTO =
            DateTimeFormatter.ofPattern("d MMM", Locale.of("es", "CO"));

    private GraficosSica() {}

    /**
     * Sparkline compacto (curva suave + relleno degradado) para tarjetas KPI ejecutivas.
     */
    static Pane crearSparkline(double[] valores, String colorHex, boolean temaOscuro) {
        double[] serie = (valores == null || valores.length < 2)
                ? new double[] {0, 0, 0, 0, 0, 0, 0} : valores;
        Color linea = Color.web(colorHex);

        Canvas canvas = new Canvas(200, 42);
        Pane contenedor = new Pane(canvas);
        contenedor.setMinHeight(42);
        contenedor.setPrefHeight(42);
        contenedor.setMaxHeight(42);
        canvas.widthProperty().bind(contenedor.widthProperty());

        Runnable dibujar = () -> {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w < 20 || h < 10) {
                return;
            }
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.clearRect(0, 0, w, h);

            double max = 0;
            for (double v : serie) {
                if (v > max) {
                    max = v;
                }
            }
            double techo = max <= 0 ? 1.0 : max * 1.15;
            double padX = 4;
            double padTop = 6;
            double padBot = 6;
            double usableW = w - padX * 2;
            double usableH = h - padTop - padBot;

            double[] xs = new double[serie.length];
            double[] ys = new double[serie.length];
            for (int i = 0; i < serie.length; i++) {
                xs[i] = padX + (usableW * i) / (serie.length - 1);
                double norm = max <= 0 ? 0.12 : (serie[i] / techo);
                ys[i] = padTop + usableH * (1.0 - norm);
            }

            // Relleno degradado suave bajo la curva
            gc.beginPath();
            gc.moveTo(xs[0], h - padBot);
            gc.lineTo(xs[0], ys[0]);
            trazarCurvaSuave(gc, xs, ys);
            gc.lineTo(xs[xs.length - 1], h - padBot);
            gc.closePath();
            gc.setFill(new LinearGradient(
                    0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                    new Stop(0, Color.color(linea.getRed(), linea.getGreen(), linea.getBlue(), temaOscuro ? 0.24 : 0.16)),
                    new Stop(1, Color.color(linea.getRed(), linea.getGreen(), linea.getBlue(), 0.0))));
            gc.fill();

            // Línea principal crisp
            gc.beginPath();
            gc.moveTo(xs[0], ys[0]);
            trazarCurvaSuave(gc, xs, ys);
            gc.setStroke(linea);
            gc.setLineWidth(1.8);
            gc.setLineCap(StrokeLineCap.ROUND);
            gc.setLineJoin(StrokeLineJoin.ROUND);
            gc.stroke();

            // Punto terminal sutil
            double lastX = xs[xs.length - 1];
            double lastY = ys[ys.length - 1];
            gc.setFill(temaOscuro ? Color.web("#161922") : Color.WHITE);
            gc.fillOval(lastX - 3.5, lastY - 3.5, 7, 7);
            gc.setFill(linea);
            gc.fillOval(lastX - 2.3, lastY - 2.3, 4.6, 4.6);
        };

        canvas.widthProperty().addListener((o, a, b) -> dibujar.run());
        dibujar.run();
        return contenedor;
    }

    /**
     * Gráfico de área suavizada de Entradas y Salidas reales (últimos N días) estilo Shadcn/Linear.
     */
    static VBox crearAreaEntradasSalidas(
            List<Visita> visitas,
            int dias,
            String titulo,
            String subtitulo,
            boolean temaOscuro) {
        int n = Math.max(7, dias);
        LocalDate hoy = LocalDate.now();
        LocalDate inicio = hoy.minusDays(n - 1L);
        double[] entradas = new double[n];
        double[] salidas = new double[n];
        String[] etiquetas = new String[n];
        for (int i = 0; i < n; i++) {
            etiquetas[i] = inicio.plusDays(i).format(DIA_CORTO);
        }
        if (visitas != null) {
            for (Visita v : visitas) {
                if (v.fechaEntrada() != null) {
                    LocalDate f = v.fechaEntrada().toLocalDate();
                    if (!f.isBefore(inicio) && !f.isAfter(hoy)) {
                        int idx = (int) java.time.temporal.ChronoUnit.DAYS.between(inicio, f);
                        entradas[idx]++;
                    }
                }
                if (v.fechaSalida() != null && v.estado() == Visita.EstadoVisita.FUERA) {
                    LocalDate f = v.fechaSalida().toLocalDate();
                    if (!f.isBefore(inicio) && !f.isAfter(hoy)) {
                        int idx = (int) java.time.temporal.ChronoUnit.DAYS.between(inicio, f);
                        salidas[idx]++;
                    }
                }
            }
        }

        // Cabecera con leyenda discreta
        Label lblTit = new Label(titulo);
        lblTit.getStyleClass().add("card-title-clean");
        Label lblSub = new Label(subtitulo);
        lblSub.getStyleClass().add("card-subtitle-clean");
        VBox titBox = new VBox(2, lblTit, lblSub);
        HBox.setHgrow(titBox, Priority.ALWAYS);

        HBox leyenda = new HBox(14,
                itemLeyenda("Entradas", "#2563EB"),
                itemLeyenda("Salidas", "#10B981"));
        leyenda.setAlignment(Pos.CENTER_RIGHT);

        HBox cab = new HBox(12, titBox, leyenda);
        cab.setAlignment(Pos.CENTER_LEFT);

        Canvas canvas = new Canvas(680, 195);
        Pane lienzo = new Pane(canvas);
        lienzo.setMinHeight(195);
        lienzo.setPrefHeight(195);
        canvas.widthProperty().bind(lienzo.widthProperty());
        canvas.heightProperty().bind(lienzo.heightProperty());

        Color colorGrid = temaOscuro ? Color.web("#232837") : Color.web("#EEF2F6");
        Color colorTexto = temaOscuro ? Color.web("#8E9AAF") : Color.web("#64748B");
        Color colorEnt = Color.web("#2563EB");
        Color colorSal = Color.web("#10B981");

        Runnable dibujar = () -> {
            double w = canvas.getWidth();
            double h = canvas.getHeight();
            if (w < 80 || h < 60) {
                return;
            }
            GraphicsContext gc = canvas.getGraphicsContext2D();
            gc.clearRect(0, 0, w, h);

            double maxVal = 0;
            for (int i = 0; i < n; i++) {
                maxVal = Math.max(maxVal, Math.max(entradas[i], salidas[i]));
            }
            int pasosY = 4;
            int pasoEntero = Math.max(1, (int) Math.ceil(maxVal / pasosY));
            int techo = pasoEntero * pasosY;

            double padLeft = 36;
            double padRight = 14;
            double padTop = 14;
            double padBottom = 26;
            double plotW = w - padLeft - padRight;
            double plotH = h - padTop - padBottom;

            gc.setFont(Font.font("Segoe UI", 11));
            // Rejilla horizontal + etiquetas Y enteras
            for (int i = 0; i <= pasosY; i++) {
                int valorTick = i * pasoEntero;
                double y = padTop + plotH - (plotH * i / pasosY);
                gc.setStroke(colorGrid);
                gc.setLineWidth(1.0);
                gc.strokeLine(padLeft, y, w - padRight, y);

                gc.setFill(colorTexto);
                gc.setTextAlign(TextAlignment.RIGHT);
                gc.fillText(Integer.toString(valorTick), padLeft - 8, y + 4);
            }

            double[] xs = new double[n];
            double[] ysEnt = new double[n];
            double[] ysSal = new double[n];
            for (int i = 0; i < n; i++) {
                xs[i] = padLeft + (plotW * i) / (n - 1);
                ysEnt[i] = padTop + plotH * (1.0 - (entradas[i] / techo));
                ysSal[i] = padTop + plotH * (1.0 - (salidas[i] / techo));
            }

            // Área + curva Salidas (fondo)
            dibujarSerieArea(gc, xs, ysSal, padTop + plotH, colorSal, temaOscuro ? 0.16 : 0.11, 1.8);
            // Área + curva Entradas (frente)
            dibujarSerieArea(gc, xs, ysEnt, padTop + plotH, colorEnt, temaOscuro ? 0.24 : 0.16, 2.2);

            // Etiquetas X espaciadas limpiamente
            gc.setFill(colorTexto);
            gc.setTextAlign(TextAlignment.CENTER);
            int salto = n <= 8 ? 1 : (n <= 15 ? 2 : 4);
            for (int i = 0; i < n; i += salto) {
                gc.fillText(etiquetas[i], xs[i], h - 6);
            }
            if ((n - 1) % salto != 0) {
                gc.fillText(etiquetas[n - 1], xs[n - 1], h - 6);
            }
        };

        canvas.widthProperty().addListener((o, a, b) -> dibujar.run());
        canvas.heightProperty().addListener((o, a, b) -> dibujar.run());
        dibujar.run();

        VBox tarjeta = new VBox(12, cab, lienzo);
        tarjeta.getStyleClass().add("surface-card");
        return tarjeta;
    }

    /** Calcula la serie diaria real de visitas/movimientos de los últimos 7 días para sparklines. */
    static double[] serieUltimos7Dias(List<Visita> visitas, java.util.function.Predicate<Visita> filtro) {
        double[] res = new double[7];
        if (visitas == null) {
            return res;
        }
        LocalDate hoy = LocalDate.now();
        LocalDate inicio = hoy.minusDays(6);
        for (Visita v : visitas) {
            if (filtro != null && !filtro.test(v)) {
                continue;
            }
            LocalDate ref = v.fechaEntrada() != null
                    ? v.fechaEntrada().toLocalDate()
                    : v.fechaVisitaProgramada().toLocalDate();
            if (!ref.isBefore(inicio) && !ref.isAfter(hoy)) {
                int idx = (int) java.time.temporal.ChronoUnit.DAYS.between(inicio, ref);
                res[idx]++;
            }
        }
        return res;
    }

    private static void dibujarSerieArea(
            GraphicsContext gc,
            double[] xs,
            double[] ys,
            double baseY,
            Color color,
            double opacidadTop,
            double grosor) {
        gc.beginPath();
        gc.moveTo(xs[0], baseY);
        gc.lineTo(xs[0], ys[0]);
        trazarCurvaSuave(gc, xs, ys);
        gc.lineTo(xs[xs.length - 1], baseY);
        gc.closePath();
        gc.setFill(new LinearGradient(
                0, 0, 0, 1, true, CycleMethod.NO_CYCLE,
                new Stop(0, Color.color(color.getRed(), color.getGreen(), color.getBlue(), opacidadTop)),
                new Stop(1, Color.color(color.getRed(), color.getGreen(), color.getBlue(), 0.0))));
        gc.fill();

        gc.beginPath();
        gc.moveTo(xs[0], ys[0]);
        trazarCurvaSuave(gc, xs, ys);
        gc.setStroke(color);
        gc.setLineWidth(grosor);
        gc.setLineCap(StrokeLineCap.ROUND);
        gc.setLineJoin(StrokeLineJoin.ROUND);
        gc.stroke();
    }

    private static void trazarCurvaSuave(GraphicsContext gc, double[] xs, double[] ys) {
        for (int i = 0; i < xs.length - 1; i++) {
            double midX = (xs[i] + xs[i + 1]) / 2.0;
            gc.bezierCurveTo(midX, ys[i], midX, ys[i + 1], xs[i + 1], ys[i + 1]);
        }
    }

    private static HBox itemLeyenda(String texto, String colorHex) {
        Region dot = new Region();
        dot.setMinSize(8, 8);
        dot.setMaxSize(8, 8);
        dot.setStyle("-fx-background-color: " + colorHex + "; -fx-background-radius: 4;");
        Label l = new Label(texto);
        l.getStyleClass().add("card-subtitle-clean");
        HBox row = new HBox(6, dot, l);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
