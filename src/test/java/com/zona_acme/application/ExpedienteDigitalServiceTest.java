package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.zona_acme.application.ExpedienteDigitalService.FiltroHistorial;
import com.zona_acme.application.ExpedienteDigitalService.Movimiento;
import com.zona_acme.application.ExpedienteDigitalService.TipoMovimiento;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExpedienteDigitalServiceTest {
    private final LocalDateTime programada = LocalDateTime.of(2026, 11, 30, 8, 0);
    private final Persona persona = new Persona(1, "Persona de prueba", "PRUEBA-001",
            new Empresa(7, "Empresa de prueba", null), Persona.TipoPersona.TRABAJADOR,
            Persona.EstadoAcceso.ACTIVO, null);

    @Test
    void ordenaMovimientosRealesYDistingueElCierreAutomatico() {
        Visita cerrada = new Visita(1, persona, programada, programada, programada.plusHours(2),
                Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA, null, null, null);
        Visita pendiente = new Visita(2, persona, programada.plusDays(1), null, null,
                Visita.EstadoVisita.PENDIENTE_APROBACION, null, null, null);

        assertEquals(List.of(
                new Movimiento(1, TipoMovimiento.CIERRE_POR_SISTEMA, programada.plusHours(2)),
                new Movimiento(1, TipoMovimiento.ENTRADA, programada)),
                ExpedienteDigitalService.filtrarMovimientos(List.of(cerrada, pendiente),
                        new FiltroHistorial(null, null, null, null, null, null)));
    }

    @Test
    void combinaFiltrosConFechasInclusivas() {
        LocalDateTime salida = programada.plusDays(1);
        Visita visita = new Visita(1, persona, programada, programada, salida,
                Visita.EstadoVisita.FUERA, null, null, null);
        var dia = salida.toLocalDate();

        assertEquals(List.of(new Movimiento(1, TipoMovimiento.SALIDA, salida)),
                ExpedienteDigitalService.filtrarMovimientos(List.of(visita),
                        new FiltroHistorial(dia, dia, TipoMovimiento.SALIDA, 1, 7, Visita.EstadoVisita.FUERA)));
        assertEquals(List.of(), ExpedienteDigitalService.filtrarMovimientos(List.of(visita),
                new FiltroHistorial(dia, dia, TipoMovimiento.SALIDA, 1, 8, Visita.EstadoVisita.FUERA)));
        assertThrows(IllegalArgumentException.class,
                () -> new FiltroHistorial(dia, dia.minusDays(1), null, null, null, null));
    }
}
