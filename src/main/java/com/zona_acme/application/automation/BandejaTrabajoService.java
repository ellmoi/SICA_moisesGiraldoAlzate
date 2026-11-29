package com.zona_acme.application.automation;

import com.zona_acme.application.AlertasAccesoService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Genera una bandeja operativa personalizada a partir de registros reales y permisos vigentes.
 * Respeta estrictamente el alcance por anfitrión y nunca inventa tareas ficticias.
 */
public final class BandejaTrabajoService {

    public enum TipoElemento {
        SOLICITUD_PENDIENTE,
        VISITA_PROXIMA,
        ALERTA_PERMANENCIA,
        INCIDENTE_RECIENTE,
        INGRESO_ABIERTO_RELEVO
    }

    public enum Prioridad {
        ALTA, MEDIA, NORMAL
    }

    public record ElementoBandeja(
            String clave,
            TipoElemento tipo,
            Prioridad prioridad,
            String titulo,
            String detalle,
            LocalDateTime fechaReferencia,
            String entidad,
            Integer registroId) {}

    private final AutorizacionService autorizacion;
    private final VisitaService visitasService;
    private final IncidenteService incidentesService;
    private final AlertasAccesoService alertasService;
    private final Clock reloj;

    public BandejaTrabajoService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            IncidenteService incidentesService,
            AlertasAccesoService alertasService) {
        this(autorizacion, visitasService, incidentesService, alertasService, Clock.systemDefaultZone());
    }

    public BandejaTrabajoService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            IncidenteService incidentesService,
            AlertasAccesoService alertasService,
            Clock reloj) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.visitasService = Objects.requireNonNull(visitasService);
        this.incidentesService = Objects.requireNonNull(incidentesService);
        this.alertasService = Objects.requireNonNull(alertasService);
        this.reloj = Objects.requireNonNull(reloj);
    }

    public List<ElementoBandeja> consultar(Usuario actor) {
        Set<String> permisos = autorizacion.permisosDe(actor);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        Map<String, ElementoBandeja> elementos = new LinkedHashMap<>();

        // 1. Solicitudes pendientes asignadas como anfitrión
        if (permisos.contains("aprobar_visita")) {
            for (Visita v : visitasService.buscarPendientesDeAprobacion(actor)) {
                elementos.putIfAbsent("SOL:" + v.id(), new ElementoBandeja(
                        "SOL:" + v.id(),
                        TipoElemento.SOLICITUD_PENDIENTE,
                        Prioridad.ALTA,
                        "Decidir solicitud #" + v.id() + " · " + v.persona().nombre(),
                        v.estado().nombreEnCatalogo() + " · Doc. " + v.persona().documentoIdentidad(),
                        v.fechaVisitaProgramada(),
                        "visita",
                        v.id()));
            }
        }

        // 2. Alertas activas de permanencia prolongada (>= 4 h)
        if (permisos.contains("consultar_visita")) {
            for (AlertasAccesoService.AlertaPermanencia a :
                    alertasService.consultarPermanenciasProlongadas(actor, Duration.ofHours(4))) {
                elementos.putIfAbsent("ALT:" + a.visitaId(), new ElementoBandeja(
                        "ALT:" + a.visitaId(),
                        TipoElemento.ALERTA_PERMANENCIA,
                        Prioridad.ALTA,
                        "Permanencia prolongada · Visita #" + a.visitaId(),
                        "Ingreso abierto de " + a.permanenciaRegistrada().toHours() + " h "
                                + (a.permanenciaRegistrada().toMinutes() % 60) + " min.",
                        a.entradaRegistrada(),
                        "visita",
                        a.visitaId()));
            }

            // 3. Visitas aprobadas próximas (siguientes 48 h)
            LocalDateTime limiteProx = ahora.plusHours(48);
            List<Visita> visitas = visitasService.buscarTodas(actor);
            visitas.stream()
                    .filter(v -> v.estado() == EstadoVisita.APROBADO)
                    .filter(v -> !v.fechaVisitaProgramada().isBefore(ahora.minusHours(2))
                            && !v.fechaVisitaProgramada().isAfter(limiteProx))
                    .limit(10)
                    .forEach(v -> elementos.putIfAbsent("PROX:" + v.id(), new ElementoBandeja(
                            "PROX:" + v.id(),
                            TipoElemento.VISITA_PROXIMA,
                            Prioridad.NORMAL,
                            "Visita próxima #" + v.id() + " · " + v.persona().nombre(),
                            "Programada: " + v.fechaVisitaProgramada() + " · Doc. " + v.persona().documentoIdentidad(),
                            v.fechaVisitaProgramada(),
                            "visita",
                            v.id())));

            // 4. Ingresos abiertos relevantes para relevo (Guarda / Supervisor)
            String rol = actor.rol().nombre();
            if ("Guarda de Seguridad".equals(rol) || "Supervisor de Seguridad".equals(rol)) {
                visitas.stream()
                        .filter(v -> v.estado() == EstadoVisita.DENTRO)
                        .limit(8)
                        .forEach(v -> elementos.putIfAbsent("REL:" + v.id(), new ElementoBandeja(
                                "REL:" + v.id(),
                                TipoElemento.INGRESO_ABIERTO_RELEVO,
                                Prioridad.MEDIA,
                                "Ingreso abierto para relevo · " + v.persona().nombre(),
                                "Visita #" + v.id() + " · Entrada: " + v.fechaEntrada(),
                                v.fechaEntrada() != null ? v.fechaEntrada() : v.fechaVisitaProgramada(),
                                "visita",
                                v.id())));
            }
        }

        // 5. Incidentes recientes (últimas 48 h)
        if (permisos.contains("consultar_incidente")) {
            LocalDateTime corte = ahora.minusHours(48);
            for (Incidente inc : incidentesService.buscarTodos(actor)) {
                if (!inc.fecha().isBefore(corte)) {
                    elementos.putIfAbsent("INC:" + inc.id(), new ElementoBandeja(
                            "INC:" + inc.id(),
                            TipoElemento.INCIDENTE_RECIENTE,
                            Prioridad.ALTA,
                            "Incidente #" + inc.id() + " (Visita #" + inc.visita().id() + ")",
                            inc.descripcion(),
                            inc.fecha(),
                            "incidente",
                            inc.id()));
                }
            }
        }

        List<ElementoBandeja> resultado = new ArrayList<>(elementos.values());
        resultado.sort(Comparator.comparing(ElementoBandeja::prioridad)
                .thenComparing(ElementoBandeja::fechaReferencia, Comparator.nullsLast(Comparator.reverseOrder())));
        return List.copyOf(resultado);
    }
}
