package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class FotoPerfilDemoServiceTest {
    @Test
    void resuelveLosAvataresEmpaquetadosYDescartaRutasArbitrarias() {
        for (int indice = 1; indice <= 24; indice++) {
            String ruta = "/avatars/avatar-%02d.png".formatted(indice);
            assertEquals(ruta, FotoPerfilDemoService.resolverRecurso("classpath:" + ruta).orElseThrow());
        }
        for (String referencia : List.of("", "classpath:/avatars/avatar-25.png",
                "classpath:/avatars/../config.properties", "file:///C:/perfil.png", "https://example.org/foto.png")) {
            assertTrue(FotoPerfilDemoService.resolverRecurso(referencia).isEmpty());
        }
    }
}
