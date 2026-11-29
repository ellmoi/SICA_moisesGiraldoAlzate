package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

class ReporteServiceTest {
    private static final LocalDateTime DESDE = LocalDateTime.parse("2026-01-01T00:00:00");
    private static final LocalDateTime HASTA = LocalDateTime.parse("2026-01-31T23:59:59");
    private static final LocalDateTime AHORA = LocalDateTime.parse("2026-01-10T12:00:00");

    @Test
    void generaReporteOperativoDeVisitasEIncidentesEnElRango() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        visitas.visitas.add(visita(4, AHORA));
        visitas.visitas.add(visita(5, LocalDateTime.parse("2025-12-31T23:59:59")));
        incidentes.incidentes.add(incidente(7, AHORA));
        incidentes.incidentes.add(incidente(
                8, LocalDateTime.parse("2026-02-01T00:00:00")));

        ReporteService.ReporteOperativo reporte =
                servicio(visitas, incidentes, auditoria, permisosOperativos())
                        .generarReporteOperativo(supervisor(), DESDE, HASTA);

        assertEquals(1, reporte.visitas().size());
        assertEquals(4, reporte.visitas().get(0).id());
        assertEquals(1, reporte.incidentes().size());
        assertEquals(7, reporte.incidentes().get(0).id());
        assertEquals("GENERACION_REPORTE_OPERATIVO",
                auditoria.registros.get(0).accionRealizada());

        var filtrado = servicio(visitas, incidentes, auditoria, permisosOperativos())
                .generarReporteOperativo(supervisor(), DESDE, HASTA, 2);
        assertTrue(filtrado.visitas().isEmpty());
        assertTrue(filtrado.incidentes().isEmpty());
        assertTrue(auditoria.registros.get(1).detalles().contains("empresa: 2"));
    }

    @Test
    void generaReporteDeAuditoriaConPermisoEspecifico() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        auditoria.registros.add(new BitacoraAuditoria(
                20L,
                UsuarioReferencia.desdeUsuario(supervisor()),
                AHORA,
                "REGISTRO_PRUEBA",
                "visitas",
                4,
                "Evento de prueba"));

        List<BitacoraAuditoria> reporte = servicio(
                        visitas, incidentes, auditoria, List.of("generar_reporte_auditoria"))
                .generarReporteAuditoria(supervisor(), DESDE, HASTA);

        assertEquals(1, reporte.size());
        assertEquals("REGISTRO_PRUEBA", reporte.get(0).accionRealizada());
        assertEquals("CONSULTA_REPORTE_AUDITORIA",
                auditoria.registros.get(1).accionRealizada());
    }

    @Test
    void deniegaReporteOperativoSinPermisoYRechazaRangoInvalido() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioIncidentesFalso incidentes = new RepositorioIncidentesFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        assertThrows(
                SecurityException.class,
                () -> servicio(visitas, incidentes, auditoria, List.of())
                        .generarReporteOperativo(supervisor(), DESDE, HASTA));
        assertTrue(auditoria.registros.isEmpty());

        assertThrows(
                IllegalArgumentException.class,
                () -> servicio(visitas, incidentes, auditoria, permisosOperativos())
                        .generarReporteOperativo(supervisor(), HASTA, DESDE));
        assertTrue(auditoria.registros.isEmpty());
    }

    private ReporteService servicio(
            RepositorioVisitasFalso visitas,
            RepositorioIncidentesFalso incidentes,
            RepositorioAuditoriaFalso auditoria,
            List<String> nombresPermisos) {
        List<Permiso> permisos = nombresPermisos.stream()
                .map(nombre -> new Permiso(null, nombre, null))
                .toList();
        AutorizacionService autorizacion =
                new AutorizacionService(
                        new RepositorioPermisosFalso(permisos),
                        new RepositorioAutorizacionUsuariosFalso());
        Clock clock = Clock.fixed(Instant.parse("2026-01-10T12:00:00Z"), ZoneOffset.UTC);
        return new ReporteService(visitas, incidentes, auditoria, autorizacion, clock);
    }

    private List<String> permisosOperativos() {
        return List.of("generar_reporte", "generar_reporte_auditoria");
    }

    private static Usuario supervisor() {
        return new Usuario(
                2,
                "Supervisor",
                "supervisor@sica.local",
                "hash",
                new Rol(2, "Supervisor de Seguridad"),
                true);
    }

    private static Usuario guarda() {
        return new Usuario(
                3,
                "Guarda",
                "guarda@sica.local",
                "hash",
                new Rol(3, "Guarda de Seguridad"),
                true);
    }

    private static Visita visita(int id, LocalDateTime fecha) {
        Persona persona = new Persona(
                id,
                "Visitante " + id,
                "DOC-" + id,
                new Empresa(1, "Empresa demo", "Contacto"),
                Persona.TipoPersona.INVITADO,
                Persona.EstadoAcceso.ACTIVO,
                null);
        return new Visita(
                id,
                persona,
                fecha,
                fecha,
                null,
                Visita.EstadoVisita.DENTRO,
                null,
                UsuarioReferencia.desdeUsuario(supervisor()),
                null);
    }

    private static Incidente incidente(int id, LocalDateTime fecha) {
        return new Incidente(
                id,
                visita(4, fecha),
                UsuarioReferencia.desdeUsuario(guarda()),
                fecha,
                "Descripcion de prueba");
    }

    private static final class RepositorioVisitasFalso implements VisitaRepository {
        private final List<Visita> visitas = new ArrayList<>();

        @Override
        public Optional<Visita> buscarPorId(int id) {
            return visitas.stream().filter(visita -> visita.id() == id).findFirst();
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
            return visitas.stream()
                    .filter(visita -> !visita.fechaVisitaProgramada().isBefore(desde))
                    .filter(visita -> !visita.fechaVisitaProgramada().isAfter(hasta))
                    .toList();
        }

        @Override
        public List<Visita> buscarTodas() {
            return List.copyOf(visitas);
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

    private static final class RepositorioIncidentesFalso implements IncidenteRepository {
        private final List<Incidente> incidentes = new ArrayList<>();

        @Override
        public Optional<Incidente> buscarPorId(int id) {
            return Optional.empty();
        }

        @Override
        public List<Incidente> buscarPorVisitaId(int visitaId) {
            return List.of();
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
            return incidente;
        }

        @Override
        public Incidente guardarConAuditoria(
                Incidente incidente, BitacoraAuditoria eventoAuditoria) {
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

        @Override
        public Optional<BitacoraAuditoria> buscarPorId(long id) {
            return Optional.empty();
        }

        @Override
        public List<BitacoraAuditoria> buscarPorUsuarioId(int usuarioId) {
            return List.of();
        }

        @Override
        public List<BitacoraAuditoria> buscarEntreFechas(
                LocalDateTime desde, LocalDateTime hasta) {
            return registros.stream()
                    .filter(evento -> !evento.fechaHora().isBefore(desde))
                    .filter(evento -> !evento.fechaHora().isAfter(hasta))
                    .toList();
        }

        @Override
        public List<BitacoraAuditoria> buscarTodos() {
            return List.copyOf(registros);
        }

        @Override
        public BitacoraAuditoria registrar(BitacoraAuditoria registro) {
            registros.add(registro);
            return registro;
        }
    }
}
