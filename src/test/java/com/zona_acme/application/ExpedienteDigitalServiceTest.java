package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.application.ExpedienteDigitalService.FiltroHistorial;
import com.zona_acme.application.ExpedienteDigitalService.Movimiento;
import com.zona_acme.application.ExpedienteDigitalService.TipoMovimiento;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.time.Duration;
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
    void permanenciaDistingueSalidaRegistradaYCierreAutomatico() {
        var salida = programada.plusHours(2);
        var abierta = new Visita(1, persona, programada, programada, null,
                Visita.EstadoVisita.DENTRO, null, null, null);
        var cerrada = new Visita(2, persona, programada, programada, salida,
                Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA, null, null, null);
        var finalizada = new Visita(3, persona, programada, programada, salida,
                Visita.EstadoVisita.FUERA, null, null, null);
        var pendiente = new Visita(4, persona, programada, null, null,
                Visita.EstadoVisita.PENDIENTE_APROBACION, null, null, null);

        var permanencias = ExpedienteDigitalService.permanenciasDe(List.of(finalizada, pendiente, cerrada, abierta));
        assertEquals(List.of(1, 2, 3), permanencias.stream()
                .map(ExpedienteDigitalService.Permanencia::visitaId).toList());
        assertTrue(permanencias.get(0).salidaRegistrada().isEmpty());
        assertTrue(permanencias.get(1).salidaRegistrada().isEmpty());
        assertEquals(salida, permanencias.get(1).cierreAutomatico().orElseThrow());
        assertTrue(permanencias.get(1).duracionRegistrada().isEmpty());
        assertEquals(Duration.ofHours(2), permanencias.get(2).duracionRegistrada().orElseThrow());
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
