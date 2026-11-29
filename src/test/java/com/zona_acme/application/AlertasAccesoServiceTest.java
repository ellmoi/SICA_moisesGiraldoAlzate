package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.zona_acme.application.VisitaService.IngresoAbierto;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class AlertasAccesoServiceTest {
    @Test
    void usaClaveEstableYEliminaLaAlertaCuandoCierraElIngreso() {
        var ahora = LocalDateTime.of(2026, 11, 30, 12, 0);
        var ingreso = new IngresoAbierto(89, null, ahora.minusHours(8));
        var umbral = Duration.ofHours(8);
        var activas = AlertasAccesoService.detectar(List.of(ingreso, ingreso), ahora, umbral);
        assertEquals(1, activas.size());
        assertEquals("PERMANENCIA:89", activas.getFirst().clave());
        assertEquals(Duration.ofHours(8), activas.getFirst().permanenciaRegistrada());
        assertEquals(List.of(), AlertasAccesoService.detectar(List.of(ingreso), ahora.minusMinutes(1), umbral));
        assertEquals(List.of(), AlertasAccesoService.detectar(List.of(), ahora, umbral));
    }
}
