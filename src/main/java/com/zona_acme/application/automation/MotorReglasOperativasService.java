package com.zona_acme.application.automation;

import com.zona_acme.application.AlertasAccesoService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Motor modular de reglas operativas verificables sobre servicios reales de SICA.
 * Respeta permisos RBAC, deduplica hallazgos por clave estable y nunca convierte
 * alertas en sanciones automáticas ni clasifica personas como peligrosas.
 */
public final class MotorReglasOperativasService {

    public enum Prioridad {
        ALTA, MEDIA, INFORMATIVA
    }

    public record HallazgoRegla(
            String reglaId,
            String claveUnica,
            String condicion,
            String explicacion,
            Prioridad prioridad,
            String tipoRegistro,
            Integer registroId,
            LocalDateTime fechaEvaluacion,
            Set<String> permisosRequeridos,
            String accionRecomendada) {}

    public interface ReglaOperativa {
        String id();

        Set<String> permisosRequeridos();

        List<HallazgoRegla> evaluar(ContextoEvaluacion ctx);
    }

    public record ContextoEvaluacion(
            Usuario actor,
            Set<String> permisosActor,
            LocalDateTime ahora,
            Duration umbralPermanencia,
            Duration umbralSolicitudAntigua,
            List<Visita> visitas,
            List<Persona> personas,
            List<Incidente> incidentes,
            List<AlertasAccesoService.AlertaPermanencia> permanencias) {}

    private static final Pattern FOTO_LOCAL_VALIDA = Pattern.compile(
            "^classpath:/(?:media/profiles/portrait|avatars/avatar)-(0[1-9]|1[0-9]|2[0-4])\\.(?:jpg|png)$");

    private final AutorizacionService autorizacion;
    private final VisitaService visitasService;
    private final PersonaService personasService;
    private final IncidenteService incidentesService;
    private final AlertasAccesoService alertasService;
    private final List<ReglaOperativa> reglas;
    private final Clock reloj;

    public MotorReglasOperativasService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            PersonaService personasService,
            IncidenteService incidentesService,
            AlertasAccesoService alertasService) {
        this(autorizacion, visitasService, personasService, incidentesService, alertasService, Clock.systemDefaultZone());
    }

    public MotorReglasOperativasService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            PersonaService personasService,
            IncidenteService incidentesService,
            AlertasAccesoService alertasService,
            Clock reloj) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.visitasService = Objects.requireNonNull(visitasService);
        this.personasService = Objects.requireNonNull(personasService);
        this.incidentesService = Objects.requireNonNull(incidentesService);
        this.alertasService = Objects.requireNonNull(alertasService);
        this.reloj = Objects.requireNonNull(reloj);
        this.reglas = construirReglasPorDefecto();
    }

    public List<HallazgoRegla> evaluar(Usuario actor, Duration umbralPermanencia, Duration umbralSolicitudAntigua) {
        Set<String> permisos = autorizacion.permisosDe(actor);
        Duration uPerm = (umbralPermanencia == null || umbralPermanencia.isNegative() || umbralPermanencia.isZero())
                ? Duration.ofHours(8) : umbralPermanencia;
        Duration uSol = (umbralSolicitudAntigua == null || umbralSolicitudAntigua.isNegative() || umbralSolicitudAntigua.isZero())
                ? Duration.ofHours(24) : umbralSolicitudAntigua;

        LocalDateTime ahora = LocalDateTime.now(reloj);
        List<Visita> visitas = permisos.contains("consultar_visita")
                ? visitasService.buscarTodas(actor) : List.of();
        List<Persona> personas = permisos.contains("consultar_persona")
                ? personasService.buscarTodas(actor) : List.of();
        List<Incidente> incidentes = permisos.contains("consultar_incidente")
                ? incidentesService.buscarTodos(actor) : List.of();
        List<AlertasAccesoService.AlertaPermanencia> permanencias = permisos.contains("consultar_visita")
                ? alertasService.consultarPermanenciasProlongadas(actor, uPerm) : List.of();

        ContextoEvaluacion ctx = new ContextoEvaluacion(
                actor, permisos, ahora, uPerm, uSol, visitas, personas, incidentes, permanencias);

        Map<String, HallazgoRegla> deduplicados = new LinkedHashMap<>();
        for (ReglaOperativa regla : reglas) {
            if (!permisos.containsAll(regla.permisosRequeridos())) {
                continue;
            }
            for (HallazgoRegla h : regla.evaluar(ctx)) {
                deduplicados.putIfAbsent(h.claveUnica(), h);
            }
        }
        return deduplicados.values().stream()
                .sorted(Comparator.comparing(HallazgoRegla::prioridad)
                        .thenComparing(HallazgoRegla::reglaId)
                        .thenComparing(h -> h.registroId() == null ? 0 : h.registroId()))
                .toList();
    }

    public List<String> idsReglasRegistradas() {
        return reglas.stream().map(ReglaOperativa::id).toList();
    }

    private List<ReglaOperativa> construirReglasPorDefecto() {
        List<ReglaOperativa> lista = new ArrayList<>();

        // 1. Permanencias prolongadas (reutiliza AlertasAccesoService sin duplicar cálculo)
        lista.add(regla("REG-PERMANENCIA-PROLONGADA", Set.of("consultar_visita"), ctx ->
                ctx.permanencias().stream()
                        .map(a -> new HallazgoRegla(
                                "REG-PERMANENCIA-PROLONGADA",
                                "REG-PERM:" + a.visitaId(),
                                "Ingreso abierto supera " + ctx.umbralPermanencia().toHours() + " h",
                                "La visita #" + a.visitaId() + " registra permanencia abierta de "
                                        + a.permanenciaRegistrada().toHours() + " h "
                                        + (a.permanenciaRegistrada().toMinutes() % 60) + " min (sin salida registrada).",
                                Prioridad.ALTA,
                                "visita",
                                a.visitaId(),
                                ctx.ahora(),
                                Set.of("consultar_visita"),
                                "Verificar con portería si la persona aún se encuentra en el complejo o regularizar salida."))
                        .toList()));

        // 2. Solicitudes demasiado antiguas o pase por olvido de días anteriores
        lista.add(regla("REG-SOLICITUD-ANTIGUA", Set.of("consultar_visita"), ctx -> {
            LocalDate hoy = ctx.ahora().toLocalDate();
            List<HallazgoRegla> res = new ArrayList<>();
            for (Visita v : ctx.visitas()) {
                boolean esPendiente = v.estado() == EstadoVisita.PENDIENTE_APROBACION
                        || v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO;
                if (!esPendiente) {
                    continue;
                }
                if (v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                        && !v.fechaVisitaProgramada().toLocalDate().equals(hoy)) {
                    res.add(new HallazgoRegla(
                            "REG-SOLICITUD-ANTIGUA",
                            "REG-OLVIDO-VENCIDO:" + v.id(),
                            "Pase temporal por olvido fuera del día de solicitud",
                            "La solicitud #" + v.id() + " de " + v.persona().nombre()
                                    + " corresponde a otra fecha y ya no puede aprobarse según la regla del mismo día.",
                            Prioridad.MEDIA,
                            "visita",
                            v.id(),
                            ctx.ahora(),
                            Set.of("consultar_visita"),
                            "Revisar y rechazar o emitir una nueva solicitud vigente si el trabajador requiere ingreso hoy."));
                } else if (Duration.between(v.fechaVisitaProgramada(), ctx.ahora()).compareTo(ctx.umbralSolicitudAntigua()) > 0) {
                    res.add(new HallazgoRegla(
                            "REG-SOLICITUD-ANTIGUA",
                            "REG-SOL-ANTIGUA:" + v.id(),
                            "Solicitud pendiente sin respuesta por más de " + ctx.umbralSolicitudAntigua().toHours() + " h",
                            "La visita #" + v.id() + " para " + v.persona().nombre()
                                    + " permanece pendiente desde " + v.fechaVisitaProgramada() + ".",
                            Prioridad.MEDIA,
                            "visita",
                            v.id(),
                            ctx.ahora(),
                            Set.of("consultar_visita"),
                            "Recordar al funcionario anfitrión decidir aprobar o rechazar la solicitud."));
                }
            }
            return res;
        }));

        // 3. Credenciales / visitas aprobadas próximas a vencer o expiradas sin uso
        lista.add(regla("REG-CREDENCIAL-VIGENCIA", Set.of("consultar_visita"), ctx -> {
            List<HallazgoRegla> res = new ArrayList<>();
            for (Visita v : ctx.visitas()) {
                if (v.estado() == EstadoVisita.EXPIRADO) {
                    res.add(new HallazgoRegla(
                            "REG-CREDENCIAL-VIGENCIA",
                            "REG-CRED-EXP:" + v.id(),
                            "Credencial de visita en estado Expirado",
                            "La visita #" + v.id() + " (" + v.persona().nombre() + ") figura expirada.",
                            Prioridad.INFORMATIVA,
                            "visita",
                            v.id(),
                            ctx.ahora(),
                            Set.of("consultar_visita"),
                            "Generar un nuevo prerregistro si el visitante requiere reprogramación."));
                } else if (v.estado() == EstadoVisita.APROBADO && v.fechaEntrada() == null) {
                    Duration diferencia = Duration.between(ctx.ahora(), v.fechaVisitaProgramada());
                    if (diferencia.isNegative() && diferencia.abs().toHours() >= 12) {
                        res.add(new HallazgoRegla(
                                "REG-CREDENCIAL-VIGENCIA",
                                "REG-CRED-ATRASADA:" + v.id(),
                                "Visita aprobada vencida sin ingreso registrado",
                                "La visita aprobada #" + v.id() + " (" + v.persona().nombre()
                                        + ") estaba programada para " + v.fechaVisitaProgramada() + " sin entrada.",
                                Prioridad.MEDIA,
                                "visita",
                                v.id(),
                                ctx.ahora(),
                                Set.of("consultar_visita"),
                                "Confirmar con el anfitrión si la visita fue cancelada o reprogramada."));
                    } else if (!diferencia.isNegative() && diferencia.toHours() <= 2) {
                        res.add(new HallazgoRegla(
                                "REG-CREDENCIAL-VIGENCIA",
                                "REG-CRED-PROX:" + v.id(),
                                "Visita aprobada próxima a su horario programado (<= 2 h)",
                                "La visita #" + v.id() + " (" + v.persona().nombre()
                                        + ") está próxima a iniciar (" + v.fechaVisitaProgramada() + ").",
                                Prioridad.INFORMATIVA,
                                "visita",
                                v.id(),
                                ctx.ahora(),
                                Set.of("consultar_visita"),
                                "Preparar verificación en Portería Inteligente por documento o código QR."));
                    }
                }
            }
            return res;
        }));

        // 4. Visitas inconsistentes o con persona restringida
        lista.add(regla("REG-VISITA-INCONSISTENTE", Set.of("consultar_visita"), ctx -> {
            List<HallazgoRegla> res = new ArrayList<>();
            for (Visita v : ctx.visitas()) {
                if ((v.estado() == EstadoVisita.APROBADO || v.estado() == EstadoVisita.DENTRO)
                        && v.persona().estadoAcceso() == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO) {
                    res.add(new HallazgoRegla(
                            "REG-VISITA-INCONSISTENTE",
                            "REG-VIS-PROHIBIDA:" + v.id(),
                            "Visita activa/aprobada asociada a persona con prohibición de ingreso",
                            "La visita #" + v.id() + " está en estado " + v.estado().nombreEnCatalogo()
                                    + " pero " + v.persona().nombre() + " tiene prohibición vigente.",
                            Prioridad.ALTA,
                            "visita",
                            v.id(),
                            ctx.ahora(),
                            Set.of("consultar_visita"),
                            "Escalar a Supervisión de Seguridad; SICA bloquea automáticamente nuevos ingresos."));
                }
                if ((v.estado() == EstadoVisita.PENDIENTE_APROBACION
                        || v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                        && v.funcionarioAnfitrion() == null) {
                    res.add(new HallazgoRegla(
                            "REG-VISITA-INCONSISTENTE",
                            "REG-VIS-SIN-ANF:" + v.id(),
                            "Solicitud pendiente sin funcionario anfitrión asignado",
                            "La solicitud #" + v.id() + " no tiene funcionario anfitrión asignado para su decisión.",
                            Prioridad.ALTA,
                            "visita",
                            v.id(),
                            ctx.ahora(),
                            Set.of("consultar_visita"),
                            "Revisar el registro con Administración o registrar una solicitud con anfitrión válido."));
                }
            }
            return res;
        }));

        // 5. Referencias fotográficas inválidas o no locales
        lista.add(regla("REG-FOTO-INVALIDA", Set.of("consultar_persona"), ctx ->
                ctx.personas().stream()
                        .filter(p -> p.urlFoto() != null && !p.urlFoto().isBlank()
                                && !FOTO_LOCAL_VALIDA.matcher(p.urlFoto().trim()).matches())
                        .map(p -> new HallazgoRegla(
                                "REG-FOTO-INVALIDA",
                                "REG-FOTO:" + p.id(),
                                "Referencia fotográfica fuera de la lista blanca local",
                                "La persona #" + p.id() + " (" + p.nombre()
                                        + ") tiene una referencia de foto no local; la interfaz usará monograma seguro.",
                                Prioridad.INFORMATIVA,
                                "persona",
                                p.id(),
                                ctx.ahora(),
                                Set.of("consultar_persona"),
                                "Actualizar la referencia fotográfica desde Personas hacia un recurso autorizado."))
                        .toList()));

        // 6. Incidentes recientes registrados (últimas 48 h)
        lista.add(regla("REG-INCIDENTE-RECIENTE", Set.of("consultar_incidente"), ctx -> {
            LocalDateTime corte = ctx.ahora().minusHours(48);
            return ctx.incidentes().stream()
                    .filter(i -> !i.fecha().isBefore(corte))
                    .map(i -> new HallazgoRegla(
                            "REG-INCIDENTE-RECIENTE",
                            "REG-INC:" + i.id(),
                            "Incidente registrado en las últimas 48 horas",
                            "Incidente #" + i.id() + " en visita #" + i.visita().id() + ": " + i.descripcion(),
                            Prioridad.ALTA,
                            "incidente",
                            i.id(),
                            ctx.ahora(),
                            Set.of("consultar_incidente"),
                            "Revisar detalle del incidente y documentar seguimiento en el relevo o reporte operativo."))
                    .toList();
        }));

        return List.copyOf(lista);
    }

    private static ReglaOperativa regla(
            String id, Set<String> permisos, java.util.function.Function<ContextoEvaluacion, List<HallazgoRegla>> fn) {
        return new ReglaOperativa() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public Set<String> permisosRequeridos() {
                return permisos;
            }

            @Override
            public List<HallazgoRegla> evaluar(ContextoEvaluacion ctx) {
                return fn.apply(ctx);
            }
        };
    }
}
