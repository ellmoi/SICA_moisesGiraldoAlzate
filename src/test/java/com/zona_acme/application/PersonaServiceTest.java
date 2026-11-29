package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.PersonaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PersonaServiceTest {
    @Test
    void creaPersonaActivaYRegistraAuditoria() {
        RepositorioPersonasFalso personas = new RepositorioPersonasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        PersonaService service = servicio(personas, auditoria, List.of("crear_persona"));

        Persona creada = service.crear(usuario(), persona(null, Persona.EstadoAcceso.ACTIVO));

        assertEquals(1, creada.id());
        assertEquals(1, personas.personas.size());
        assertEquals("CREACION_PERSONA", auditoria.registros.get(0).accionRealizada());
    }

    @Test
    void requierePermisoDeBloqueoParaCrearPersonaProhibida() {
        RepositorioPersonasFalso personas = new RepositorioPersonasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        PersonaService service = servicio(personas, auditoria, List.of("crear_persona"));

        assertThrows(
                SecurityException.class,
                () -> service.crear(
                        usuario(),
                        persona(null, Persona.EstadoAcceso.CON_PROHIBICION_INGRESO)));

        assertTrue(personas.personas.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void bloqueaPersonaConPermisoYRegistraCambioDeEstado() {
        RepositorioPersonasFalso personas = new RepositorioPersonasFalso();
        personas.guardar(persona(null, Persona.EstadoAcceso.ACTIVO));
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        PersonaService service = servicio(personas, auditoria, List.of("bloquear_persona"));

        Persona bloqueada = service.cambiarEstadoAcceso(
                usuario(), 1, Persona.EstadoAcceso.CON_PROHIBICION_INGRESO);

        assertEquals(Persona.EstadoAcceso.CON_PROHIBICION_INGRESO, bloqueada.estadoAcceso());
        assertEquals("CAMBIO_ESTADO_ACCESO", auditoria.registros.get(0).accionRealizada());
    }

    @Test
    void buscaPersonaPorDocumentoConPermisoYNormalizaElValor() {
        RepositorioPersonasFalso personas = new RepositorioPersonasFalso();
        Persona guardada = personas.guardar(persona(null, Persona.EstadoAcceso.ACTIVO));
        PersonaService service = servicio(
                personas, new RepositorioAuditoriaFalso(), List.of("consultar_persona"));

        Persona resultado = service.buscarPorDocumentoIdentidad(usuario(), " DOC-TEST-001 ");

        assertEquals(guardada.id(), resultado.id());
    }

    @Test
    void buscarPersonaPorDocumentoRequierePermisoDeConsulta() {
        PersonaService service = servicio(
                new RepositorioPersonasFalso(),
                new RepositorioAuditoriaFalso(),
                List.of());

        assertThrows(
                SecurityException.class,
                () -> service.buscarPorDocumentoIdentidad(usuario(), "DOC-TEST-001"));
    }

    @Test
    void reutilizaLaFichaSinSolicitarDatosNiRegistrarOtraCreacion() {
        var personas = new RepositorioPersonasFalso();
        var auditoria = new RepositorioAuditoriaFalso();
        Persona invitado = personas.guardar(new Persona(null, "Invitado", "DOC-INV",
                null, Persona.TipoPersona.INVITADO, Persona.EstadoAcceso.ACTIVO, "foto"));
        var servicio = servicio(personas, auditoria, List.of("registrar_visita", "consultar_persona"));

        assertEquals(invitado, servicio.resolverInvitadoParaVisita(usuario(), " DOC-INV ", () -> {
            throw new AssertionError("La ficha ya existe");
        }));
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void creaUnaFichaAusenteConSuAuditoria() {
        var personas = new RepositorioPersonasFalso();
        var auditoria = new RepositorioAuditoriaFalso();
        var servicio = servicio(personas, auditoria, List.of("registrar_visita", "consultar_persona", "crear_persona"));
        Persona nueva = new Persona(null, "Invitado", "DOC-INV", null,
                Persona.TipoPersona.INVITADO, Persona.EstadoAcceso.ACTIVO, null);

        assertEquals(1, servicio.resolverInvitadoParaVisita(usuario(), "DOC-INV", () -> nueva).id());
        assertEquals("CREACION_PERSONA", auditoria.registros.getFirst().accionRealizada());
    }

    private PersonaService servicio(
            RepositorioPersonasFalso personas,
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
        personas.auditoria = auditoria;
        return new PersonaService(personas, autorizacion, clock);
    }

    private Usuario usuario() {
        return new Usuario(
                7,
                "Supervisor de prueba",
                "supervisor@sica.local",
                "hash-no-utilizado-en-esta-prueba",
                new Rol(2, "Supervisor de Seguridad"),
                true);
    }

    private Persona persona(Integer id, Persona.EstadoAcceso estado) {
        return new Persona(
                id,
                "Persona de prueba",
                "DOC-TEST-001",
                new Empresa(1, "Acme", null),
                Persona.TipoPersona.TRABAJADOR,
                estado,
                null);
    }

    private static final class RepositorioPersonasFalso implements PersonaRepository {
        private final List<Persona> personas = new ArrayList<>();
        private RepositorioAuditoriaFalso auditoria;

        @Override
        public Optional<Persona> buscarPorId(int id) {
            return personas.stream().filter(persona -> persona.id() == id).findFirst();
        }

        @Override
        public Optional<Persona> buscarPorDocumentoIdentidad(String documentoIdentidad) {
            return personas.stream()
                    .filter(persona -> persona.documentoIdentidad().equals(documentoIdentidad))
                    .findFirst();
        }

        @Override
        public List<Persona> buscarPorEstadoAcceso(Persona.EstadoAcceso estadoAcceso) {
            return personas.stream()
                    .filter(persona -> persona.estadoAcceso() == estadoAcceso)
                    .toList();
        }

        @Override
        public List<Persona> buscarTodos() {
            return List.copyOf(personas);
        }

        @Override
        public Persona guardar(Persona persona) {
            Persona guardada = new Persona(
                    persona.id() == null ? personas.size() + 1 : persona.id(),
                    persona.nombre(),
                    persona.documentoIdentidad(),
                    persona.empresa(),
                    persona.tipoPersona(),
                    persona.estadoAcceso(),
                    persona.urlFoto());
            personas.removeIf(actual -> actual.id().equals(guardada.id()));
            personas.add(guardada);
            return guardada;
        }

        @Override
        public Persona guardarConAuditoria(
                Persona persona, List<BitacoraAuditoria> eventosAuditoria) {
            Persona guardada = guardar(persona);
            eventosAuditoria.forEach(evento -> registrar(evento, guardada.id()));
            return guardada;
        }

        @Override
        public void eliminar(int id) {
            personas.removeIf(persona -> persona.id() == id);
        }

        @Override
        public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
            eliminar(id);
            registrar(eventoAuditoria, id);
        }

        private void registrar(BitacoraAuditoria evento, int personaId) {
            auditoria.registrar(new BitacoraAuditoria(
                    null,
                    evento.usuario(),
                    evento.fechaHora(),
                    evento.accionRealizada(),
                    "personas",
                    personaId,
                    evento.detalles()));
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
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarPorUsuarioId(int usuarioId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarEntreFechas(
                java.time.LocalDateTime desde, java.time.LocalDateTime hasta) {
            throw new UnsupportedOperationException();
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
