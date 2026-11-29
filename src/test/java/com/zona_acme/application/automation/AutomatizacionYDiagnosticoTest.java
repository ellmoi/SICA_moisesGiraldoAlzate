package com.zona_acme.application.automation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.application.AlertasAccesoService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.UsuarioService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Persona.EstadoAcceso;
import com.zona_acme.domain.entity.Persona.TipoPersona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import com.zona_acme.domain.repository.EmpresaRepository;
import com.zona_acme.domain.repository.IncidenteRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.PersonaRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class AutomatizacionYDiagnosticoTest {

    private static final Clock RELOJ_FIJO =
            Clock.fixed(Instant.parse("2026-11-30T14:00:00Z"), ZoneOffset.UTC);
    private static final LocalDateTime AHORA = LocalDateTime.of(2026, 11, 30, 14, 0);

    private static final Rol ROL_ADMIN = new Rol(1, "Superusuario");
    private static final Rol ROL_FUNC = new Rol(4, "Funcionario de Empresa");
    private static final Rol ROL_SIN_PERMS = new Rol(9, "Rol Vacio");

    private static final Usuario ADMIN = new Usuario(1, "Admin", "admin@sica.local", "h", ROL_ADMIN, true);
    private static final Usuario FUNC = new Usuario(4, "Laura", "laura@sica.local", "h", ROL_FUNC, true);
    private static final Usuario SIN_PERMS = new Usuario(9, "Vacio", "vacio@sica.local", "h", ROL_SIN_PERMS, true);

    private static final Empresa EMP_ACME = new Empresa(1, "Acme Corp", "Laura");
    private static final Empresa EMP_SIN_CONTACTO = new Empresa(2, "Beta SAS", null);

    @Test
    void busEventosDeduplicaYNotificaSoloConfirmados() throws Exception {
        EventoOperativoBus bus = new EventoOperativoBus();
        List<EventoOperativoBus.EventoOperativo> recibidos = new ArrayList<>();
        AutoCloseable sub = bus.suscribir(recibidos::add);

        var ev = new EventoOperativoBus.EventoOperativo(
                "ENT:10", EventoOperativoBus.TipoEvento.ENTRADA_REGISTRADA, 10, "Guarda", AHORA, "Entrada #10");
        assertTrue(bus.publicarConfirmado(ev));
        assertFalse(bus.publicarConfirmado(ev), "No debe emitir eventos duplicados.");
        assertEquals(1, recibidos.size());
        assertEquals(1, bus.historialReciente().size());

        sub.close();
        assertEquals(0, bus.cantidadObservadores());
    }

    @Test
    void programadorEjecutaControlaErroresPausaYCierraLimpio() throws Exception {
        CountDownLatch latch = new CountDownLatch(2);
        AtomicInteger contador = new AtomicInteger();
        try (ProgramadorTareasSica prog = new ProgramadorTareasSica()) {
            prog.programar("tarea-test", Duration.ZERO, Duration.ofMillis(250), () -> {
                int n = contador.incrementAndGet();
                latch.countDown();
                if (n == 1) {
                    throw new IllegalStateException("Fallo controlado de prueba");
                }
            });
            assertTrue(latch.await(4, TimeUnit.SECONDS));
            assertTrue(prog.pausar("tarea-test"));
            assertTrue(prog.estados().stream().anyMatch(e -> e.nombre().equals("tarea-test") && !e.activa()));
            assertTrue(prog.reanudar("tarea-test"));
            assertFalse(prog.estaCerrado());
            prog.close();
            assertTrue(prog.estaCerrado());
        }
    }

    @Test
    void estadisticasYComparacionManejanCeroYPeriodosParciales() {
        var entorno = crearEntornoPrueba();
        var analisis = new AnalisisEstadisticoService(
                entorno.autorizacion, entorno.visitas, entorno.incidentes, null, RELOJ_FIJO);

        var resumen = analisis.calcularResumen(ADMIN);
        assertEquals(4, resumen.totalVisitasAnalizadas());
        assertEquals(1, resumen.totalSalidasOlvidadas());
        assertTrue(resumen.promedioPermanenciaRegistradaMinutos().isPresent());
        assertEquals(120.0, resumen.promedioPermanenciaRegistradaMinutos().getAsDouble(), 0.01);
        assertFalse(resumen.empresasConMayorActividad().isEmpty());
        assertEquals("Acme Corp", resumen.empresasConMayorActividad().getFirst().empresa());
        assertEquals(1, resumen.totalIncidentes());

        var comp = analisis.comparar(ADMIN, AnalisisEstadisticoService.TipoComparacion.HOY_VS_AYER);
        assertTrue(comp.periodoActualParcial(), "Hoy es periodo parcial.");
        var metricaCero = AnalisisEstadisticoService.compararValor("Prueba", 5, 0);
        assertTrue(metricaCero.baseCero());
        assertNull(metricaCero.variacionPorcentual());

        assertThrows(SecurityException.class, () -> analisis.calcularResumen(SIN_PERMS));
    }

    @Test
    void motorReglasYDetectorNoModificanDatosYRespetanPermisos() {
        var entorno = crearEntornoPrueba();
        var alertas = new AlertasAccesoService(entorno.visitas);
        var motor = new MotorReglasOperativasService(
                entorno.autorizacion, entorno.visitas, entorno.personas, entorno.incidentes, alertas, RELOJ_FIJO);
        var hallazgos = motor.evaluar(ADMIN, Duration.ofHours(2), Duration.ofHours(12));
        assertTrue(hallazgos.stream().anyMatch(h -> h.reglaId().equals("REG-SOLICITUD-ANTIGUA")));
        assertTrue(hallazgos.stream().anyMatch(h -> h.reglaId().equals("REG-FOTO-INVALIDA")));
        assertTrue(hallazgos.stream().anyMatch(h -> h.reglaId().equals("REG-INCIDENTE-RECIENTE")));

        var detector = new DetectorInconsistenciasService(
                entorno.autorizacion, entorno.personas, entorno.visitas, entorno.empresas, entorno.usuarios, RELOJ_FIJO);
        var informe = detector.diagnosticar(ADMIN);
        assertTrue(informe.comprobacionesEjecutadas() >= 6);
        assertTrue(informe.hallazgos().stream().anyMatch(i -> i.codigo().equals("TRABAJADOR_SIN_EMPRESA")));
        assertTrue(informe.hallazgos().stream().anyMatch(i -> i.codigo().equals("EMPRESA_SIN_CONTACTO")));
        assertTrue(informe.hallazgos().stream().anyMatch(i -> i.codigo().equals("PASE_OLVIDO_FUERA_DE_FECHA")));
        assertTrue(informe.hallazgos().stream().anyMatch(i -> i.codigo().equals("USUARIO_ACTIVO_SIN_PERMISOS")));

        // Rol sin permisos no consulta datos ajenos
        var infSin = detector.diagnosticar(SIN_PERMS);
        assertEquals(0, infSin.comprobacionesEjecutadas());
        assertTrue(infSin.hallazgos().isEmpty());
    }

    @Test
    void asistenteBasadoEnReglasRespondeYNoInventaResultados() {
        var entorno = crearEntornoPrueba();
        var analisis = new AnalisisEstadisticoService(
                entorno.autorizacion, entorno.visitas, entorno.incidentes, null, RELOJ_FIJO);
        var asistente = new AsistenteConsultasService(
                entorno.autorizacion, entorno.visitas, entorno.incidentes, analisis, RELOJ_FIJO);

        var r1 = asistente.responder(ADMIN, "¿Cuántas personas tienen ingresos abiertos?");
        assertEquals(AsistenteConsultasService.Intencion.INGRESOS_ABIERTOS, r1.intencion());
        assertTrue(r1.esAsistenteBasadoEnReglas());
        assertTrue(r1.respuesta().contains("1 ingreso(s) abierto(s)"));

        var r2 = asistente.responder(ADMIN, "¿Qué empresa registró más visitas?");
        assertEquals(AsistenteConsultasService.Intencion.EMPRESA_MAS_VISITAS, r2.intencion());
        assertTrue(r2.respuesta().contains("Acme Corp"));

        var rDesconocida = asistente.responder(ADMIN, "Predice el clima de mañana");
        assertEquals(AsistenteConsultasService.Intencion.NO_RECONOCIDA, rDesconocida.intencion());

        assertThrows(SecurityException.class, () -> asistente.responder(SIN_PERMS, "¿Cuántos incidentes existen?"));
    }

    @Test
    void bandejaDiagnosticoYSimuladorCumplenRestricciones() {
        var entorno = crearEntornoPrueba();
        var alertas = new AlertasAccesoService(entorno.visitas);
        var bandeja = new BandejaTrabajoService(
                entorno.autorizacion, entorno.visitas, entorno.incidentes, alertas, RELOJ_FIJO);
        var items = bandeja.consultar(ADMIN);
        assertFalse(items.isEmpty());

        try (ProgramadorTareasSica prog = new ProgramadorTareasSica()) {
            var diagFallo = new CentroDiagnosticoService(
                    entorno.autorizacion, prog, () -> {
                        throw new SQLException("Simulated down", "08001", 0);
                    });
            var salud = diagFallo.ejecutarDiagnostico(ADMIN);
            assertEquals(CentroDiagnosticoService.EstadoSalud.NO_DISPONIBLE, salud.estadoGlobal());
            assertTrue(salud.comprobaciones().stream()
                    .anyMatch(c -> c.componente().contains("MySQL") && c.resumen().contains("NO_DISPONIBLE")));

            var motor = new MotorReglasOperativasService(
                    entorno.autorizacion, entorno.visitas, entorno.personas, entorno.incidentes, alertas, RELOJ_FIJO);
            var simProd = new SimuladorActividadControlado(prog, motor, false);
            assertFalse(simProd.estaPermitidoEnEntorno());
            assertThrows(IllegalStateException.class, () -> simProd.iniciar(ADMIN, Duration.ofSeconds(10), null));
        }
    }

    private record Entorno(
            AutorizacionService autorizacion,
            PersonaService personas,
            VisitaService visitas,
            IncidenteService incidentes,
            EmpresaService empresas,
            UsuarioService usuarios) {}

    private static Entorno crearEntornoPrueba() {
        Persona p1 = new Persona(1, "Ana Perez", "ACM-1", EMP_ACME, TipoPersona.TRABAJADOR,
                EstadoAcceso.ACTIVO, "https://externo.invalido/foto.png");
        Persona p2 = new Persona(2, "Sin Empresa", "ACM-2", null, TipoPersona.TRABAJADOR,
                EstadoAcceso.ACTIVO, null);

        UsuarioReferencia refFunc = UsuarioReferencia.desdeUsuario(FUNC);
        Visita vDentro = new Visita(1, p1, AHORA.minusHours(5), AHORA.minusHours(5), null,
                EstadoVisita.DENTRO, "ABC123", refFunc, refFunc);
        Visita vFuera = new Visita(2, p1, AHORA.minusDays(1), AHORA.minusDays(1).withHour(8),
                AHORA.minusDays(1).withHour(10), EstadoVisita.FUERA, null, refFunc, refFunc);
        Visita vOlvidada = new Visita(3, p1, AHORA.minusDays(2), AHORA.minusDays(2).withHour(8),
                AHORA.minusDays(2).withHour(20), EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA,
                null, refFunc, refFunc);
        Visita vPaseAntiguo = new Visita(4, p2, AHORA.minusDays(2), null, null,
                EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO, null, refFunc, null);

        List<Visita> todasVisitas = List.of(vDentro, vFuera, vOlvidada, vPaseAntiguo);
        Incidente inc = new Incidente(1, vDentro, UsuarioReferencia.desdeUsuario(ADMIN),
                AHORA.minusHours(2), "Novedad de acceso");

        Map<Integer, Usuario> usuariosMap = Map.of(1, ADMIN, 4, FUNC, 9, SIN_PERMS);
        UsuarioRepository uRepo = new UsuarioRepository() {
            @Override public Optional<Usuario> buscarPorId(int id) { return Optional.ofNullable(usuariosMap.get(id)); }
            @Override public Optional<UsuarioReferencia> buscarReferenciaPorId(int id) {
                return Optional.ofNullable(usuariosMap.get(id)).map(UsuarioReferencia::desdeUsuario);
            }
            @Override public Optional<Usuario> buscarPorEmail(String email) { return Optional.empty(); }
            @Override public List<Usuario> buscarTodos() { return List.copyOf(usuariosMap.values()); }
            @Override public Usuario guardar(Usuario u) { throw new UnsupportedOperationException(); }
            @Override public Usuario guardarConAuditoria(Usuario u, BitacoraAuditoria e) { throw new UnsupportedOperationException(); }
            @Override public void eliminar(int id) { throw new UnsupportedOperationException(); }
            @Override public void eliminarConAuditoria(int id, BitacoraAuditoria e) { throw new UnsupportedOperationException(); }
        };

        List<Permiso> permsAdmin = List.of(
                new Permiso(1, "consultar_persona", null),
                new Permiso(2, "consultar_visita", null),
                new Permiso(3, "consultar_incidente", null),
                new Permiso(4, "consultar_empresa", null),
                new Permiso(5, "consultar_usuario", null),
                new Permiso(6, "aprobar_visita", null));
        PermisoRepository pRepo = new PermisoRepository() {
            @Override public Optional<Permiso> buscarPorId(int id) { return Optional.empty(); }
            @Override public Optional<Permiso> buscarPorNombre(String n) { return Optional.empty(); }
            @Override public List<Permiso> buscarTodos() { return permsAdmin; }
            @Override public List<Permiso> buscarPorRolId(int rolId) {
                return rolId == 1 ? permsAdmin : (rolId == 4 ? permsAdmin.subList(0, 2) : List.of());
            }
            @Override public Permiso guardar(Permiso p) { throw new UnsupportedOperationException(); }
            @Override public void asignarARol(int r, int p) { throw new UnsupportedOperationException(); }
            @Override public void revocarDeRol(int r, int p) { throw new UnsupportedOperationException(); }
            @Override public void eliminar(int id) { throw new UnsupportedOperationException(); }
        };

        PersonaRepository persRepo = new PersonaRepository() {
            @Override public Optional<Persona> buscarPorId(int id) { return id == 1 ? Optional.of(p1) : Optional.of(p2); }
            @Override public Optional<Persona> buscarPorDocumentoIdentidad(String doc) { return Optional.empty(); }
            @Override public List<Persona> buscarPorEstadoAcceso(Persona.EstadoAcceso estado) {
                return List.of(p1, p2).stream().filter(p -> p.estadoAcceso() == estado).toList();
            }
            @Override public List<Persona> buscarTodos() { return List.of(p1, p2); }
            @Override public Persona guardar(Persona p) { throw new UnsupportedOperationException(); }
            @Override public Persona guardarConAuditoria(Persona p, List<BitacoraAuditoria> e) { throw new UnsupportedOperationException(); }
            @Override public void eliminar(int id) { throw new UnsupportedOperationException(); }
            @Override public void eliminarConAuditoria(int id, BitacoraAuditoria e) { throw new UnsupportedOperationException(); }
        };

        VisitaRepository visRepo = new VisitaRepository() {
            @Override public Optional<Visita> buscarPorId(int id) { return todasVisitas.stream().filter(v -> v.id() == id).findFirst(); }
            @Override public List<Visita> buscarTodas() { return todasVisitas; }
            @Override public List<Visita> buscarPorPersonaId(int personaId) { return todasVisitas; }
            @Override public Optional<Visita> buscarVisitaDentroPorPersona(int personaId) {
                return todasVisitas.stream()
                        .filter(v -> v.estado() == EstadoVisita.DENTRO && v.persona().id() == personaId)
                        .findFirst();
            }
            @Override public List<Visita> buscarPendientesDeAprobacionPorFuncionario(int funcionarioId) {
                return todasVisitas.stream()
                        .filter(v -> (v.estado() == EstadoVisita.PENDIENTE_APROBACION
                                || v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                                && v.funcionarioAnfitrion() != null
                                && v.funcionarioAnfitrion().id() == funcionarioId)
                        .toList();
            }
            @Override public List<Visita> buscarEntreFechas(LocalDateTime d, LocalDateTime h) { return todasVisitas; }
            @Override public Visita guardar(Visita v) { throw new UnsupportedOperationException(); }
            @Override public Visita guardarConAuditoria(Visita v, EstadoVisita e, BitacoraAuditoria a) { throw new UnsupportedOperationException(); }
            @Override public Visita registrarEntradaConRegularizacion(Visita v, BitacoraAuditoria e, BitacoraAuditoria c) { throw new UnsupportedOperationException(); }
        };

        IncidenteRepository incRepo = new IncidenteRepository() {
            @Override public Optional<Incidente> buscarPorId(int id) { return Optional.of(inc); }
            @Override public List<Incidente> buscarTodos() { return List.of(inc); }
            @Override public List<Incidente> buscarPorVisitaId(int visitaId) { return List.of(inc); }
            @Override public List<Incidente> buscarEntreFechas(LocalDateTime d, LocalDateTime h) { return List.of(inc); }
            @Override public Incidente guardar(Incidente i) { throw new UnsupportedOperationException(); }
            @Override public Incidente guardarConAuditoria(Incidente i, BitacoraAuditoria e) { throw new UnsupportedOperationException(); }
        };

        EmpresaRepository empRepo = new EmpresaRepository() {
            @Override public Optional<Empresa> buscarPorId(int id) { return id == 1 ? Optional.of(EMP_ACME) : Optional.of(EMP_SIN_CONTACTO); }
            @Override public Optional<Empresa> buscarPorNombre(String n) { return Optional.empty(); }
            @Override public List<Empresa> buscarTodos() { return List.of(EMP_ACME, EMP_SIN_CONTACTO); }
            @Override public Empresa guardar(Empresa e) { throw new UnsupportedOperationException(); }
            @Override public Empresa guardarConAuditoria(Empresa e, BitacoraAuditoria a) { throw new UnsupportedOperationException(); }
            @Override public void eliminar(int id) { throw new UnsupportedOperationException(); }
            @Override public void eliminarConAuditoria(int id, BitacoraAuditoria a) { throw new UnsupportedOperationException(); }
        };

        AutorizacionService auth = new AutorizacionService(pRepo, uRepo);
        return new Entorno(
                auth,
                new PersonaService(persRepo, auth),
                new VisitaService(visRepo, auth),
                new IncidenteService(incRepo, visRepo, auth),
                new EmpresaService(empRepo, auth),
                new UsuarioService(uRepo, auth));
    }
}
