package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.application.IdentificacionAccesoService.MetodoIdentificacion;
import com.zona_acme.application.IdentificacionAccesoService.ResultadoIdentificacion;
import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.PersonaRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class IdentificacionAccesoServiceTest {
    private static final byte[] CLAVE_QR =
            "clave-pruebas-identificacion-sica-2026".getBytes(StandardCharsets.UTF_8);
    private static final Clock RELOJ =
            Clock.fixed(Instant.parse("2026-11-30T10:00:00Z"), ZoneOffset.UTC);

    @Test
    void validaCarneEmpresarialYRechazaCarnesInvalidosOInexistentes() {
        Escenario e = new Escenario(permisosGuarda());
        Persona p = e.agregarPersona(Persona.EstadoAcceso.ACTIVO, "ACM-TRAB-001");
        e.agregarVisita(p, Visita.EstadoVisita.APROBADO);

        String codigo = IdentificacionAccesoService.generarCodigoCarne(p);
        ResultadoIdentificacion res = e.identificacion.identificarPorCarne(e.guarda, codigo);
        assertEquals(MetodoIdentificacion.LECTURA_CARNE, res.metodo());
        assertEquals(p.id(), res.persona().id());
        assertTrue(res.autorizadaParaIngreso());

        // Carne invalido o formato incompatible
        assertThrows(IllegalArgumentException.class, () -> e.identificacion.identificarPorCarne(e.guarda, ""));
        assertThrows(IllegalArgumentException.class,
                () -> e.identificacion.identificarPorCarne(e.guarda, "SICACARNE:V9:ACM-TRAB-001"));
        assertThrows(IllegalArgumentException.class,
                () -> e.identificacion.identificarPorCarne(e.guarda, "SICAQR1.abc.def"));
        // Carne inexistente
        assertThrows(IllegalArgumentException.class,
                () -> e.identificacion.identificarPorCarne(e.guarda, "SICACARNE:V1:NO-EXISTE"));
    }

    @Test
    void flujoQrCompletoPrevieneReutilizacionYRegistraAuditoria() {
        Escenario e = new Escenario(permisosGuarda());
        Persona p = e.agregarPersona(Persona.EstadoAcceso.ACTIVO, "ACM-VIS-002");
        Visita aprobada = e.agregarVisita(p, Visita.EstadoVisita.APROBADO);

        String token = e.qrService.generarParaVisita(aprobada).token();
        ResultadoIdentificacion res = e.identificacion.identificarPorQr(e.guarda, token);
        assertEquals(MetodoIdentificacion.ESCANEO_QR, res.metodo());
        assertTrue(res.autorizadaParaIngreso());
        assertEquals(aprobada.id(), res.visitaObjetivo().id());

        Visita ingresada = e.identificacion.registrarEntradaPorQr(e.guarda, token);
        assertEquals(Visita.EstadoVisita.DENTRO, ingresada.estado());
        assertEquals(1, e.auditoria.size());
        assertEquals("REGISTRO_ENTRADA_VISITA", e.auditoria.getFirst().accionRealizada());

        // Intento de reutilizacion del mismo QR o escaneo duplicado tras ingreso
        assertThrows(IllegalStateException.class, () -> e.identificacion.identificarPorQr(e.guarda, token));
        assertThrows(IllegalStateException.class,
                () -> e.identificacion.registrarEntradaPorQr(e.guarda, token));
    }

    @Test
    void rechazaQrDeVisitaRechazadaYBloqueaPersonaConProhibicionDeIngreso() {
        Escenario e = new Escenario(permisosGuarda());
        Persona bloqueada = e.agregarPersona(Persona.EstadoAcceso.CON_PROHIBICION_INGRESO, "ACM-HIST-004");
        Visita aprobadaDeBloqueada = e.agregarVisita(bloqueada, Visita.EstadoVisita.APROBADO);
        String tokenBloqueada = e.qrService.generarParaVisita(aprobadaDeBloqueada).token();

        // Aunque el QR sea criptograficamente valido, la prohibicion bloquea autorizacion y registro
        ResultadoIdentificacion resBloqueada = e.identificacion.identificarPorQr(e.guarda, tokenBloqueada);
        assertFalse(resBloqueada.autorizadaParaIngreso());
        assertTrue(resBloqueada.mensajeEstado().contains("ACCESO DENEGADO"));
        assertThrows(SecurityException.class,
                () -> e.identificacion.registrarEntradaCentralizada(e.guarda, aprobadaDeBloqueada.id()));
        assertTrue(e.auditoria.isEmpty());

        // Visita rechazada despues de emitir QR
        Persona activa = e.agregarPersona(Persona.EstadoAcceso.ACTIVO, "ACM-VIS-003");
        Visita v = e.agregarVisita(activa, Visita.EstadoVisita.APROBADO);
        String token = e.qrService.generarParaVisita(v).token();
        e.visitaRepo.guardar(new Visita(
                v.id(), activa, v.fechaVisitaProgramada(), null, null,
                Visita.EstadoVisita.RECHAZADO, null, v.funcionarioAnfitrion(), null));
        assertThrows(IllegalStateException.class, () -> e.identificacion.identificarPorQr(e.guarda, token));
    }

    @Test
    void verificacionFacialAsistidaExigeConsentimientoYConfirmacionYNoSaltaAutorizacion() {
        Escenario e = new Escenario(permisosGuarda());
        Persona bloqueada = e.agregarPersona(Persona.EstadoAcceso.CON_PROHIBICION_INGRESO, "ACM-HIST-004");
        e.agregarVisita(bloqueada, Visita.EstadoVisita.APROBADO);

        // Sin consentimiento
        assertThrows(SecurityException.class,
                () -> e.identificacion.confirmarVerificacionFacialAsistida(
                        e.guarda, "ACM-HIST-004", false, true));
        // Identidad no verificada / captura cancelada
        assertThrows(IllegalStateException.class,
                () -> e.identificacion.confirmarVerificacionFacialAsistida(
                        e.guarda, "ACM-HIST-004", true, false));
        // Con consentimiento y confirmacion del operador, sigue bloqueada si tiene prohibicion
        ResultadoIdentificacion res = e.identificacion.confirmarVerificacionFacialAsistida(
                e.guarda, "ACM-HIST-004", true, true);
        assertEquals(MetodoIdentificacion.VERIFICACION_FACIAL_ASISTIDA, res.metodo());
        assertFalse(res.autorizadaParaIngreso());
    }

    @Test
    void regularizaSalidaOlvidadaYAlternativaManualYRespetaPermisosYFalloPersistencia() {
        Escenario e = new Escenario(permisosGuarda());
        Persona p = e.agregarPersona(Persona.EstadoAcceso.ACTIVO, "ACM-TRAB-001");
        Visita abierta = e.agregarVisita(p, Visita.EstadoVisita.DENTRO);
        Visita nuevaAprobada = e.agregarVisita(p, Visita.EstadoVisita.APROBADO);

        ResultadoIdentificacion manual = e.identificacion.identificarPorDocumento(e.guarda, "ACM-TRAB-001");
        assertTrue(manual.autorizadaParaIngreso());
        assertNotNull(manual.visitaAbierta());
        assertTrue(manual.mensajeEstado().contains("salida olvidada"));

        e.identificacion.registrarEntradaCentralizada(e.guarda, nuevaAprobada.id());
        assertEquals(Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA,
                e.visitaRepo.buscarPorId(abierta.id()).orElseThrow().estado());
        assertEquals(2, e.auditoria.size());
        assertEquals("CIERRE_SALIDA_OLVIDADA", e.auditoria.get(0).accionRealizada());
        assertEquals("REGISTRO_ENTRADA_VISITA", e.auditoria.get(1).accionRealizada());

        // Usuario sin permisos no puede identificar ni registrar
        Escenario sinPermisos = new Escenario(List.of());
        assertThrows(SecurityException.class,
                () -> sinPermisos.identificacion.identificarPorDocumento(sinPermisos.guarda, "ACM-TRAB-001"));
        assertThrows(SecurityException.class,
                () -> sinPermisos.identificacion.registrarEntradaCentralizada(sinPermisos.guarda, 1));

        // Fallo de conexion / persistencia se propaga limpiamente
        e.personaRepo.fallarConexion = true;
        assertThrows(PersistenciaException.class,
                () -> e.identificacion.identificarPorDocumento(e.guarda, "ACM-TRAB-001"));
    }

    private static List<String> permisosGuarda() {
        return List.of("consultar_persona", "consultar_visita", "check_in", "check_out");
    }

    private static final class Escenario {
        final Usuario guarda = new Usuario(
                3, "Carlos Gomez", "guarda@sica.local", "hash", new Rol(3, "Guarda de Seguridad"), true);
        final List<BitacoraAuditoria> auditoria = new ArrayList<>();
        final PersonaRepoFalso personaRepo = new PersonaRepoFalso();
        final VisitaRepoFalso visitaRepo = new VisitaRepoFalso(auditoria);
        final CredencialQrService qrService = new CredencialQrService(CLAVE_QR, RELOJ);
        final IdentificacionAccesoService identificacion;

        Escenario(List<String> permisos) {
            AutorizacionService auth = new AutorizacionService(
                    new PermisoRepoFalso(permisos), new RepositorioAutorizacionUsuariosFalso());
            PersonaService personaService = new PersonaService(personaRepo, auth, RELOJ);
            VisitaService visitaService = new VisitaService(visitaRepo, auth, RELOJ);
            this.identificacion = new IdentificacionAccesoService(personaService, visitaService, qrService);
        }

        Persona agregarPersona(Persona.EstadoAcceso acceso, String doc) {
            return personaRepo.guardar(new Persona(
                    null, "Persona " + doc, doc, null, Persona.TipoPersona.INVITADO, acceso, null));
        }

        Visita agregarVisita(Persona p, Visita.EstadoVisita estado) {
            LocalDateTime prog = LocalDateTime.parse("2026-11-30T11:00:00");
            LocalDateTime ent = estado == Visita.EstadoVisita.DENTRO ? prog.minusHours(1) : null;
            return visitaRepo.guardar(new Visita(
                    null, p, prog, ent, null, estado, null,
                    new UsuarioReferencia(4, "Laura", "f@sica.local", new Rol(4, "Funcionario de Empresa"), true),
                    null));
        }
    }

    private static final class PersonaRepoFalso implements PersonaRepository {
        private final List<Persona> personas = new ArrayList<>();
        boolean fallarConexion;

        @Override
        public Optional<Persona> buscarPorId(int id) {
            if (fallarConexion) {
                throw new PersistenciaException("Error de conexión MySQL", new RuntimeException());
            }
            return personas.stream().filter(p -> p.id() == id).findFirst();
        }

        @Override
        public Optional<Persona> buscarPorDocumentoIdentidad(String doc) {
            if (fallarConexion) {
                throw new PersistenciaException("Error de conexión MySQL", new RuntimeException());
            }
            return personas.stream().filter(p -> p.documentoIdentidad().equals(doc)).findFirst();
        }

        @Override
        public List<Persona> buscarTodos() {
            return List.copyOf(personas);
        }

        @Override
        public List<Persona> buscarPorEstadoAcceso(Persona.EstadoAcceso estadoAcceso) {
            return personas.stream().filter(p -> p.estadoAcceso() == estadoAcceso).toList();
        }

        @Override
        public Persona guardar(Persona p) {
            Persona guardada = new Persona(
                    p.id() == null ? personas.size() + 1 : p.id(),
                    p.nombre(), p.documentoIdentidad(), p.empresa(),
                    p.tipoPersona(), p.estadoAcceso(), p.urlFoto());
            personas.removeIf(x -> x.id().equals(guardada.id()));
            personas.add(guardada);
            return guardada;
        }

        @Override
        public Persona guardarConAuditoria(Persona persona, List<BitacoraAuditoria> eventos) {
            return guardar(persona);
        }

        @Override
        public void eliminar(int id) {}

        @Override
        public void eliminarConAuditoria(int id, BitacoraAuditoria evento) {}
    }

    private static final class VisitaRepoFalso implements VisitaRepository {
        private final List<Visita> visitas = new ArrayList<>();
        private final List<BitacoraAuditoria> auditoria;

        VisitaRepoFalso(List<BitacoraAuditoria> auditoria) {
            this.auditoria = auditoria;
        }

        @Override
        public Optional<Visita> buscarPorId(int id) {
            return visitas.stream().filter(v -> v.id() == id).findFirst();
        }

        @Override
        public List<Visita> buscarPorPersonaId(int personaId) {
            return visitas.stream().filter(v -> v.persona().id() == personaId).toList();
        }

        @Override
        public Optional<Visita> buscarVisitaDentroPorPersona(int personaId) {
            return visitas.stream()
                    .filter(v -> v.persona().id() == personaId && v.estado() == Visita.EstadoVisita.DENTRO)
                    .findFirst();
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
            return List.copyOf(visitas);
        }

        @Override
        public Visita guardar(Visita v) {
            Visita g = new Visita(
                    v.id() == null ? visitas.size() + 1 : v.id(),
                    v.persona(), v.fechaVisitaProgramada(), v.fechaEntrada(), v.fechaSalida(),
                    v.estado(), v.vehiculoPlaca(), v.funcionarioAnfitrion(), v.visitaAprobadaPor());
            visitas.removeIf(x -> x.id().equals(g.id()));
            visitas.add(g);
            return g;
        }

        @Override
        public Visita guardarConAuditoria(
                Visita visita, Visita.EstadoVisita estadoEsperado, BitacoraAuditoria evento) {
            Visita actual = buscarPorId(visita.id()).orElseThrow();
            if (actual.estado() != estadoEsperado) {
                throw new IllegalStateException("Conflicto de estado.");
            }
            auditoria.add(evento);
            return guardar(visita);
        }

        @Override
        public Visita registrarEntradaConRegularizacion(
                Visita visita, BitacoraAuditoria eventoEntrada, BitacoraAuditoria eventoCierre) {
            Visita actual = buscarPorId(visita.id()).orElseThrow();
            if (actual.estado() != Visita.EstadoVisita.APROBADO) {
                throw new IllegalStateException("La visita ya fue procesada por otra operación.");
            }
            buscarVisitaDentroPorPersona(visita.persona().id()).ifPresent(abierta -> {
                guardar(new Visita(
                        abierta.id(), abierta.persona(), abierta.fechaVisitaProgramada(),
                        abierta.fechaEntrada(), eventoCierre.fechaHora(),
                        Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA,
                        abierta.vehiculoPlaca(), abierta.funcionarioAnfitrion(), abierta.visitaAprobadaPor()));
                auditoria.add(eventoCierre);
            });
            auditoria.add(eventoEntrada);
            return guardar(visita);
        }
    }

    private static final class PermisoRepoFalso implements PermisoRepository {
        private final List<Permiso> permisos;

        PermisoRepoFalso(List<String> nombres) {
            this.permisos = nombres.stream().map(n -> new Permiso(null, n, null)).toList();
        }

        @Override public Optional<Permiso> buscarPorId(int id) { return Optional.empty(); }
        @Override public Optional<Permiso> buscarPorNombre(String nombre) { return Optional.empty(); }
        @Override public List<Permiso> buscarTodos() { return permisos; }
        @Override public List<Permiso> buscarPorRolId(int rolId) { return permisos; }
        @Override public Permiso guardar(Permiso permiso) { return permiso; }
        @Override public void asignarARol(int rolId, int permisoId) {}
        @Override public void revocarDeRol(int rolId, int permisoId) {}
        @Override public void eliminar(int id) {}
    }
}
