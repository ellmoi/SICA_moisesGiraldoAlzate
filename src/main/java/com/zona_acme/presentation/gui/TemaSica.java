package com.zona_acme.presentation.gui;

import javafx.scene.Parent;

/** Aplica la configuración visual al árbol de controles JavaFX. */
final class TemaSica {
    private static final String ESTILOS = "/styles/sica.css";
    private static final String CLASE_BASE = "sica-ui";
    private static final String CLASE_OSCURO = "theme-dark";
    private static final String CLASE_COMPACTA = "density-compact";
    private static final String CLASE_TEXTO_GRANDE = "font-large";
    private static final String CLASE_SIN_ANIMACIONES = "reduced-motion";

    private TemaSica() {}

    static void aplicar(Parent vista) {
        var hoja = TemaSica.class.getResource(ESTILOS);
        if (hoja == null) {
            throw new IllegalStateException("No se encontró la hoja de estilos de SICA.");
        }
        String url = hoja.toExternalForm();
        if (!vista.getStylesheets().contains(url)) {
            vista.getStylesheets().add(url);
        }
        if (!vista.getStyleClass().contains(CLASE_BASE)) {
            vista.getStyleClass().add(CLASE_BASE);
        }
    }

    static void aplicar(Parent vista, PreferenciasAprendizaje.ConfiguracionVisual configuracion) {
        aplicar(vista);
        PreferenciasAprendizaje.ConfiguracionVisual efectiva =
                configuracion == null ? PreferenciasAprendizaje.ConfiguracionVisual.POR_DEFECTO : configuracion;
        alternarClase(vista, CLASE_OSCURO, efectiva.tema() == PreferenciasAprendizaje.TemaVisual.OSCURO);
        alternarClase(vista, CLASE_COMPACTA,
                efectiva.densidad() == PreferenciasAprendizaje.DensidadVisual.COMPACTA);
        alternarClase(vista, CLASE_TEXTO_GRANDE,
                efectiva.tamanoTexto() == PreferenciasAprendizaje.TamanoTexto.GRANDE);
        alternarClase(vista, CLASE_SIN_ANIMACIONES, !efectiva.animacionesSuaves());
    }

    private static void alternarClase(Parent vista, String clase, boolean activa) {
        if (activa) {
            if (!vista.getStyleClass().contains(clase)) {
                vista.getStyleClass().add(clase);
            }
        } else {
            vista.getStyleClass().remove(clase);
        }
    }
}
