package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.DensidadVisual;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.TamanoTexto;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.TemaVisual;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.prefs.AbstractPreferences;
import org.junit.jupiter.api.Test;

class PreferenciasVisualesTest {
    @Test
    void conservaPreferenciasVisualesIndependientesPorUsuarioYRestauraSinPerderAprendizaje() {
        PreferenciasEnMemoria nodo = new PreferenciasEnMemoria();
        PreferenciasAprendizaje prefs = new PreferenciasAprendizaje(nodo);

        assertEquals(ConfiguracionVisual.POR_DEFECTO, prefs.configuracionVisual(1));

        ConfiguracionVisual personalizada = new ConfiguracionVisual(
                TemaVisual.OSCURO, DensidadVisual.COMPACTA, TamanoTexto.GRANDE, false);
        prefs.guardarConfiguracionVisual(1, personalizada);
        prefs.completarTutorial(1);
        prefs.registrarModuloVisitado(1, "ACCESO");
        prefs.agregarFavorito(1, 7);

        assertEquals(personalizada, prefs.configuracionVisual(1));
        assertEquals(ConfiguracionVisual.POR_DEFECTO, prefs.configuracionVisual(2));

        prefs.restaurarConfiguracionVisual(1);

        assertEquals(ConfiguracionVisual.POR_DEFECTO, prefs.configuracionVisual(1));
        assertFalse(prefs.debeIniciarTutorial(1));
        assertTrue(prefs.moduloVisitado(1, "ACCESO"));
        assertEquals(List.of(7), prefs.favoritos(1));
    }

    @Test
    void toleraValoresVisualesDesconocidosVolviendoAlValorPorDefecto() {
        PreferenciasEnMemoria nodo = new PreferenciasEnMemoria();
        nodo.put("visual.tema.5", "INEXISTENTE");
        nodo.put("visual.densidad.5", "OTRA");
        nodo.put("visual.texto.5", "DESCONOCIDO");
        PreferenciasAprendizaje prefs = new PreferenciasAprendizaje(nodo);

        assertEquals(ConfiguracionVisual.POR_DEFECTO, prefs.configuracionVisual(5));
    }

    private static final class PreferenciasEnMemoria extends AbstractPreferences {
        private final Map<String, String> datos = new HashMap<>();
        private final Map<String, PreferenciasEnMemoria> hijos = new HashMap<>();

        PreferenciasEnMemoria() {
            super(null, "");
        }

        private PreferenciasEnMemoria(AbstractPreferences parent, String name) {
            super(parent, name);
        }

        @Override
        protected void putSpi(String key, String value) {
            datos.put(key, value);
        }

        @Override
        protected String getSpi(String key) {
            return datos.get(key);
        }

        @Override
        protected void removeSpi(String key) {
            datos.remove(key);
        }

        @Override
        protected void removeNodeSpi() {
            datos.clear();
            hijos.clear();
        }

        @Override
        protected String[] keysSpi() {
            return datos.keySet().toArray(String[]::new);
        }

        @Override
        protected String[] childrenNamesSpi() {
            return hijos.keySet().toArray(String[]::new);
        }

        @Override
        protected AbstractPreferences childSpi(String name) {
            return hijos.computeIfAbsent(name, n -> new PreferenciasEnMemoria(this, n));
        }

        @Override
        protected void syncSpi() {}

        @Override
        protected void flushSpi() {}
    }
}
