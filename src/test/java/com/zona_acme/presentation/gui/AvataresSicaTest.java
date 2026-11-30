package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import org.junit.jupiter.api.Test;

class AvataresSicaTest {

    @Test
    void aceptaRetratosRealistasYAvataresRespaldoYExistenEnClasspath() {
        assertNotNull(
                AvataresSica.class.getResource("/media/manifest.json"),
                "Debe existir el manifiesto de recursos gráficos locales");
        for (int i = 1; i <= 24; i++) {
            String refRetrato = String.format("classpath:/media/profiles/portrait-%02d.jpg", i);
            String refAvatar = String.format("classpath:/avatars/avatar-%02d.png", i);
            String rutaThumb = String.format("/media/thumbs/thumb-%02d.jpg", i);

            assertTrue(AvataresSica.esReferenciaLocalSegura(refRetrato), "Debe aceptar " + refRetrato);
            assertTrue(AvataresSica.esReferenciaLocalSegura(refAvatar), "Debe aceptar " + refAvatar);
            assertEquals(String.format("%02d", i), AvataresSica.extraerIndiceSeguro(refRetrato));
            assertEquals(String.format("%02d", i), AvataresSica.extraerIndiceSeguro(refAvatar));

            assertNotNull(AvataresSica.class.getResource(refRetrato.substring("classpath:".length())),
                    "Debe existir retrato: " + refRetrato);
            assertNotNull(AvataresSica.class.getResource(rutaThumb),
                    "Debe existir miniatura: " + rutaThumb);
            assertNotNull(AvataresSica.class.getResource(refAvatar.substring("classpath:".length())),
                    "Debe existir respaldo: " + refAvatar);
        }
    }

    @Test
    void rechazaUrlsExternasRutasArbitrariasYFueraDeRango() {
        assertFalse(AvataresSica.esReferenciaLocalSegura(null));
        assertFalse(AvataresSica.esReferenciaLocalSegura(""));
        assertFalse(AvataresSica.esReferenciaLocalSegura("   "));
        assertFalse(AvataresSica.esReferenciaLocalSegura("https://example.com/foto.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("http://localhost/portrait-01.jpg"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("file:///C:/Users/portrait-01.jpg"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/media/profiles/../config.properties"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/media/profiles/portrait-00.jpg"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/media/profiles/portrait-25.jpg"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/avatars/avatar-00.png"));
        assertFalse(AvataresSica.esReferenciaLocalSegura("classpath:/avatars/avatar-25.png"));
    }

    @Test
    void asignaRetratoDeterministaPorRolYUsuarioSinVincularPersonas() {
        Usuario guarda = new Usuario(10, "Carlos Ruiz", "guarda@sica.local", "hash",
                new Rol(3, "Guarda de Seguridad"), true);
        String ref1 = AvataresSica.referenciaRetratoUsuario(guarda);
        String ref2 = AvataresSica.referenciaRetratoUsuario(guarda);
        assertEquals(ref1, ref2);
        assertTrue(AvataresSica.esReferenciaLocalSegura(ref1));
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
