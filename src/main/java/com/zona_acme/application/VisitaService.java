package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.TransicionesVisita;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.VisitaRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Aplica las reglas de solicitud, aprobación, entrada y salida antes de delegar la escritura auditada. */
public final class VisitaService {
    private final VisitaRepository visitaRepository;
    private final AutorizacionService autorizacionService;
    private final Clock clock;

    public VisitaService(
            VisitaRepository visitaRepository, AutorizacionService autorizacionService) {
        this(
                visitaRepository,
                autorizacionService,
                Clock.systemDefaultZone());
    }

    VisitaService(
            VisitaRepository visitaRepository,
            AutorizacionService autorizacionService,
            Clock clock) {
        this.visitaRepository = Objects.requireNonNull(visitaRepository);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.clock = Objects.requireNonNull(clock);
    }

    // Registra al invitado que espera el funcionario anfitrión.
    public Visita preRegistrarInvitado(
            Usuario actor, Persona invitado, LocalDateTime fechaProgramada, String vehiculoPlaca) {
        autorizacionService.exigirPermiso(actor, "registrar_visita");
        exigirIdentificadorPersistido(actor.id(), "El funcionario anfitrion");
        exigirFuncionarioActivo(UsuarioReferencia.desdeUsuario(actor));
        exigirInvitadoActivo(invitado);
        Objects.requireNonNull(fechaProgramada, "La fecha programada es obligatoria.");

        UsuarioReferencia anfitrion = UsuarioReferencia.desdeUsuario(actor);
        Visita visita = new Visita(
                null,
                invitado,
                fechaProgramada,
                null,
                null,
                Visita.EstadoVisita.APROBADO,
                vehiculoPlaca,
                anfitrion,
                anfitrion);
        return guardarYAuditar(actor, "PRE_REGISTRO_VISITA", visita, null);
    }

    // Deja pendiente la solicitud del invitado que llega sin prerregistro.
    public Visita registrarSolicitudNoAnunciada(
            Usuario actor,
            Persona invitado,
            UsuarioReferencia funcionarioAnfitrion,
            String vehiculoPlaca) {
        autorizacionService.exigirPermiso(actor, "registrar_visita");
        exigirIdentificadorPersistido(actor.id(), "El guarda");
        exigirInvitadoActivo(invitado);
        exigirFuncionarioActivo(funcionarioAnfitrion);

        Visita solicitud = new Visita(
                null,
                invitado,
                LocalDateTime.now(clock),
                null,
                null,
                Visita.EstadoVisita.PENDIENTE_APROBACION,
                vehiculoPlaca,
                funcionarioAnfitrion,
                null);
        return guardarYAuditar(actor, "SOLICITUD_VISITA_NO_ANUNCIADA", solicitud, null);
    }

    // Solicita autorización temporal cuando un trabajador olvida el carné.
    public Visita registrarPaseTemporal(
            Usuario actor, Persona trabajador, UsuarioReferencia funcionarioAnfitrion) {
        autorizacionService.exigirPermiso(actor, "check_in");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        Objects.requireNonNull(trabajador, "El trabajador es obligatorio.");
        exigirIdentificadorPersistido(trabajador.id(), "El trabajador");
        exigirAccesoPermitido(trabajador);
        if (trabajador.tipoPersona() != Persona.TipoPersona.TRABAJADOR) {
            throw new IllegalArgumentException(
                    "El pase temporal por olvido de carné solo aplica a trabajadores.");
        }
        exigirFuncionarioActivo(funcionarioAnfitrion);

        LocalDateTime fechaSolicitud = LocalDateTime.now(clock);
        Visita solicitud = new Visita(
                null,
                trabajador,
                fechaSolicitud,
                null,
                null,
                Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO,
                null,
                funcionarioAnfitrion,
                null);
        return guardarYAuditar(actor, "SOLICITUD_PASE_TEMPORAL", solicitud, null);
    }

    public Visita aprobar(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "aprobar_visita");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        Visita visita = buscarExistente(visitaId);
        exigirAnfitrion(actor, visita);
        exigirPendienteDeDecision(visita);
        exigirAccesoPermitido(visita.persona());
        if (!enFechaDeAprobacion(visita)) {
            throw new IllegalStateException(
                    "El pase temporal solo se puede aprobar el dia de la solicitud.");
        }

        Visita aprobada = nuevaVersion(
                visita,
                Visita.EstadoVisita.APROBADO,
                visita.fechaEntrada(),
                visita.fechaSalida(),
                UsuarioReferencia.desdeUsuario(actor));
        return guardarYAuditar(
                actor,
                visita.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                        ? "APROBACION_PASE_TEMPORAL"
                        : "APROBACION_VISITA",
                aprobada,
                visita.estado());
    }

    public Visita rechazar(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "rechazar_visita");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        Visita visita = buscarExistente(visitaId);
        exigirAnfitrion(actor, visita);
        exigirPendienteDeDecision(visita);

        Visita rechazada = nuevaVersion(
                visita,
                Visita.EstadoVisita.RECHAZADO,
                visita.fechaEntrada(),
                visita.fechaSalida(),
                visita.visitaAprobadaPor());
        return guardarYAuditar(
                actor,
                visita.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                        ? "RECHAZO_PASE_TEMPORAL"
                        : "RECHAZO_VISITA",
                rechazada,
                visita.estado());
    }

    // Exige una visita aprobada y una persona habilitada antes de registrar la entrada.
    public Visita registrarEntrada(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "check_in");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        Visita visita = buscarExistente(visitaId);
        exigirTransicion(visita, Visita.EstadoVisita.DENTRO);
        exigirAccesoPermitido(visita.persona());
        Integer ingresoAbiertoEsperado = visitaRepository.buscarVisitaDentroPorPersona(visita.persona().id())
                .map(Visita::id).orElse(null);

        // MySQL almacena las horas de entrada y salida sin fracciones de segundo.
        LocalDateTime fechaEntrada = LocalDateTime.now(clock).withNano(0);
        Visita ingresada = nuevaVersion(
                visita,
                Visita.EstadoVisita.DENTRO,
                fechaEntrada,
                null,
                visita.visitaAprobadaPor());
        UsuarioReferencia usuario = UsuarioReferencia.desdeUsuario(actor);
        BitacoraAuditoria eventoCierre = new BitacoraAuditoria(
                null,
                usuario,
                fechaEntrada,
                "CIERRE_SALIDA_OLVIDADA",
                "visitas",
                null,
                "Cierre automatico al registrar un nuevo ingreso.");
        BitacoraAuditoria eventoEntrada = new BitacoraAuditoria(
                null,
                usuario,
                fechaEntrada,
                "REGISTRO_ENTRADA_VISITA",
                "visitas",
                null,
                "Estado nuevo: " + ingresada.estado().nombreEnCatalogo());
        return visitaRepository.registrarEntradaConRegularizacion(
                ingresada, eventoEntrada, eventoCierre, ingresoAbiertoEsperado);
    }

    // Registra la salida de una visita que permanece en estado Dentro.
    public Visita registrarSalida(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "check_out");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        Visita visita = buscarExistente(visitaId);
        exigirTransicion(visita, Visita.EstadoVisita.FUERA);

        Visita salida = nuevaVersion(
                visita,
                Visita.EstadoVisita.FUERA,
                visita.fechaEntrada(),
                LocalDateTime.now(clock).withNano(0),
                visita.visitaAprobadaPor());
        return guardarYAuditar(actor, "REGISTRO_SALIDA_VISITA", salida, Visita.EstadoVisita.DENTRO);
    }

    Visita consultarVisitaParaEmitirQr(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "aprobar_visita");
        Visita visita = buscarPorId(actor, visitaId);
        exigirAnfitrion(actor, visita);
        exigirAccesoPermitido(visita.persona());
        return visita;
    }

    public Visita buscarPorId(Usuario actor, int visitaId) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        return esFuncionario(cuenta) ? buscarMiVisita(actor, visitaId) : buscarExistente(visitaId);
    }

    /** Proyección de lectura. Las operaciones vuelven a comprobar los permisos y el estado. */
    public ContextoVisita consultarContexto(Usuario actor, int visitaId) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        var permisos = autorizacionService.permisosDe(actor);
        Visita visita = "Funcionario de Empresa".equals(cuenta.rol().nombre())
                ? buscarMiVisita(actor, visitaId) : buscarExistente(visitaId);
        var acciones = EnumSet.noneOf(AccionVisita.class);
        boolean accesoActivo = visita.persona().estadoAcceso() == Persona.EstadoAcceso.ACTIVO;
        if (esAnfitrion(actor, visita) && pendienteDeDecision(visita)) {
            if (permisos.contains("aprobar_visita") && accesoActivo && enFechaDeAprobacion(visita)) {
                acciones.add(AccionVisita.APROBAR);
            }
            if (permisos.contains("rechazar_visita")) {
                acciones.add(AccionVisita.RECHAZAR);
            }
        }
        if (TransicionesVisita.permite(visita.estado(), Visita.EstadoVisita.DENTRO)
                && accesoActivo && permisos.contains("check_in")) {
            acciones.add(AccionVisita.REGISTRAR_ENTRADA);
        }
        if (TransicionesVisita.permite(visita.estado(), Visita.EstadoVisita.FUERA)
                && permisos.contains("check_out")) {
            acciones.add(AccionVisita.REGISTRAR_SALIDA);
        }
        return new ContextoVisita(visita, acciones);
    }

    public enum AccionVisita { APROBAR, RECHAZAR, REGISTRAR_ENTRADA, REGISTRAR_SALIDA }

    public record ContextoVisita(Visita visita, Set<AccionVisita> acciones) {
        public ContextoVisita {
            acciones = Set.copyOf(acciones);
        }
    }

    public List<Visita> buscarTodas(Usuario actor) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        return esFuncionario(cuenta)
                ? visitaRepository.buscarPorAnfitrionId(cuenta.id()) : visitaRepository.buscarTodas();
    }

    /** Historial del anfitrión autenticado, incluidas sus solicitudes y decisiones anteriores. */
    public List<Visita> buscarMisVisitas(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        return visitaRepository.buscarPorAnfitrionId(actor.id());
    }

    public Visita buscarMiVisita(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        exigirIdentificadorPersistido(visitaId, "La visita");
        return visitaRepository.buscarPorIdYAnfitrionId(visitaId, actor.id())
                .orElseThrow(() -> new IllegalArgumentException("La visita no está disponible en tu historial."));
    }

    public List<Visita> buscarMisProximasAprobadas(Usuario actor, int limite) {
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        if (limite < 1) {
            throw new IllegalArgumentException("El límite de próximas visitas debe ser positivo.");
        }
        return visitaRepository.buscarProximasAprobadasPorAnfitrion(actor.id(), LocalDateTime.now(clock), limite);
    }

    public List<Visita> buscarDentro(Usuario actor) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        return esFuncionario(cuenta)
                ? visitaRepository.buscarDentroPorAnfitrion(cuenta.id()) : visitaRepository.buscarDentro();
    }

    /** Intervalo de días inclusivos. La empresa corresponde a la ficha de la persona. */
    public List<Visita> consultarAgenda(Usuario actor, LocalDate desde, LocalDate hasta,
            Integer empresaId, Integer anfitrionId, Visita.EstadoVisita estado) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        if ("Funcionario de Empresa".equals(cuenta.rol().nombre())) {
            if (anfitrionId != null && !anfitrionId.equals(cuenta.id())) {
                throw new SecurityException("La agenda del funcionario solo incluye sus visitas asignadas.");
            }
            anfitrionId = cuenta.id();
        }
        if (desde == null || hasta == null || hasta.isBefore(desde) || LocalDate.MAX.equals(hasta)) {
            throw new IllegalArgumentException("El rango de la agenda no es válido.");
        }
        return visitaRepository.buscarAgenda(desde.atStartOfDay(), hasta.plusDays(1).atStartOfDay(),
                empresaId, anfitrionId, estado);
    }

    /** Listado para emergencias basado en ingresos abiertos y en el alcance de la cuenta. */
    public List<IngresoAbierto> consultarIngresosAbiertos(Usuario actor, Persona.TipoPersona tipo) {
        autorizacionService.exigirPermiso(actor, "consultar_persona");
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        List<Visita> abiertas = "Funcionario de Empresa".equals(cuenta.rol().nombre())
                ? visitaRepository.buscarDentroPorAnfitrion(cuenta.id()) : visitaRepository.buscarDentro();
        return abiertas.stream()
                .filter(visita -> visita.fechaEntrada() != null
                        && (tipo == null || tipo == visita.persona().tipoPersona()))
                .sorted(Comparator.comparing(Visita::fechaEntrada).reversed().thenComparing(Visita::id))
                .map(visita -> new IngresoAbierto(visita.id(), visita.persona(), visita.fechaEntrada()))
                .toList();
    }

    public record IngresoAbierto(int visitaId, Persona persona, LocalDateTime entradaRegistrada) {}

    public List<MovimientoOperativo> consultarMovimientosDelDia(Usuario actor, LocalDate dia) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        if (dia == null || LocalDate.MAX.equals(dia)) {
            throw new IllegalArgumentException("El día de consulta no es válido.");
        }
        Integer anfitrionId = "Funcionario de Empresa".equals(cuenta.rol().nombre()) ? cuenta.id() : null;
        return visitaRepository.buscarPorMovimientos(dia.atStartOfDay(), dia.plusDays(1).atStartOfDay(), anfitrionId)
                .stream()
                .flatMap(visita -> ExpedienteDigitalService.movimientosDe(visita)
                        .filter(movimiento -> movimiento.fecha().toLocalDate().equals(dia))
                        .map(movimiento -> new MovimientoOperativo(movimiento, visita.persona().empresa())))
                .sorted(Comparator.comparing((MovimientoOperativo fila) -> fila.movimiento().fecha()).reversed()
                        .thenComparing(fila -> fila.movimiento().visitaId())
                        .thenComparing(fila -> fila.movimiento().tipo()))
                .toList();
    }

    public record MovimientoOperativo(ExpedienteDigitalService.Movimiento movimiento, Empresa empresa) {}

    public List<Visita> buscarPorPersona(Usuario actor, int personaId) {
        var cuenta = autorizacionService.exigirPermisoYObtenerCuenta(actor, "consultar_visita");
        if (personaId <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }
        var historial = visitaRepository.buscarPorPersonaId(personaId);
        return esFuncionario(cuenta)
                ? historial.stream().filter(v -> v.funcionarioAnfitrion() != null
                        && cuenta.id().equals(v.funcionarioAnfitrion().id())).toList()
                : historial;
    }

    private static boolean esFuncionario(UsuarioReferencia cuenta) {
        return "Funcionario de Empresa".equals(cuenta.rol().nombre());
    }

    // La bandeja muestra solo las solicitudes pendientes asignadas al actor como anfitrión.
    public List<Visita> buscarPendientesDeAprobacion(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "aprobar_visita");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        return visitaRepository.buscarPendientesDeAprobacionPorFuncionario(actor.id());
    }

    private Visita buscarExistente(int visitaId) {
        if (visitaId <= 0) {
            throw new IllegalArgumentException("El id de la visita debe ser positivo.");
        }
        return visitaRepository.buscarPorId(visitaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la visita con id " + visitaId + "."));
    }

    private void exigirAccesoPermitido(Persona persona) {
        if (persona.estadoAcceso() != Persona.EstadoAcceso.ACTIVO) {
            throw new SecurityException(
                    "No se puede gestionar una visita para una persona con ingreso prohibido.");
        }
    }

    private void exigirInvitadoActivo(Persona persona) {
        Objects.requireNonNull(persona, "El invitado es obligatorio.");
        exigirIdentificadorPersistido(persona.id(), "El invitado");
        if (persona.tipoPersona() != Persona.TipoPersona.INVITADO) {
            throw new IllegalArgumentException("La visita debe corresponder a un invitado.");
        }
        exigirAccesoPermitido(persona);
    }

    private void exigirAnfitrion(Usuario actor, Visita visita) {
        if (!esAnfitrion(actor, visita)) {
            throw new SecurityException("Solo el funcionario anfitrion puede decidir la visita.");
        }
    }

    private static boolean esAnfitrion(Usuario actor, Visita visita) {
        UsuarioReferencia anfitrion = visita.funcionarioAnfitrion();
        return actor.id() != null && anfitrion != null && actor.id().equals(anfitrion.id());
    }

    private void exigirTransicion(Visita visita, Visita.EstadoVisita destino) {
        if (!TransicionesVisita.permite(visita.estado(), destino)) {
            throw new IllegalStateException(
                    "La visita no permite cambiar a " + destino.nombreEnCatalogo() + " desde su estado actual.");
        }
    }

    private void exigirPendienteDeDecision(Visita visita) {
        if (!pendienteDeDecision(visita)) {
            throw new IllegalStateException(
                    "La visita no tiene una solicitud pendiente de decision.");
        }
    }

    private static boolean pendienteDeDecision(Visita visita) {
        return TransicionesVisita.permite(visita.estado(), Visita.EstadoVisita.RECHAZADO);
    }

    private boolean enFechaDeAprobacion(Visita visita) {
        return visita.estado() != Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                || visita.fechaVisitaProgramada().toLocalDate().equals(LocalDate.now(clock));
    }

    private void exigirFuncionarioActivo(UsuarioReferencia funcionario) {
        if (funcionario == null || !funcionario.estaActivo()
                || funcionario.rol() == null
                || !"Funcionario de Empresa".equals(funcionario.rol().nombre())) {
            throw new IllegalArgumentException(
                    "Se requiere un funcionario de empresa activo como anfitrion.");
        }
        exigirIdentificadorPersistido(funcionario.id(), "El funcionario anfitrion");
    }

    private Visita nuevaVersion(
            Visita visita,
            Visita.EstadoVisita estado,
            LocalDateTime fechaEntrada,
            LocalDateTime fechaSalida,
            UsuarioReferencia aprobador) {
        return new Visita(
                visita.id(),
                visita.persona(),
                visita.fechaVisitaProgramada(),
                fechaEntrada,
                fechaSalida,
                estado,
                visita.vehiculoPlaca(),
                visita.funcionarioAnfitrion(),
                aprobador);
    }

    private Visita guardarYAuditar(
            Usuario actor,
            String accion,
            Visita visita,
            Visita.EstadoVisita estadoEsperado) {
        BitacoraAuditoria evento = new BitacoraAuditoria(
                null,
                UsuarioReferencia.desdeUsuario(actor),
                LocalDateTime.now(clock),
                accion,
                "visitas",
                null,
                "Estado nuevo: " + visita.estado().nombreEnCatalogo());
        return visitaRepository.guardarConAuditoria(visita, estadoEsperado, evento);
    }

    private void exigirIdentificadorPersistido(Integer id, String entidad) {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException(entidad + " debe estar guardada.");
        }
    }
}
