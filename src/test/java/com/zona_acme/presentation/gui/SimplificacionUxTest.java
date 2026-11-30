package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.Preferences;
import org.junit.jupiter.api.Test;

class SimplificacionUxTest {

    @Test
    void mensajesSicaDiferenciaConexionPermisosRestriccionNoEncontradoYValidacionSinTrazas() {
        var conexion = MensajesSica.clasificar(
                new PersistenciaException("Error al consultar", new SQLException("Communications link failure")),
                "consulta de visitas");
        assertEquals(MensajesSica.Categoria.CONEXION, conexion.categoria());
        assertFalse(conexion.textoCompleto().contains("SQLException"));
        assertFalse(conexion.queHacer().isBlank());

        var permisos = MensajesSica.clasificar(
                new SecurityException("Tu cuenta no tiene permiso aprobar_visita."),
                null);
        assertEquals(MensajesSica.Categoria.PERMISOS, permisos.categoria());

        var restriccion = MensajesSica.clasificar(
                new SecurityException("La persona tiene prohibición de ingreso activa."),
                null);
        assertEquals(MensajesSica.Categoria.RESTRICCION, restriccion.categoria());

        var noEncontrado = MensajesSica.clasificar(
                new IllegalArgumentException("No existe una persona registrada con el documento 9999."),
                "identificación en portería");
        assertEquals(MensajesSica.Categoria.NO_ENCONTRADO, noEncontrado.categoria());

        var validacion = MensajesSica.clasificar(
                new IllegalArgumentException("El nombre completo es obligatorio."),
                null);
        assertEquals(MensajesSica.Categoria.VALIDACION, validacion.categoria());

        var exito = MensajesSica.exito("Entrada registrada", "Ingreso confirmado.", "Lista para siguiente persona.");
        assertEquals(MensajesSica.Categoria.EXITO, exito.categoria());
    }

    @Test
    void notificadorGuiEntregaObjetoVisitaParaAbrirSolicitudDirectamenteDesdeNotificacion() {
        Rol rolFunc = new Rol(4, "Funcionario de Empresa");
        Usuario funcionario = new Usuario(10, "Ana Anfitriona", "ana@sica.local", "hash", rolFunc, true);
        Persona invitado = new Persona(22, "Carlos Visitante", "ACM-VIS-901", null,
                Persona.TipoPersona.INVITADO, Persona.EstadoAcceso.ACTIVO, null);
        Visita pendiente = new Visita(88, invitado, LocalDateTime.now().plusHours(1),
                null, null, Visita.EstadoVisita.PENDIENTE_APROBACION, null, null, null);

        List<String> mensajes = new ArrayList<>();
        List<Visita> solicitudesDirectas = new ArrayList<>();
        NotificadorGui notificador = new NotificadorGui(
                funcionario,
                mensajes::add,
                err -> {},
                actor -> List.of(pendiente),
                (actor, id) -> pendiente,
                v -> {},
                solicitudesDirectas::add,
                () -> {});

        notificador.actualizarUnaVez();
        notificador.actualizarUnaVez();

        assertEquals(1, mensajes.size());
        assertEquals(1, solicitudesDirectas.size());
        assertEquals(88, solicitudesDirectas.getFirst().id());
    }

    @Test
    void preferenciasDeFavoritosYRecientesSeAislanEntreCuentas() throws Exception {
        Preferences root = Preferences.userRoot().node("sica-test-aislamiento-" + System.nanoTime());
        try {
            PreferenciasAprendizaje prefs = new PreferenciasAprendizaje(root);
            prefs.agregarFavorito(1, 7);
            prefs.registrarAccesoReciente(1, 2);
            prefs.agregarFavorito(2, 4);
            prefs.registrarAccesoReciente(2, 3);

            assertEquals(List.of(7), prefs.favoritos(1));
            assertEquals(List.of(2), prefs.accesosRecientes(1));
            assertEquals(List.of(4), prefs.favoritos(2));
            assertEquals(List.of(3), prefs.accesosRecientes(2));
            assertNotEquals(prefs.favoritos(1), prefs.favoritos(2));
        } finally {
            root.removeNode();
        }
    }
}
