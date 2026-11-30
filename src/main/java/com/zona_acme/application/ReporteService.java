package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.IncidenteRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Reúne datos operativos y eventos de auditoría para los rangos de fechas solicitados. */
public final class ReporteService {
    private final VisitaRepository visitaRepository;
    private final IncidenteRepository incidenteRepository;
    private final BitacoraAuditoriaRepository bitacoraRepository;
    private final AutorizacionService autorizacionService;
    private final Clock clock;

    public ReporteService(
            VisitaRepository visitaRepository,
            IncidenteRepository incidenteRepository,
            BitacoraAuditoriaRepository bitacoraRepository,
            AutorizacionService autorizacionService) {
        this(
                visitaRepository,
                incidenteRepository,
                bitacoraRepository,
                autorizacionService,
                Clock.systemDefaultZone());
    }

    ReporteService(
            VisitaRepository visitaRepository,
            IncidenteRepository incidenteRepository,
            BitacoraAuditoriaRepository bitacoraRepository,
            AutorizacionService autorizacionService,
            Clock clock) {
        this.visitaRepository = Objects.requireNonNull(visitaRepository);
        this.incidenteRepository = Objects.requireNonNull(incidenteRepository);
        this.bitacoraRepository = Objects.requireNonNull(bitacoraRepository);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.clock = Objects.requireNonNull(clock);
    }

    public ReporteOperativo generarReporteOperativo(
            Usuario actor, LocalDateTime desde, LocalDateTime hasta) {
        return generarReporteOperativo(actor, desde, hasta, null);
    }

    public ReporteOperativo generarReporteOperativo(
            Usuario actor, LocalDateTime desde, LocalDateTime hasta, Integer empresaId) {
        autorizacionService.exigirPermiso(actor, "generar_reporte");
        validarRango(desde, hasta);
        exigirUsuarioPersistido(actor);
        if (empresaId != null && empresaId <= 0) {
            throw new IllegalArgumentException("El id de empresa debe ser positivo.");
        }

        ReporteOperativo reporte = new ReporteOperativo(
                desde,
                hasta,
                empresaId == null ? visitaRepository.buscarEntreFechas(desde, hasta)
                        : visitaRepository.buscarEntreFechasPorEmpresa(desde, hasta, empresaId),
                empresaId == null ? incidenteRepository.buscarEntreFechas(desde, hasta)
                        : incidenteRepository.buscarEntreFechasPorEmpresa(desde, hasta, empresaId));
        registrarGeneracion(actor, "GENERACION_REPORTE_OPERATIVO", desde, hasta, empresaId);
        return reporte;
    }

    public List<BitacoraAuditoria> generarReporteAuditoria(
            Usuario actor, LocalDateTime desde, LocalDateTime hasta) {
        autorizacionService.exigirPermiso(actor, "generar_reporte_auditoria");
        validarRango(desde, hasta);
        exigirUsuarioPersistido(actor);

        List<BitacoraAuditoria> eventos = bitacoraRepository.buscarEntreFechas(desde, hasta);
        registrarGeneracion(actor, "CONSULTA_REPORTE_AUDITORIA", desde, hasta, null);
        return eventos;
    }

    private void registrarGeneracion(
            Usuario actor, String accion, LocalDateTime desde, LocalDateTime hasta, Integer empresaId) {
        bitacoraRepository.registrar(new BitacoraAuditoria(
                null,
                UsuarioReferencia.desdeUsuario(actor),
                LocalDateTime.now(clock),
                accion,
                "reportes",
                null,
                "Rango consultado: " + desde + " a " + hasta
                        + (empresaId == null ? "" : "; empresa: " + empresaId)));
    }

    private static void validarRango(LocalDateTime desde, LocalDateTime hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new IllegalArgumentException("El rango de fechas no es valido.");
        }
    }

    private void exigirUsuarioPersistido(Usuario actor) {
        if (actor.id() == null || actor.id() <= 0) {
            throw new IllegalArgumentException("El usuario debe estar guardado.");
        }
    }

    public record ReporteOperativo(
            LocalDateTime desde,
            LocalDateTime hasta,
            List<Visita> visitas,
            List<Incidente> incidentes) {

        public ReporteOperativo {
            validarRango(desde, hasta);
            visitas = List.copyOf(visitas);
            incidentes = List.copyOf(incidentes);
        }
    }
}
