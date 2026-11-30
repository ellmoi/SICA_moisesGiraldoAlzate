package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class VisitaServiceTest {
    private static final LocalDateTime FECHA_PROGRAMADA =
            LocalDateTime.parse("2026-01-03T09:00:00");
    private static final LocalDateTime AHORA =
            LocalDateTime.parse("2026-01-02T03:04:05");

    @Test
    void preRegistraUnaVisitaDeInvitadoComoAprobada() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        Visita creada = servicio(visitas, auditoria, permisos()).preRegistrarInvitado(
                anfitrion(),
                persona(Persona.EstadoAcceso.ACTIVO),
                FECHA_PROGRAMADA,
                "ABC123");

        assertEquals(Visita.EstadoVisita.APROBADO, creada.estado());
        assertEquals(anfitrion().id(), creada.funcionarioAnfitrion().id());
        assertEquals(anfitrion().id(), creada.visitaAprobadaPor().id());
        assertEquals("PRE_REGISTRO_VISITA", auditoria.registros.get(0).accionRealizada());
    }

    @Test
    void registraInvitadoNoAnunciadoPendienteParaSuFuncionarioAnfitrion() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        Visita solicitud = servicio(visitas, auditoria, permisos())
                .registrarSolicitudNoAnunciada(
                        guarda(),
                        persona(Persona.EstadoAcceso.ACTIVO),
                        UsuarioReferencia.desdeUsuario(anfitrion()),
                        null);

        assertEquals(Visita.EstadoVisita.PENDIENTE_APROBACION, solicitud.estado());
        assertEquals(anfitrion().id(), solicitud.funcionarioAnfitrion().id());
        assertEquals(AHORA, solicitud.fechaVisitaProgramada());
        assertEquals(
                "SOLICITUD_VISITA_NO_ANUNCIADA",
                auditoria.registros.get(0).accionRealizada());
    }

    @Test
    void creaPaseTemporalPendienteYElAnfitrionPuedeAprobarlo() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        VisitaService service = servicio(visitas, auditoria, permisos());

        Visita pendiente = service.registrarPaseTemporal(
                guarda(),
                trabajador(Persona.EstadoAcceso.ACTIVO),
                UsuarioReferencia.desdeUsuario(anfitrion()));
        Visita aprobada = service.aprobar(anfitrion(), pendiente.id());

        assertEquals(
                Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO,
                pendiente.estado());
        assertEquals(Visita.EstadoVisita.APROBADO, aprobada.estado());
        assertEquals(anfitrion().id(), aprobada.visitaAprobadaPor().id());
        assertEquals("SOLICITUD_PASE_TEMPORAL", auditoria.registros.get(0).accionRealizada());
        assertEquals("APROBACION_PASE_TEMPORAL", auditoria.registros.get(1).accionRealizada());
    }

    @Test
    void noPermitePaseTemporalParaInvitadoNiParaAnfitrionInvalido() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        VisitaService service = servicio(visitas, auditoria, permisos());

        assertThrows(
                IllegalArgumentException.class,
                () -> service.registrarPaseTemporal(
                        guarda(),
                        persona(Persona.EstadoAcceso.ACTIVO),
                        UsuarioReferencia.desdeUsuario(anfitrion())));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.registrarPaseTemporal(
                        guarda(),
                        trabajador(Persona.EstadoAcceso.ACTIVO),
                        UsuarioReferencia.desdeUsuario(guarda())));

        assertTrue(visitas.visitas.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void noPermiteAprobarUnPaseTemporalEnUnDiaPosterior() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(new Visita(
                null,
                trabajador(Persona.EstadoAcceso.ACTIVO),
                AHORA,
                null,
                null,
                Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO,
                null,
                UsuarioReferencia.desdeUsuario(anfitrion()),
                null));
        Clock diaSiguiente =
                Clock.fixed(Instant.parse("2026-01-03T03:04:05Z"), ZoneOffset.UTC);

        assertThrows(
                IllegalStateException.class,
                () -> servicio(visitas, auditoria, permisos(), diaSiguiente)
                        .aprobar(anfitrion(), pendiente.id()));

        assertEquals(
                Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO,
                visitas.buscarPorId(pendiente.id()).orElseThrow().estado());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void rechazaSolicitudParaPersonaConIngresoProhibido() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();

        assertThrows(
                SecurityException.class,
                () -> servicio(visitas, auditoria, permisos()).preRegistrarInvitado(
                        anfitrion(),
                        persona(Persona.EstadoAcceso.CON_PROHIBICION_INGRESO),
                        FECHA_PROGRAMADA,
                        null));

        assertTrue(visitas.visitas.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void soloElAnfitrionPuedeAprobarLaSolicitud() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        visitas.guardar(visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));
        Usuario otroFuncionario = new Usuario(
                2, "Otro funcionario", "otro@sica.local", "hash", anfitrion().rol(), true);

        assertThrows(
                SecurityException.class,
                () -> servicio(visitas, auditoria, permisos()).aprobar(otroFuncionario, 1));

        assertEquals(
                Visita.EstadoVisita.PENDIENTE_APROBACION,
                visitas.buscarPorId(1).orElseThrow().estado());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void historialDelAnfitrionExcluyeVisitasAjenasYRequierePermisoVigente() {
        var visitas = new RepositorioVisitasFalso();
        var auditoria = new RepositorioAuditoriaFalso();
        Visita propia = visitas.guardar(visita(Visita.EstadoVisita.APROBADO, null, null));
        Usuario otro = new Usuario(2, "Otro funcionario", "otro@sica.local", "hash", anfitrion().rol(), true);
        Visita ajena = visitas.guardar(new Visita(null, propia.persona(), FECHA_PROGRAMADA,
                null, null, Visita.EstadoVisita.PENDIENTE_APROBACION, null,
                UsuarioReferencia.desdeUsuario(otro), null));
        VisitaService servicio = servicio(visitas, auditoria, List.of("consultar_visita"));

        assertEquals(List.of(propia), servicio.buscarMisVisitas(anfitrion()));
        assertEquals(List.of(ajena), servicio.buscarMisVisitas(otro));
        assertEquals(propia, servicio.buscarMiVisita(anfitrion(), propia.id()));
        assertEquals(assertThrows(IllegalArgumentException.class,
                        () -> servicio.buscarMiVisita(anfitrion(), ajena.id())).getMessage(),
                assertThrows(IllegalArgumentException.class,
                        () -> servicio.buscarMiVisita(anfitrion(), 999)).getMessage());
        assertThrows(SecurityException.class,
                () -> servicio(visitas, auditoria, List.of()).buscarMisVisitas(anfitrion()));
        assertThrows(SecurityException.class,
                () -> servicio(visitas, auditoria, List.of()).buscarMiVisita(anfitrion(), propia.id()));
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void flujoAprobacionEntradaSalidaActualizaFechasYEstados() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(
                visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));
        Clock clock = Clock.fixed(Instant.parse("2026-01-02T03:04:05.750Z"), ZoneOffset.UTC);
        VisitaService service = servicio(visitas, auditoria, permisos(), clock);

        Visita aprobada = service.aprobar(anfitrion(), pendiente.id());
        Visita ingresada = service.registrarEntrada(guarda(), pendiente.id());
        Visita salida = service.registrarSalida(guarda(), pendiente.id());

        assertEquals(Visita.EstadoVisita.APROBADO, aprobada.estado());
        assertEquals(Visita.EstadoVisita.DENTRO, ingresada.estado());
        assertEquals(AHORA, ingresada.fechaEntrada());
        assertEquals(Visita.EstadoVisita.FUERA, salida.estado());
        assertEquals(AHORA, salida.fechaSalida());
        assertEquals(3, auditoria.registros.size());
    }

    @Test
    void cierraAutomaticamenteLaVisitaAbiertaAlRegistrarUnNuevoIngreso() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita dentro = visitas.guardar(visita(
                Visita.EstadoVisita.DENTRO,
                LocalDateTime.parse("2026-01-02T02:00:00"),
                null));
        Visita aprobada = visitas.guardar(
                visita(Visita.EstadoVisita.APROBADO, null, null));
        VisitaService service = servicio(visitas, auditoria, permisos());

        Visita ingresada = service.registrarEntrada(guarda(), aprobada.id());
        Visita cerrada = visitas.buscarPorId(dentro.id()).orElseThrow();

        assertEquals(
                Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA,
                cerrada.estado());
        assertEquals(AHORA, cerrada.fechaSalida());
        assertEquals(Visita.EstadoVisita.DENTRO, ingresada.estado());
        assertEquals(AHORA, ingresada.fechaEntrada());
        assertEquals(2, auditoria.registros.size());
        assertEquals("CIERRE_SALIDA_OLVIDADA", auditoria.registros.get(0).accionRealizada());
        assertEquals("REGISTRO_ENTRADA_VISITA", auditoria.registros.get(1).accionRealizada());
    }

    @Test
    void impideEntradaSinAprobacion() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(
                visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));

        assertThrows(
                IllegalStateException.class,
                () -> servicio(visitas, auditoria, permisos())
                        .registrarEntrada(guarda(), pendiente.id()));
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void conservaElEstadoSiFallaElRegistroDeAuditoria() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(
                visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));
        auditoria.fallarRegistro = true;

        assertThrows(
                IllegalStateException.class,
                () -> servicio(visitas, auditoria, permisos()).aprobar(anfitrion(), pendiente.id()));

        assertEquals(
                Visita.EstadoVisita.PENDIENTE_APROBACION,
                visitas.buscarPorId(pendiente.id()).orElseThrow().estado());
    }

    @Test
    void noSobrescribeUnaTransicionConcurrente() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(
                visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));
        visitas.estadoConcurrenteAlConsultar =
                visita(Visita.EstadoVisita.APROBADO, null, null);

        assertThrows(
                IllegalStateException.class,
                () -> servicio(visitas, auditoria, permisos()).aprobar(anfitrion(), pendiente.id()));

        assertEquals(
                Visita.EstadoVisita.APROBADO,
                visitas.buscarPorId(pendiente.id()).orElseThrow().estado());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void aprobacionYRechazoConcurrentesSoloPermitenUnaDecision() throws Exception {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(
                visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));
        VisitaService service = servicio(visitas, auditoria, permisos());
        CountDownLatch inicio = new CountDownLatch(1);
        AtomicInteger decisionesValidas = new AtomicInteger();
        AtomicInteger conflictos = new AtomicInteger();
        ExecutorService ejecutor = Executors.newFixedThreadPool(2);

        try {
            Future<Visita> aprobacion = ejecutor.submit(() -> {
                inicio.await();
                Visita resultado = service.aprobar(anfitrion(), pendiente.id());
                decisionesValidas.incrementAndGet();
                return resultado;
            });
            Future<Visita> rechazo = ejecutor.submit(() -> {
                inicio.await();
                Visita resultado = service.rechazar(anfitrion(), pendiente.id());
                decisionesValidas.incrementAndGet();
                return resultado;
            });

            inicio.countDown();
            try {
                aprobacion.get(5, TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException exception) {
                assertTrue(exception.getCause() instanceof IllegalStateException);
                conflictos.incrementAndGet();
            }
            try {
                rechazo.get(5, TimeUnit.SECONDS);
            } catch (java.util.concurrent.ExecutionException exception) {
                assertTrue(exception.getCause() instanceof IllegalStateException);
                conflictos.incrementAndGet();
            }
        } finally {
            ejecutor.shutdownNow();
        }

        Visita estadoFinal = visitas.buscarPorId(pendiente.id()).orElseThrow();
        assertEquals(1, decisionesValidas.get());
        assertEquals(1, conflictos.get());
        assertTrue(estadoFinal.estado() == Visita.EstadoVisita.APROBADO
                || estadoFinal.estado() == Visita.EstadoVisita.RECHAZADO);
        assertEquals(1, auditoria.registros.size());
    }

    @Test
    void buscaVisitasPorPersonaConPermisoYRechazaIdInvalido() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita guardada = visitas.guardar(visita(Visita.EstadoVisita.APROBADO, null, null));
        VisitaService service = servicio(visitas, auditoria, permisos());

        assertEquals(List.of(guardada), service.buscarPorPersona(guarda(), guardada.persona().id()));
        assertThrows(
                IllegalArgumentException.class,
                () -> service.buscarPorPersona(guarda(), 0));
    }

    @Test
    void buscarVisitasPorPersonaRequierePermisoDeConsulta() {
        VisitaService service = servicio(
                new RepositorioVisitasFalso(),
                new RepositorioAuditoriaFalso(),
                List.of());

        assertThrows(
                SecurityException.class,
                () -> service.buscarPorPersona(guarda(), 5));
    }

    @Test
    void impideEntradaDuplicadaDeUnaVisitaYaDentro() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita dentro = visitas.guardar(visita(
                Visita.EstadoVisita.DENTRO,
                LocalDateTime.parse("2026-01-02T02:00:00"),
                null));

        assertThrows(
                IllegalStateException.class,
                () -> servicio(visitas, auditoria, permisos())
                        .registrarEntrada(guarda(), dentro.id()));
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void bloqueaEntradaSiLaPersonaPasoAProhibicionDeIngresoAunqueVisitaEsteAprobada() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita aprobadaBloqueada = visitas.guardar(new Visita(
                null,
                persona(Persona.EstadoAcceso.CON_PROHIBICION_INGRESO),
                FECHA_PROGRAMADA,
                null,
                null,
                Visita.EstadoVisita.APROBADO,
                null,
                UsuarioReferencia.desdeUsuario(anfitrion()),
                UsuarioReferencia.desdeUsuario(anfitrion())));

        assertThrows(
                SecurityException.class,
                () -> servicio(visitas, auditoria, permisos())
                        .registrarEntrada(guarda(), aprobadaBloqueada.id()));
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void rechazaOperacionesCriticasSinPermisoCorrespondiente() {
        RepositorioVisitasFalso visitas = new RepositorioVisitasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        Visita pendiente = visitas.guardar(visita(Visita.EstadoVisita.PENDIENTE_APROBACION, null, null));
        VisitaService sinPermisos = servicio(visitas, auditoria, List.of("consultar_visita"));

        assertThrows(SecurityException.class, () -> sinPermisos.aprobar(anfitrion(), pendiente.id()));
        assertThrows(SecurityException.class, () -> sinPermisos.rechazar(anfitrion(), pendiente.id()));
        assertThrows(SecurityException.class, () -> sinPermisos.registrarEntrada(guarda(), pendiente.id()));
        assertThrows(SecurityException.class, () -> sinPermisos.registrarSalida(guarda(), pendiente.id()));
        assertTrue(auditoria.registros.isEmpty());
    }

    private VisitaService servicio(
            RepositorioVisitasFalso visitas,
            RepositorioAuditoriaFalso auditoria,
            List<String> nombresPermisos) {
        Clock clock = Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC);
        return servicio(visitas, auditoria, nombresPermisos, clock);
    }

    private VisitaService servicio(
            RepositorioVisitasFalso visitas,
            RepositorioAuditoriaFalso auditoria,
            List<String> nombresPermisos,
            Clock clock) {
        visitas.auditoria = auditoria;
        List<Permiso> permisos = nombresPermisos.stream()
                .map(nombre -> new Permiso(null, nombre, null))
                .toList();
        AutorizacionService autorizacion =
                new AutorizacionService(
                        new RepositorioPermisosFalso(permisos),
                        new RepositorioAutorizacionUsuariosFalso());
        return new VisitaService(visitas, autorizacion, clock);
    }

    private List<String> permisos() {
        return List.of(
                "registrar_visita",
                "aprobar_visita",
                "rechazar_visita",
                "check_in",
                "check_out",
                "consultar_visita");
    }

    private Usuario anfitrion() {
        return new Usuario(
                1,
                "Anfitrion",
                "anfitrion@sica.local",
                "hash",
                new Rol(4, "Funcionario de Empresa"),
                true);
    }

    private Usuario guarda() {
        return new Usuario(
                3, "Guarda", "guarda@sica.local", "hash", new Rol(3, "Guarda"), true);
    }

    private Persona persona(Persona.EstadoAcceso estado) {
        return new Persona(
                5,
                "Persona visitante",
                "DOC-005",
                null,
                Persona.TipoPersona.INVITADO,
                estado,
                null);
    }

    private Persona trabajador(Persona.EstadoAcceso estado) {
        return new Persona(
                6,
                "Trabajador de prueba",
                "DOC-006",
                null,
                Persona.TipoPersona.TRABAJADOR,
                estado,
                null);
    }

    private Visita visita(
            Visita.EstadoVisita estado, LocalDateTime fechaEntrada, LocalDateTime fechaSalida) {
        return new Visita(
                null,
                persona(Persona.EstadoAcceso.ACTIVO),
                FECHA_PROGRAMADA,
                fechaEntrada,
                fechaSalida,
                estado,
                null,
                UsuarioReferencia.desdeUsuario(anfitrion()),
                null);
    }

    private static final class RepositorioVisitasFalso implements VisitaRepository {
        private final List<Visita> visitas = new ArrayList<>();
        private RepositorioAuditoriaFalso auditoria;
        private Visita estadoConcurrenteAlConsultar;

        @Override
        public Optional<Visita> buscarPorId(int id) {
            Optional<Visita> resultado =
                    visitas.stream().filter(visita -> visita.id() == id).findFirst();
            if (resultado.isPresent() && estadoConcurrenteAlConsultar != null) {
                Visita cambio = new Visita(
                        id,
                        estadoConcurrenteAlConsultar.persona(),
                        estadoConcurrenteAlConsultar.fechaVisitaProgramada(),
                        estadoConcurrenteAlConsultar.fechaEntrada(),
                        estadoConcurrenteAlConsultar.fechaSalida(),
                        estadoConcurrenteAlConsultar.estado(),
                        estadoConcurrenteAlConsultar.vehiculoPlaca(),
                        estadoConcurrenteAlConsultar.funcionarioAnfitrion(),
                        estadoConcurrenteAlConsultar.visitaAprobadaPor());
                estadoConcurrenteAlConsultar = null;
                guardar(cambio);
            }
            return resultado;
        }

        @Override
        public List<Visita> buscarPorPersonaId(int personaId) {
            return visitas.stream()
                    .filter(visita -> visita.persona().id() == personaId)
                    .toList();
        }

        @Override
        public Optional<Visita> buscarVisitaDentroPorPersona(int personaId) {
            return visitas.stream()
                    .filter(visita -> visita.persona().id() == personaId)
                    .filter(visita -> visita.estado() == Visita.EstadoVisita.DENTRO)
                    .findFirst();
        }

        @Override
        public List<Visita> buscarPendientesDeAprobacionPorFuncionario(int funcionarioId) {
            return visitas.stream()
                    .filter(visita -> visita.funcionarioAnfitrion().id() == funcionarioId)
                    .filter(visita -> visita.estado()
                                    == Visita.EstadoVisita.PENDIENTE_APROBACION
                            || visita.estado()
                                    == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                    .toList();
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
            Visita guardada = new Visita(
                    visita.id() == null ? visitas.size() + 1 : visita.id(),
                    visita.persona(),
                    visita.fechaVisitaProgramada(),
                    visita.fechaEntrada(),
                    visita.fechaSalida(),
                    visita.estado(),
                    visita.vehiculoPlaca(),
                    visita.funcionarioAnfitrion(),
                    visita.visitaAprobadaPor());
            visitas.removeIf(actual -> actual.id().equals(guardada.id()));
            visitas.add(guardada);
            return guardada;
        }

        @Override
        public synchronized Visita guardarConAuditoria(
                Visita visita,
                Visita.EstadoVisita estadoEsperado,
                BitacoraAuditoria eventoAuditoria) {
            Visita actual = visita.id() == null ? null : buscarPorId(visita.id()).orElse(null);
            if (visita.id() == null && estadoEsperado != null
                    || visita.id() != null
                            && (actual == null || actual.estado() != estadoEsperado)) {
                throw new IllegalStateException("El estado de la visita cambio.");
            }

            Visita guardada = new Visita(
                    visita.id() == null ? visitas.size() + 1 : visita.id(),
                    visita.persona(),
                    visita.fechaVisitaProgramada(),
                    visita.fechaEntrada(),
                    visita.fechaSalida(),
                    visita.estado(),
                    visita.vehiculoPlaca(),
                    visita.funcionarioAnfitrion(),
                    visita.visitaAprobadaPor());
            auditoria.registrar(new BitacoraAuditoria(
                    null,
                    eventoAuditoria.usuario(),
                    eventoAuditoria.fechaHora(),
                    eventoAuditoria.accionRealizada(),
                    eventoAuditoria.tablaAfectada(),
                    guardada.id(),
                    eventoAuditoria.detalles()));
            visitas.removeIf(otra -> otra.id().equals(guardada.id()));
            visitas.add(guardada);
            return guardada;
        }

        @Override
        public Visita registrarEntradaConRegularizacion(
                Visita visita,
                BitacoraAuditoria eventoEntrada,
                BitacoraAuditoria eventoCierre) {
            Visita guardada = visita;
            Visita abierta = buscarVisitaDentroPorPersona(visita.persona().id()).orElse(null);
            Visita cerrada = null;
            if (abierta != null) {
                if (abierta.id().equals(visita.id())) {
                    throw new IllegalStateException("La visita ya esta dentro.");
                }
                cerrada = new Visita(
                        abierta.id(),
                        abierta.persona(),
                        abierta.fechaVisitaProgramada(),
                        abierta.fechaEntrada(),
                        eventoCierre.fechaHora(),
                        Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA,
                        abierta.vehiculoPlaca(),
                        abierta.funcionarioAnfitrion(),
                        abierta.visitaAprobadaPor());
            }

            if (auditoria.fallarRegistro) {
                throw new IllegalStateException("Fallo simulado de auditoria.");
            }
            if (cerrada != null) {
                Visita visitaCerrada = cerrada;
                auditoria.registrar(new BitacoraAuditoria(
                        null,
                        eventoCierre.usuario(),
                        eventoCierre.fechaHora(),
                        eventoCierre.accionRealizada(),
                        eventoCierre.tablaAfectada(),
                        visitaCerrada.id(),
                        eventoCierre.detalles()));
                visitas.removeIf(actual -> actual.id().equals(visitaCerrada.id()));
                visitas.add(visitaCerrada);
            }
            auditoria.registrar(new BitacoraAuditoria(
                    null,
                    eventoEntrada.usuario(),
                    eventoEntrada.fechaHora(),
                    eventoEntrada.accionRealizada(),
                    eventoEntrada.tablaAfectada(),
                    visita.id(),
                    eventoEntrada.detalles()));
            visitas.removeIf(actual -> actual.id().equals(guardada.id()));
            visitas.add(guardada);
            return guardada;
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
