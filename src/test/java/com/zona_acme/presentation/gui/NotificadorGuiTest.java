package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class NotificadorGuiTest {
    @Test
    void elGuardaSoloConfirmaSincronizacionCuandoConsultaUnaSolicitud() {
        List<String> sincronizaciones = new ArrayList<>();
        Visita pendiente = visita(Visita.EstadoVisita.PENDIENTE_APROBACION);
        NotificadorGui notificador = new NotificadorGui(
                usuario(2, "Guarda de Seguridad"),
                mensaje -> {},
                mensaje -> {},
                actor -> List.of(),
                (actor, id) -> pendiente,
                decision -> {},
                () -> sincronizaciones.add("consulta"));

        notificador.actualizarUnaVez();
        assertTrue(sincronizaciones.isEmpty());

        notificador.vigilarSolicitud(pendiente.id());
        notificador.actualizarUnaVez();
        assertEquals(List.of("consulta"), sincronizaciones);
    }

    @Test
    void notificaUnaSolaVezCadaSolicitudPendienteDelFuncionario() {
        List<String> notificaciones = new ArrayList<>();
        Visita pendiente = visita(Visita.EstadoVisita.PENDIENTE_APROBACION);
        NotificadorGui notificador = new NotificadorGui(
                usuario(1, "Funcionario de Empresa"),
                notificaciones::add,
                mensaje -> {},
                actor -> List.of(pendiente),
                (actor, id) -> pendiente);

        notificador.actualizarUnaVez();
        notificador.actualizarUnaVez();

        assertEquals(1, notificaciones.size());
        assertTrue(notificaciones.get(0).contains("Nueva solicitud"));
        assertTrue(notificaciones.get(0).contains("Invitado"));
    }

    @Test
    void avisaAlGuardaCuandoElAnfitrionDecideLaSolicitud() {
        List<String> notificaciones = new ArrayList<>();
        List<Visita> decisiones = new ArrayList<>();
        AtomicReference<Visita> actual =
                new AtomicReference<>(visita(Visita.EstadoVisita.PENDIENTE_APROBACION));
        NotificadorGui notificador = new NotificadorGui(
                usuario(2, "Guarda de Seguridad"),
                notificaciones::add,
                mensaje -> {},
                actor -> List.of(),
                (actor, id) -> actual.get(),
                decisiones::add);
        notificador.vigilarSolicitud(8);

        notificador.actualizarUnaVez();
        assertTrue(notificaciones.isEmpty());
        assertTrue(decisiones.isEmpty());

        actual.set(visita(Visita.EstadoVisita.APROBADO));
        notificador.actualizarUnaVez();

        assertEquals(1, notificaciones.size());
        assertTrue(notificaciones.get(0).contains("Aprobado"));
        notificador.actualizarUnaVez();
        assertEquals(1, notificaciones.size());
        assertEquals(List.of(actual.get()), decisiones);
    }

    @Test
    void muestraErrorYDetieneElSondeoSiFallaLaConsulta() {
        List<String> errores = new ArrayList<>();
        NotificadorGui notificador = new NotificadorGui(
                usuario(1, "Funcionario de Empresa"),
                mensaje -> {},
                errores::add,
                actor -> {
                    throw new IllegalStateException("sin conexion");
                },
                (actor, id) -> null);

        notificador.actualizarUnaVez();

        assertEquals(1, errores.size());
        assertEquals(
                "No se pudieron actualizar las notificaciones: sin conexion",
                errores.get(0));
    }

    @Test
    void manejaErrorDePersistenciaYReportaSincronizacionExitosa() {
        List<String> errores = new ArrayList<>();
        int[] sincronizaciones = {0};
        NotificadorGui notificador = new NotificadorGui(
                usuario(1, "Funcionario de Empresa"),
                mensaje -> {},
                errores::add,
                actor -> List.of(),
                (actor, id) -> null,
                visita -> {},
                () -> sincronizaciones[0]++);

        notificador.actualizarUnaVez();
        assertEquals(1, sincronizaciones[0]);
        assertTrue(errores.isEmpty());

        NotificadorGui conFallo = new NotificadorGui(
                usuario(1, "Funcionario de Empresa"),
                mensaje -> {},
                errores::add,
                actor -> {
                    throw new com.zona_acme.infrastructure.persistence.PersistenciaException(
                            "MySQL no responde", new RuntimeException("timeout"));
                },
                (actor, id) -> null,
                visita -> {},
                () -> sincronizaciones[0]++);
        conFallo.actualizarUnaVez();
        assertEquals(1, errores.size());
        assertTrue(errores.get(0).contains("MySQL no responde"));
    }

    @Test
    void noIniciaSondeoParaRolesSinBandejaDeNotificaciones() {
        try (NotificadorGui notificador = new NotificadorGui(
                usuario(9, "Superusuario"),
                mensaje -> {},
                mensaje -> {},
                actor -> List.of(),
                (actor, id) -> null)) {
            notificador.iniciar();
            assertEquals(false, notificador.activo());
        }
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
