package com.zona_acme.presentation.console;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ConsolaSicaTest {
    @Test
    void menuDelGuardaIncluyeSusFlujosYNoElPreRegistroDelFuncionario() {
        Set<String> permisos = Set.of(
                "consultar_persona",
                "consultar_visita",
                "crear_persona",
                "registrar_visita",
                "check_in",
                "check_out",
                "registrar_incidente");

        List<String> opciones =
                ConsolaSica.opcionesDisponibles(permisos, "Guarda de Seguridad");

        assertTrue(opciones.contains(
                "7. Buscar persona por documento y registrar entrada"));
        assertTrue(opciones.contains("9. Registrar pase temporal por olvido de carne"));
        assertTrue(opciones.contains("10. Registrar invitado no anunciado"));
        assertFalse(opciones.stream().anyMatch(opcion -> opcion.startsWith("3.")));
        assertFalse(opciones.stream().anyMatch(opcion -> opcion.startsWith("20.")));
    }

    @Test
    void menuDelFuncionarioIncluyePreRegistroYAprobaciones() {
        Set<String> permisos = Set.of(
                "consultar_persona",
                "consultar_visita",
                "crear_persona",
                "registrar_visita",
                "aprobar_visita",
                "rechazar_visita");

        List<String> opciones =
                ConsolaSica.opcionesDisponibles(permisos, "Funcionario de Empresa");

        assertTrue(opciones.contains("3. Pre-registrar invitado aprobado"));
        assertTrue(opciones.contains("4. Ver solicitudes pendientes"));
        assertTrue(opciones.contains("5. Aprobar solicitud"));
        assertTrue(opciones.contains("6. Rechazar solicitud"));
        assertTrue(opciones.contains("10. Registrar invitado no anunciado"));
        assertFalse(opciones.stream().anyMatch(opcion -> opcion.startsWith("9.")));
    }

    @Test
    void menuNoOfreceCheckInSinPermisosDeConsulta() {
        List<String> opciones = ConsolaSica.opcionesDisponibles(
                Set.of("check_in"), "Guarda de Seguridad");

        assertFalse(opciones.stream().anyMatch(opcion -> opcion.startsWith("7.")));
    }
}
