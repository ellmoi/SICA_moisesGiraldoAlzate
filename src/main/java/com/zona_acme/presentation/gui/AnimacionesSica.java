package com.zona_acme.presentation.gui;

import java.util.List;
import javafx.animation.FadeTransition;
import javafx.animation.Interpolator;
import javafx.animation.KeyFrame;
import javafx.animation.KeyValue;
import javafx.animation.ParallelTransition;
import javafx.animation.ScaleTransition;
import javafx.animation.SequentialTransition;
import javafx.animation.Timeline;
import javafx.animation.TranslateTransition;
import javafx.scene.Node;
import javafx.util.Duration;

/**
 * Biblioteca centralizada de micro-animaciones nativas de JavaFX para SICA.
 * Duraciones discretas (120–240 ms) orientadas a comunicar cambios de estado sin distraer
 * y respetando estrictamente la preferencia de reducción de movimiento del usuario.
 */
final class AnimacionesSica {
    private static final Duration RAPIDA = Duration.millis(140);
    private static final Duration ESTANDAR = Duration.millis(190);
    private static final Duration SUAVE = Duration.millis(230);

    private AnimacionesSica() {}

    /** Transición estándar al cambiar de módulo, abrir un expediente o avanzar un paso. */
    static void aparecerVista(Node nodo, boolean habilitadas) {
        if (nodo == null) {
            return;
        }
        if (!habilitadas) {
            nodo.setOpacity(1.0);
            nodo.setTranslateY(0.0);
            return;
        }
        nodo.setOpacity(0.0);
        nodo.setTranslateY(8.0);
        FadeTransition fade = new FadeTransition(ESTANDAR, nodo);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(Interpolator.EASE_OUT);

        TranslateTransition slide = new TranslateTransition(ESTANDAR, nodo);
        slide.setFromY(8.0);
        slide.setToY(0.0);
        slide.setInterpolator(Interpolator.EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }

    /** Aparición sutil para diálogos, paneles de detalle expandibles y buscador Ctrl+K. */
    static void aparecerPanel(Node nodo, boolean habilitadas) {
        if (nodo == null) {
            return;
        }
        if (!habilitadas) {
            nodo.setOpacity(1.0);
            nodo.setScaleX(1.0);
            nodo.setScaleY(1.0);
            return;
        }
        nodo.setOpacity(0.0);
        nodo.setScaleX(0.98);
        nodo.setScaleY(0.98);

        FadeTransition fade = new FadeTransition(RAPIDA, nodo);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);
        fade.setInterpolator(Interpolator.EASE_OUT);

        ScaleTransition scale = new ScaleTransition(RAPIDA, nodo);
        scale.setFromX(0.98);
        scale.setFromY(0.98);
        scale.setToX(1.0);
        scale.setToY(1.0);
        scale.setInterpolator(Interpolator.EASE_OUT);

        new ParallelTransition(fade, scale).play();
    }

    /** Elevación y escala suave para selección interactiva de edificios isométricos. */
    static void resaltarSeleccionEdificio(Node torre, boolean seleccionado, boolean habilitadas) {
        if (torre == null) {
            return;
        }
        double targetY = seleccionado ? -7.0 : 0.0;
        double targetScale = seleccionado ? 1.03 : 1.0;
        if (!habilitadas) {
            torre.setTranslateY(targetY);
            torre.setScaleX(targetScale);
            torre.setScaleY(targetScale);
            return;
        }
        TranslateTransition tt = new TranslateTransition(ESTANDAR, torre);
        tt.setToY(targetY);
        tt.setInterpolator(Interpolator.EASE_OUT);

        ScaleTransition st = new ScaleTransition(ESTANDAR, torre);
        st.setToX(targetScale);
        st.setToY(targetScale);
        st.setInterpolator(Interpolator.EASE_OUT);

        new ParallelTransition(tt, st).play();
    }

    /** Resaltado breve de un indicador KPI cuando se actualiza su valor real. */
    static void pulsarIndicador(Node indicador, boolean habilitadas) {
        if (indicador == null || !habilitadas) {
            return;
        }
        Timeline timeline = new Timeline(
                new KeyFrame(Duration.ZERO,
                        new KeyValue(indicador.scaleXProperty(), 1.0),
                        new KeyValue(indicador.scaleYProperty(), 1.0)),
                new KeyFrame(Duration.millis(110),
                        new KeyValue(indicador.scaleXProperty(), 1.035, Interpolator.EASE_OUT),
                        new KeyValue(indicador.scaleYProperty(), 1.035, Interpolator.EASE_OUT)),
                new KeyFrame(Duration.millis(220),
                        new KeyValue(indicador.scaleXProperty(), 1.0, Interpolator.EASE_IN),
                        new KeyValue(indicador.scaleYProperty(), 1.0, Interpolator.EASE_IN)));
        timeline.play();
    }

    /** Entrada suave para barras de confirmación operativa o avisos de estado. */
    static void deslizarConfirmacion(Node banner, boolean habilitadas) {
        if (banner == null) {
            return;
        }
        if (!habilitadas) {
            banner.setOpacity(1.0);
            banner.setTranslateY(0.0);
            return;
        }
        banner.setOpacity(0.0);
        banner.setTranslateY(-6.0);

        FadeTransition fade = new FadeTransition(RAPIDA, banner);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);

        TranslateTransition slide = new TranslateTransition(RAPIDA, banner);
        slide.setFromY(-6.0);
        slide.setToY(0.0);
        slide.setInterpolator(Interpolator.EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }

    /** Entrada escalonada sutil para un conjunto compacto de tarjetas (máximo 6 nodos). */
    static void secuenciaTarjetas(List<? extends Node> nodos, boolean habilitadas) {
        if (nodos == null || nodos.isEmpty()) {
            return;
        }
        if (!habilitadas) {
            for (Node n : nodos) {
                n.setOpacity(1.0);
                n.setTranslateY(0.0);
            }
            return;
        }
        SequentialTransition seq = new SequentialTransition();
        int limite = Math.min(nodos.size(), 6);
        for (int i = 0; i < limite; i++) {
            Node n = nodos.get(i);
            n.setOpacity(0.0);
            n.setTranslateY(6.0);
            FadeTransition fade = new FadeTransition(Duration.millis(130), n);
            fade.setFromValue(0.0);
            fade.setToValue(1.0);
            TranslateTransition slide = new TranslateTransition(Duration.millis(130), n);
            slide.setFromY(6.0);
            slide.setToY(0.0);
            slide.setInterpolator(Interpolator.EASE_OUT);
            ParallelTransition pt = new ParallelTransition(fade, slide);
            pt.setDelay(i == 0 ? Duration.ZERO : Duration.millis(25));
            seq.getChildren().add(pt);
        }
        for (int i = limite; i < nodos.size(); i++) {
            nodos.get(i).setOpacity(1.0);
            nodos.get(i).setTranslateY(0.0);
        }
        seq.play();
    }

    /** Animación de transición de progreso horizontal para pasos de Stepper. */
    static void animarProgresoPaso(Node contenedorPaso, boolean habilitadas) {
        if (contenedorPaso == null) {
            return;
        }
        if (!habilitadas) {
            contenedorPaso.setOpacity(1.0);
            contenedorPaso.setTranslateX(0.0);
            return;
        }
        contenedorPaso.setOpacity(0.0);
        contenedorPaso.setTranslateX(10.0);

        FadeTransition fade = new FadeTransition(SUAVE, contenedorPaso);
        fade.setFromValue(0.0);
        fade.setToValue(1.0);

        TranslateTransition slide = new TranslateTransition(SUAVE, contenedorPaso);
        slide.setFromX(10.0);
        slide.setToX(0.0);
        slide.setInterpolator(Interpolator.EASE_OUT);

        new ParallelTransition(fade, slide).play();
    }
}
