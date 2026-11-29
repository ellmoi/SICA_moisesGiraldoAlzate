package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.VisitaRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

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
        if (visita.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                && !visita.fechaVisitaProgramada().toLocalDate()
                        .equals(LocalDateTime.now(clock).toLocalDate())) {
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
        exigirEstado(visita, Visita.EstadoVisita.APROBADO);
        exigirAccesoPermitido(visita.persona());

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
                ingresada, eventoEntrada, eventoCierre);
    }

    // Registra la salida de una visita que permanece en estado Dentro.
    public Visita registrarSalida(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "check_out");
        exigirIdentificadorPersistido(actor.id(), "El usuario");
        Visita visita = buscarExistente(visitaId);
        exigirEstado(visita, Visita.EstadoVisita.DENTRO);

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
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        return buscarExistente(visitaId);
    }

    public List<Visita> buscarTodas(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        return visitaRepository.buscarTodas();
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

    public List<Visita> buscarDentro(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        return visitaRepository.buscarDentro();
    }

    public List<Visita> buscarPorPersona(Usuario actor, int personaId) {
        autorizacionService.exigirPermiso(actor, "consultar_visita");
        if (personaId <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }
        return visitaRepository.buscarPorPersonaId(personaId);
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
        UsuarioReferencia anfitrion = visita.funcionarioAnfitrion();
        if (actor.id() == null || anfitrion == null || !actor.id().equals(anfitrion.id())) {
            throw new SecurityException("Solo el funcionario anfitrion puede decidir la visita.");
        }
    }

    private void exigirEstado(Visita visita, Visita.EstadoVisita esperado) {
        if (visita.estado() != esperado) {
            throw new IllegalStateException(
                    "La visita debe estar en estado " + esperado.nombreEnCatalogo() + ".");
        }
    }

    private void exigirPendienteDeDecision(Visita visita) {
        if (visita.estado() != Visita.EstadoVisita.PENDIENTE_APROBACION
                && visita.estado() != Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO) {
            throw new IllegalStateException(
                    "La visita no tiene una solicitud pendiente de decision.");
        }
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
