package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class AvataresSicaTest {

    @Test
    void aceptaReferenciasLocalesPermitidasYExistenEnClasspath() {
        for (int i = 1; i <= 24; i++) {
            String ref = String.format("classpath:/avatars/avatar-%02d.png", i);
            assertTrue(AvataresSica.esReferenciaLocalSegura(ref), "Debe aceptar " + ref);
            assertNotNull(
                    AvataresSica.class.getResource(ref.substring("classpath:".length())),
                    "Debe existir recurso empaquetado: " + ref);
        }
    }

    @Test
    void rechazaUrlsExternasRutasArbitrariasYFueraDeRango() {
        assertFalse(AvataresSica.esReferenciaLocalSegura(null));
        assertFalse(AvataresSica.esReferenciaLocalSegura(""));
        assertFalse(AvataresSica.esReferenciaLocalSegura("   "));
        assertFalse(AvataresSica.esReferenciaLocalSegura("https://example.com/foto.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("http://localhost/avatar-01.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("file:///C:/Users/avatar-01.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/avatars/../config.properties"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/avatars/avatar-00.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/avatars/avatar-25.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/avatars/avatar-01.jpg"));
    }

    @Test
    void calculaInicialesLegiblesParaRespaldoSinFoto() {
        assertEquals("MG", AvataresSica.iniciales("Moisés Giraldo"));
        assertEquals("CR", AvataresSica.iniciales("Camila Andrade Rojas"));
        assertEquals("AN", AvataresSica.iniciales("Ana"));
        assertEquals("?", AvataresSica.iniciales("   "));
        assertEquals("?", AvataresSica.iniciales(null));
    }
}
