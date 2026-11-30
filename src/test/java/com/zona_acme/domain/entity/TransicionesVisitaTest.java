package com.zona_acme.domain.entity;

import static com.zona_acme.domain.entity.Visita.EstadoVisita.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TransicionesVisitaTest {
    @Test
    void conservaLosEstadosInicialesYLasDecisionesDeLosFlujos() {
        assertTrue(TransicionesVisita.permite(null, APROBADO));
        assertTrue(TransicionesVisita.permite(null, PENDIENTE_APROBACION));
        assertTrue(TransicionesVisita.permite(null, PENDIENTE_APROBACION_POR_OLVIDO));
        assertEquals("aprobar_visita", TransicionesVisita.permiso(PENDIENTE_APROBACION, APROBADO));
        assertEquals("rechazar_visita", TransicionesVisita.permiso(PENDIENTE_APROBACION_POR_OLVIDO, RECHAZADO));
        assertEquals("check_in", TransicionesVisita.permiso(APROBADO, DENTRO));
        assertEquals("check_out", TransicionesVisita.permiso(DENTRO, FUERA));
        assertTrue(TransicionesVisita.permite(DENTRO, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA));
    }

    @Test
    void impideSaltosRepeticionesYReaperturas() {
        assertFalse(TransicionesVisita.permite(null, DENTRO));
        assertFalse(TransicionesVisita.permite(PENDIENTE_APROBACION, DENTRO));
        assertFalse(TransicionesVisita.permite(APROBADO, APROBADO));
        assertFalse(TransicionesVisita.permite(DENTRO, DENTRO));
        for (var destino : values()) {
            assertFalse(TransicionesVisita.permite(FUERA, destino));
            assertFalse(TransicionesVisita.permite(RECHAZADO, destino));
            assertFalse(TransicionesVisita.permite(EXPIRADO, destino));
            assertFalse(TransicionesVisita.permite(CERRADA_POR_SISTEMA_SALIDA_OLVIDADA, destino));
        }
        assertThrows(IllegalStateException.class, () -> TransicionesVisita.permiso(FUERA, DENTRO));
    }
}
