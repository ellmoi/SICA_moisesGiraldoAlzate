package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.IncidenteRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Vincula los incidentes a sus visitas y controla quién puede registrarlos o consultarlos. */
public final class IncidenteService {
    private final IncidenteRepository incidenteRepository;
    private final VisitaRepository visitaRepository;
    private final AutorizacionService autorizacionService;
    private final Clock clock;

    public IncidenteService(
            IncidenteRepository incidenteRepository,
            VisitaRepository visitaRepository,
            AutorizacionService autorizacionService) {
        this(
                incidenteRepository,
                visitaRepository,
                autorizacionService,
                Clock.systemDefaultZone());
    }

    IncidenteService(
            IncidenteRepository incidenteRepository,
            VisitaRepository visitaRepository,
            AutorizacionService autorizacionService,
            Clock clock) {
        this.incidenteRepository = Objects.requireNonNull(incidenteRepository);
        this.visitaRepository = Objects.requireNonNull(visitaRepository);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.clock = Objects.requireNonNull(clock);
    }

    public Incidente registrar(Usuario actor, int visitaId, String descripcion) {
        autorizacionService.exigirPermiso(actor, "registrar_incidente");
        exigirUsuarioPersistido(actor);
        Visita visita = buscarVisita(visitaId);
        LocalDateTime fecha = LocalDateTime.now(clock);
        Incidente nuevo = new Incidente(
                null,
                visita,
                UsuarioReferencia.desdeUsuario(actor),
                fecha,
                descripcion);
        BitacoraAuditoria evento = new BitacoraAuditoria(
                null,
                UsuarioReferencia.desdeUsuario(actor),
                fecha,
                "REGISTRO_INCIDENTE",
                "incidentes",
                null,
                "Visita: " + visita.id());
        return incidenteRepository.guardarConAuditoria(nuevo, evento);
    }

    public Incidente buscarPorId(Usuario actor, int incidenteId) {
        autorizacionService.exigirPermiso(actor, "consultar_incidente");
        if (incidenteId <= 0) {
            throw new IllegalArgumentException("El id del incidente debe ser positivo.");
        }
        return incidenteRepository.buscarPorId(incidenteId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el incidente con id " + incidenteId + "."));
    }

    public List<Incidente> buscarPorVisita(Usuario actor, int visitaId) {
        autorizacionService.exigirPermiso(actor, "consultar_incidente");
        buscarVisita(visitaId);
        return incidenteRepository.buscarPorVisitaId(visitaId);
    }

    public List<Incidente> buscarTodos(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_incidente");
        return incidenteRepository.buscarTodos();
    }

    private Visita buscarVisita(int visitaId) {
        if (visitaId <= 0) {
            throw new IllegalArgumentException("El id de la visita debe ser positivo.");
        }
        return visitaRepository.buscarPorId(visitaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la visita con id " + visitaId + "."));
    }

    private void exigirUsuarioPersistido(Usuario actor) {
        if (actor.id() == null || actor.id() <= 0) {
            throw new IllegalArgumentException("El usuario que reporta debe estar guardado.");
        }
    }
}
