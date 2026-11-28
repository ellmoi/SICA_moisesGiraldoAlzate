package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.IncidenteRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IncidenteServiceTest {
    private static final LocalDateTime AHORA =
            LocalDateTime.parse("2026-01-02T03:04:05");

    @Test
    void registraIncidenteAsociadoAVisitaYAuditaSinCopiarLaDescripcion() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        Incidente creado = servicio(incidentes, visitas, auditoria, permisos())
                .registrar(guarda(), 8, "Puerta del vehículo presenta un daño.");

        assertEquals(1, creado.id());
        assertEquals(8, creado.visita().id());
        assertEquals(UsuarioReferencia.desdeUsuario(guarda()), creado.reportadoPor());
        assertEquals(AHORA, creado.fecha());
        assertEquals("REGISTRO_INCIDENTE", auditoria.registros.get(0).accionRealizada());
        assertTrue(auditoria.registros.get(0).detalles().contains("Visita: 8"));
        assertFalse(auditoria.registros.get(0).detalles().contains(creado.descripcion()));
    }

    @Test
    void rechazaIncidenteSiLaVisitaNoExiste() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        assertThrows(
                IllegalArgumentException.class,
                () -> servicio(incidentes, visitas, auditoria, permisos())
                        .registrar(guarda(), 99, "Descripcion"));

        assertTrue(incidentes.incidentes.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void requierePermisoDeRegistroAntesDePersistir() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        assertThrows(
                SecurityException.class,
                () -> servicio(incidentes, visitas, auditoria, List.of())
                        .registrar(guarda(), 8, "Descripcion"));

        assertTrue(incidentes.incidentes.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void noConservaElIncidenteSiFallaLaAuditoria() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        auditoria.fallarRegistro = true;

        assertThrows(
                IllegalStateException.class,
                () -> servicio(incidentes, visitas, auditoria, permisos())
                        .registrar(guarda(), 8, "Descripcion"));

        assertTrue(incidentes.incidentes.isEmpty());
    }

    private IncidenteService servicio(
            RepositorioIncidentesFalso incidentes,
            RepositorioVisitasFalso visitas,
            RepositorioAuditoriaFalso auditoria,
            List<String> nombresPermisos) {
        List<Permiso> permisos = nombresPermisos.stream()
                .map(nombre -> new Permiso(null, nombre, null))
                .toList();
        AutorizacionService autorizacion =
                new AutorizacionService(
                        new RepositorioPermisosFalso(permisos),
                        new RepositorioAutorizacionUsuariosFalso());
        Clock clock = Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC);
        incidentes.auditoria = auditoria;
        return new IncidenteService(incidentes, visitas, autorizacion, clock);
    }

    private List<String> permisos() {
        return List.of("registrar_incidente", "consultar_incidente");
    }

    private static Usuario guarda() {
        return new Usuario(
                3, "Guarda", "guarda@sica.local", "hash", new Rol(3, "Guarda"), true);
    }

    private static Visita visita() {
        Persona persona = new Persona(
                5,
                "Persona visitante",
                "DOC-005",
                new Empresa(1, "Empresa demo", "Contacto"),
                Persona.TipoPersona.INVITADO,
                Persona.EstadoAcceso.ACTIVO,
                null);
        return new Visita(
                8,
                persona,
                AHORA,
                AHORA,
                null,
                Visita.EstadoVisita.DENTRO,
                null,
                UsuarioReferencia.desdeUsuario(guarda()),
                null);
    }

    private static final class RepositorioIncidentesFalso implements IncidenteRepository {
        private final List<Incidente> incidentes = new ArrayList<>();
        private RepositorioAuditoriaFalso auditoria;

        @Override
        public Optional<Incidente> buscarPorId(int id) {
            return incidentes.stream().filter(incidente -> incidente.id() == id).findFirst();
        }

        @Override
        public List<Incidente> buscarPorVisitaId(int visitaId) {
            return incidentes.stream()
                    .filter(incidente -> incidente.visita().id() == visitaId)
                    .toList();
        }

        @Override
        public List<Incidente> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta) {
            return incidentes.stream()
                    .filter(incidente -> !incidente.fecha().isBefore(desde))
                    .filter(incidente -> !incidente.fecha().isAfter(hasta))
                    .toList();
        }

        @Override
        public List<Incidente> buscarTodos() {
            return List.copyOf(incidentes);
        }

        @Override
        public Incidente guardar(Incidente incidente) {
            Incidente guardado = new Incidente(
                    incidente.id() == null ? incidentes.size() + 1 : incidente.id(),
                    incidente.visita(),
                    incidente.reportadoPor(),
                    incidente.fecha(),
                    incidente.descripcion());
            incidentes.add(guardado);
            return guardado;
        }

        @Override
        public Incidente guardarConAuditoria(
                Incidente incidente, BitacoraAuditoria eventoAuditoria) {
            Incidente creado = new Incidente(
                    incidentes.size() + 1,
                    incidente.visita(),
                    incidente.reportadoPor(),
                    incidente.fecha(),
                    incidente.descripcion());
            auditoria.registrar(new BitacoraAuditoria(
                    null,
                    eventoAuditoria.usuario(),
                    eventoAuditoria.fechaHora(),
                    eventoAuditoria.accionRealizada(),
                    eventoAuditoria.tablaAfectada(),
                    creado.id(),
                    eventoAuditoria.detalles()));
            incidentes.add(creado);
            return creado;
        }
    }

    private static final class RepositorioVisitasFalso implements VisitaRepository {
        @Override
        public Optional<Visita> buscarPorId(int id) {
            return id == 8 ? Optional.of(visita()) : Optional.empty();
        }

        @Override
        public List<Visita> buscarPorPersonaId(int personaId) {
            return List.of();
        }

        @Override
        public Optional<Visita> buscarVisitaDentroPorPersona(int personaId) {
            return Optional.empty();
        }

        @Override
        public List<Visita> buscarPendientesDeAprobacionPorFuncionario(int funcionarioId) {
            return List.of();
        }

        @Override
        public List<Visita> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta) {
            return List.of();
        }

        @Override
        public List<Visita> buscarTodas() {
            return List.of(visita());
        }

        @Override
        public Visita guardar(Visita visita) {
            return visita;
        }

        @Override
        public Visita guardarConAuditoria(
                Visita visita,
                Visita.EstadoVisita estadoEsperado,
                BitacoraAuditoria eventoAuditoria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Visita registrarEntradaConRegularizacion(
                Visita visita,
                BitacoraAuditoria eventoEntrada,
                BitacoraAuditoria eventoCierre) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class RepositorioPermisosFalso implements PermisoRepository {
        private final List<Permiso> permisos;

        private RepositorioPermisosFalso(List<Permiso> permisos) {
            this.permisos = List.copyOf(permisos);
        }

        @Override
        public Optional<Permiso> buscarPorId(int id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Permiso> buscarPorNombre(String nombre) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Permiso> buscarTodos() {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Permiso> buscarPorRolId(int rolId) {
            return permisos;
        }

        @Override
        public Permiso guardar(Permiso permiso) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void asignarARol(int rolId, int permisoId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void revocarDeRol(int rolId, int permisoId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void eliminar(int id) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class RepositorioAuditoriaFalso
            implements BitacoraAuditoriaRepository {
        private final List<BitacoraAuditoria> registros = new ArrayList<>();
        private boolean fallarRegistro;

        @Override
        public Optional<BitacoraAuditoria> buscarPorId(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarPorUsuarioId(int usuarioId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarEntreFechas(
                LocalDateTime desde, LocalDateTime hasta) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarTodos() {
            return List.copyOf(registros);
        }

        @Override
        public BitacoraAuditoria registrar(BitacoraAuditoria registro) {
            if (fallarRegistro) {
                throw new IllegalStateException("Fallo simulado de auditoria.");
            }
            registros.add(registro);
            return registro;
        }
    }
}
