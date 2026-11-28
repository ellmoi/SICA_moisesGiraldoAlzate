package com.zona_acme.presentation.console;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class NotificadorConsolaTest {
    @Test
    void notificaUnaSolaVezCadaSolicitudPendienteDelFuncionario() {
        ByteArrayOutputStream contenido = new ByteArrayOutputStream();
        Visita pendiente = visita(Visita.EstadoVisita.PENDIENTE_APROBACION);
        NotificadorConsola notificador = new NotificadorConsola(
                usuario(1, "Funcionario de Empresa"),
                new PrintStream(contenido),
                actor -> List.of(pendiente),
                (actor, id) -> pendiente);

        notificador.actualizarUnaVez();
        notificador.actualizarUnaVez();

        String salida = contenido.toString();
        assertTrue(salida.contains("Nueva solicitud"));
        assertEquals(salida.indexOf("Nueva solicitud"), salida.lastIndexOf("Nueva solicitud"));
    }

    @Test
    void avisaAlGuardaCuandoElAnfitrionDecideLaSolicitud() {
        ByteArrayOutputStream contenido = new ByteArrayOutputStream();
        AtomicReference<Visita> actual =
                new AtomicReference<>(visita(Visita.EstadoVisita.PENDIENTE_APROBACION));
        NotificadorConsola notificador = new NotificadorConsola(
                usuario(2, "Guarda de Seguridad"),
                new PrintStream(contenido),
                actor -> List.of(),
                (actor, id) -> actual.get());
        notificador.vigilarSolicitud(8);

        notificador.actualizarUnaVez();
        assertFalse(contenido.toString().contains("Actualizacion"));

        actual.set(visita(Visita.EstadoVisita.APROBADO));
        notificador.actualizarUnaVez();

        assertTrue(contenido.toString().contains("Aprobado"));
    }

    private static Usuario usuario(int id, String nombreRol) {
        return new Usuario(
                id,
                "Usuario de prueba",
                "prueba@sica.local",
                "hash",
                new Rol(id, nombreRol),
                true);
    }

    private static Visita visita(Visita.EstadoVisita estado) {
        Persona persona = new Persona(
                5,
                "Invitado",
                "DOC-005",
                null,
                Persona.TipoPersona.INVITADO,
                Persona.EstadoAcceso.ACTIVO,
                null);
        return new Visita(
                8,
                persona,
                LocalDateTime.parse("2026-01-02T03:04:05"),
                null,
                null,
                estado,
                null,
                null,
                null);
    }
}
