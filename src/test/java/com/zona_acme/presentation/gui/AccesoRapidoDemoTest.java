package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.application.ConsultaVisitanteService;
import com.zona_acme.application.CredencialesDemostracion;
import java.lang.reflect.Constructor;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AccesoRapidoDemoTest {

    private static CredencialesDemostracion crearCredenciales(Map<String, String> env) throws Exception {
        Constructor<CredencialesDemostracion> ctor =
                CredencialesDemostracion.class.getDeclaredConstructor(Map.class);
        ctor.setAccessible(true);
        return ctor.newInstance(env);
    }

    @Test
    void modoDemoDesactivadoPorDefectoNoPrecargaCredenciales() throws Exception {
        CredencialesDemostracion demoOff = crearCredenciales(Map.of());
        assertFalse(AccesoRapidoDemo.modoDemoActivo(demoOff));
        for (EspacioTrabajo espacio : EspacioTrabajo.values()) {
            assertTrue(AccesoRapidoDemo.precargarPara(espacio, demoOff).isEmpty());
        }
    }

    @Test
    void modoDemoActivoPrecargaSoloEspaciosProtegidos() throws Exception {
        CredencialesDemostracion demoOn = crearCredenciales(Map.of(
                "SICA_MODO_DEMO", "true",
                "SICA_DEMO_PASSWORD", "ClaveDePruebaLocal"));

        assertTrue(AccesoRapidoDemo.modoDemoActivo(demoOn));
        assertEquals("admin@sica.local",
                AccesoRapidoDemo.precargarPara(EspacioTrabajo.ADMINISTRACION, demoOn).orElseThrow().email());
        assertEquals("supervisor@sica.local",
                AccesoRapidoDemo.precargarPara(EspacioTrabajo.SUPERVISION, demoOn).orElseThrow().email());
        assertEquals("guarda@sica.local",
                AccesoRapidoDemo.precargarPara(EspacioTrabajo.VIGILANCIA, demoOn).orElseThrow().email());
        assertEquals("funcionario@sica.local",
                AccesoRapidoDemo.precargarPara(EspacioTrabajo.FUNCIONARIO, demoOn).orElseThrow().email());

        assertTrue(AccesoRapidoDemo.precargarPara(EspacioTrabajo.VISITANTES, demoOn).isEmpty());
        assertTrue(AccesoRapidoDemo.precargarPara(EspacioTrabajo.GENERAL, demoOn).isEmpty());
        assertTrue(AccesoRapidoDemo.precargarPara(null, demoOn).isEmpty());
    }

    @Test
    void portalVisitanteMapeaTodosLosEstadosDeConsultaYErrorDeConexion() {
        for (ConsultaVisitanteService.Resultado resultado : ConsultaVisitanteService.Resultado.values()) {
            PortalVisitanteView.EstadoVisual visual = PortalVisitanteView.estadoVisualDe(resultado);
            assertNotNull(visual);
            assertFalse(visual.titulo().isBlank());
            assertFalse(visual.insignia().isBlank());
            assertFalse(visual.icono().isBlank());
            assertEquals(resultado.mensaje(), visual.mensajePorDefecto());
        }
        PortalVisitanteView.EstadoVisual errorConexion = PortalVisitanteView.estadoVisualDe(null);
        assertNotNull(errorConexion);
        assertEquals("status-danger", errorConexion.claseInsignia());
        assertFalse(errorConexion.mensajePorDefecto().isBlank());
    }
}
