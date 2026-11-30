package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class CredencialQrServiceTest {
    private static final byte[] CLAVE_PRUEBA =
            "clave-de-prueba-sica-hmac-256-segura".getBytes(StandardCharsets.UTF_8);
    private static final Clock RELOJ_BASE =
            Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void generaTokenOpacoSinDatosPersonalesYValidaFirmaCorrectamente() {
        CredencialQrService service = new CredencialQrService(CLAVE_PRUEBA, RELOJ_BASE);
        Visita visita = visita(42, Visita.EstadoVisita.APROBADO);

        CredencialQrService.CredencialQr credencial = service.generarParaVisita(visita);
        assertTrue(credencial.token().startsWith("SICAQR1."));
        assertFalse(credencial.token().contains("Elena"));
        assertFalse(credencial.token().contains("ACM-VIS-002"));
        assertFalse(credencial.toString().contains(credencial.token()));

        CredencialQrService.CargaQrValidada validada = service.validarToken(credencial.token());
        assertEquals(42, validada.visitaId());
    }

    @Test
    void rechazaGeneracionParaVisitasNoAprobadas() {
        CredencialQrService service = new CredencialQrService(CLAVE_PRUEBA, RELOJ_BASE);
        assertThrows(IllegalStateException.class,
                () -> service.generarParaVisita(visita(42, Visita.EstadoVisita.PENDIENTE_APROBACION)));
        assertThrows(IllegalStateException.class,
                () -> service.generarParaVisita(visita(42, Visita.EstadoVisita.RECHAZADO)));
        assertThrows(IllegalStateException.class,
                () -> service.generarParaVisita(visita(42, Visita.EstadoVisita.DENTRO)));
    }

    @Test
    void detectaQrInvalidoYQrManipulado() {
        CredencialQrService service = new CredencialQrService(CLAVE_PRUEBA, RELOJ_BASE);
        CredencialQrService.CredencialQr credencial =
                service.generarParaVisita(visita(42, Visita.EstadoVisita.APROBADO));

        assertThrows(IllegalArgumentException.class, () -> service.validarToken(""));
        assertThrows(IllegalArgumentException.class, () -> service.validarToken("CUALQUIER_TEXTO"));

        // Manipulacion de un solo caracter en la firma
        String token = credencial.token();
        char ultimo = token.charAt(token.length() - 1);
        String manipulado = token.substring(0, token.length() - 1) + (ultimo == 'A' ? 'B' : 'A');
        assertThrows(SecurityException.class, () -> service.validarToken(manipulado));

        // Clave distinta tampoco valida
        CredencialQrService otroServicio = new CredencialQrService(
                "otra-clave-completamente-diferente".getBytes(StandardCharsets.UTF_8), RELOJ_BASE);
        assertThrows(SecurityException.class, () -> otroServicio.validarToken(token));
    }

    @Test
    void rechazaQrExpirado() {
        CredencialQrService emisor = new CredencialQrService(CLAVE_PRUEBA, RELOJ_BASE);
        CredencialQrService.CredencialQr credencial =
                emisor.generarParaVisita(visita(42, Visita.EstadoVisita.APROBADO));

        Clock futuro = Clock.fixed(Instant.parse("2026-12-05T10:00:00Z"), ZoneOffset.UTC);
        CredencialQrService validadorTardio = new CredencialQrService(CLAVE_PRUEBA, futuro);

        assertThrows(IllegalStateException.class, () -> validadorTardio.validarToken(credencial.token()));
        Clock limite = Clock.fixed(credencial.expiraEn().atZone(java.time.ZoneId.systemDefault()).toInstant(),
                ZoneOffset.UTC);
        var validadorEnLimite = new CredencialQrService(CLAVE_PRUEBA, limite);
        assertThrows(IllegalStateException.class, () -> validadorEnLimite.validarToken(credencial.token()));
    }

    private Visita visita(int id, Visita.EstadoVisita estado) {
        Persona persona = new Persona(
                10, "Elena Castro", "ACM-VIS-002", null,
                Persona.TipoPersona.INVITADO, Persona.EstadoAcceso.ACTIVO, null);
        return new Visita(
                id, persona, LocalDateTime.parse("2026-11-30T11:00:00"),
                null, null, estado, null, null, null);
    }
}
