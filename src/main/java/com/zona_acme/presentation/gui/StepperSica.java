package com.zona_acme.presentation.gui;

import java.util.List;
import java.util.Objects;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Componente Stepper reutilizable para procesos guiados de múltiples pasos en SICA
 * (por ejemplo, visitante no anunciado o pase temporal por olvido de carné).
 * Muestra visualmente la secuencia real de etapas, el paso activo y los completados.
 */
final class StepperSica extends VBox {

    record DefinicionPaso(String titulo, String subtitulo) {}

    private final List<DefinicionPaso> pasos;
    private final boolean animacionesSuaves;
    private final HBox barraPasos = new HBox(0);
    private final Label etiquetaGuia = new Label();
    private int pasoActual;

    StepperSica(List<DefinicionPaso> pasos, int pasoInicial, boolean animacionesSuaves) {
        this.pasos = List.copyOf(Objects.requireNonNull(pasos, "La lista de pasos es obligatoria."));
        if (this.pasos.isEmpty()) {
            throw new IllegalArgumentException("El stepper requiere al menos un paso.");
        }
        this.animacionesSuaves = animacionesSuaves;
        this.pasoActual = Math.max(0, Math.min(pasoInicial, this.pasos.size() - 1));

        getStyleClass().add("stepper-bar");
        setSpacing(8);

        barraPasos.setAlignment(Pos.CENTER_LEFT);
        etiquetaGuia.getStyleClass().add("stepper-hint");
        etiquetaGuia.setWrapText(true);

        getChildren().addAll(barraPasos, etiquetaGuia);
        renderizar(false);
    }

    int pasoActual() {
        return pasoActual;
    }

    void irAPaso(int indice) {
        int ajustado = Math.max(0, Math.min(indice, pasos.size() - 1));
        boolean cambio = ajustado != pasoActual;
        pasoActual = ajustado;
        renderizar(cambio);
    }

    void marcarCompletadoTodos() {
        pasoActual = pasos.size();
        renderizar(true);
    }

    private void renderizar(boolean animar) {
        barraPasos.getChildren().clear();
        for (int i = 0; i < pasos.size(); i++) {
            DefinicionPaso def = pasos.get(i);
            boolean completado = i < pasoActual;
            boolean activo = i == pasoActual;

            StackPane circulo = new StackPane();
            circulo.getStyleClass().add("stepper-dot");
            if (completado) {
                circulo.getStyleClass().add("stepper-dot-done");
                Node check = IconosSica.crear(IconosSica.Tipo.EXITO, 12, "#FFFFFF");
                circulo.getChildren().add(check);
            } else if (activo) {
                circulo.getStyleClass().add("stepper-dot-active");
                Label num = new Label(Integer.toString(i + 1));
                num.getStyleClass().add("stepper-dot-label-active");
                circulo.getChildren().add(num);
            } else {
                Label num = new Label(Integer.toString(i + 1));
                num.getStyleClass().add("stepper-dot-label");
                circulo.getChildren().add(num);
            }

            Label titulo = new Label(def.titulo());
            titulo.getStyleClass().add("stepper-step-title");
            if (activo) {
                titulo.getStyleClass().add("stepper-step-title-active");
            } else if (completado) {
                titulo.getStyleClass().add("stepper-step-title-done");
            }
            titulo.setMinWidth(Region.USE_PREF_SIZE);

            HBox nodoPaso = new HBox(7, circulo, titulo);
            nodoPaso.setAlignment(Pos.CENTER_LEFT);
            barraPasos.getChildren().add(nodoPaso);

            if (i < pasos.size() - 1) {
                Region conector = new Region();
                conector.getStyleClass().add("stepper-connector");
                if (completado) {
                    conector.getStyleClass().add("stepper-connector-done");
                }
                HBox.setHgrow(conector, Priority.ALWAYS);
                barraPasos.getChildren().add(conector);
            }
        }

        if (pasoActual >= pasos.size()) {
            etiquetaGuia.setText("Proceso completado y registrado en SICA con auditoría.");
        } else {
            DefinicionPaso actual = pasos.get(pasoActual);
            etiquetaGuia.setText("Paso " + (pasoActual + 1) + " de " + pasos.size()
                    + " · " + actual.subtitulo());
        }
        if (animar) {
            AnimacionesSica.deslizarConfirmacion(etiquetaGuia, animacionesSuaves);
        }
    }
}
