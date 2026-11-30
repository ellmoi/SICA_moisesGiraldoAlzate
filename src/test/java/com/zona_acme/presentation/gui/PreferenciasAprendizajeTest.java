package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.UUID;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.Test;

class PreferenciasAprendizajeTest {
    @Test
    void persisteElEstadoDelTutorialPorUsuario() throws Exception {
        Preferences nodo = nodoTemporal();
        try {
            PreferenciasAprendizaje preferencias = new PreferenciasAprendizaje(nodo);
            assertTrue(preferencias.debeIniciarTutorial(7));

            preferencias.iniciarTutorial(7);
            PreferenciasAprendizaje nuevaSesion = new PreferenciasAprendizaje(nodo);
            assertFalse(nuevaSesion.debeIniciarTutorial(7));
            assertEquals(PreferenciasAprendizaje.EstadoTutorial.EN_PROGRESO, nuevaSesion.estadoTutorial(7));

            preferencias.completarTutorial(7);
            assertFalse(preferencias.debeIniciarTutorial(7));
            assertTrue(preferencias.debeIniciarTutorial(8));
            assertEquals(
                    PreferenciasAprendizaje.EstadoTutorial.COMPLETADO,
                    preferencias.estadoTutorial(7));
        } finally {
            nodo.removeNode();
        }
    }

    @Test
    void omitirElTutorialImpideQueVuelvaAparecerAutomaticamente() throws Exception {
        Preferences nodo = nodoTemporal();
        try {
            PreferenciasAprendizaje preferencias = new PreferenciasAprendizaje(nodo);
            preferencias.omitirTutorial(12);

            assertFalse(preferencias.debeIniciarTutorial(12));
            assertEquals(
                    PreferenciasAprendizaje.EstadoTutorial.OMITIDO,
                    preferencias.estadoTutorial(12));
        } finally {
            nodo.removeNode();
        }
    }

    @Test
    void conservaLaAyudaContextualIndependientePorUsuarioYModulo() throws Exception {
        Preferences nodo = nodoTemporal();
        try {
            PreferenciasAprendizaje preferencias = new PreferenciasAprendizaje(nodo);
            preferencias.registrarModuloVisitado(3, "ACCESO");

            assertTrue(preferencias.moduloVisitado(3, "ACCESO"));
            assertFalse(preferencias.moduloVisitado(4, "ACCESO"));
            assertFalse(preferencias.moduloVisitado(3, "INCIDENTES"));
        } finally {
            nodo.removeNode();
        }
    }

    @Test
    void conservaAccesosRecientesLimitadosYFavoritosPorUsuario() throws Exception {
        Preferences nodo = nodoTemporal();
        try {
            PreferenciasAprendizaje preferencias = new PreferenciasAprendizaje(nodo);
            for (int opcion = 1; opcion <= 10; opcion++) {
                preferencias.registrarAccesoReciente(3, opcion);
            }
            preferencias.registrarAccesoReciente(3, 7);
            preferencias.agregarFavorito(3, 7);
            preferencias.agregarFavorito(3, 12);
            preferencias.agregarFavorito(3, 7);

            assertEquals(List.of(7, 10, 9, 8, 6, 5, 4, 3), preferencias.accesosRecientes(3));
            assertEquals(List.of(7, 12), preferencias.favoritos(3));
            assertTrue(preferencias.esFavorito(3, 7));
            assertTrue(preferencias.favoritos(4).isEmpty());

            preferencias.quitarFavorito(3, 12);
            assertEquals(List.of(7), preferencias.favoritos(3));
        } finally {
            nodo.removeNode();
        }
    }

    private Preferences nodoTemporal() throws Exception {
        return Preferences.userNodeForPackage(getClass())
                .node("test-" + UUID.randomUUID());
    }
}
