package com.zona_acme.application.automation;

import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Asistente local de consultas predefinidas basado estrictamente en reglas deterministas
 * (NO utiliza modelos de inteligencia artificial generativa).
 *
 * <p>Garantías de seguridad:
 * <ul>
 *   <li>Consulta exclusivamente servicios autorizados de SICA verificando RBAC vigente.</li>
 *   <li>No genera SQL dinámico ni envía información a servicios externos.</li>
 *   <li>Es estrictamente de solo lectura: jamás modifica registros.</li>
 * </ul>
 */
public final class AsistenteConsultasService {

    public enum Intencion {
        INGRESOS_ABIERTOS,
        SOLICITUDES_PENDIENTES,
        ENTRADAS_HOY,
        SALIDAS_HOY,
        EMPRESA_MAS_VISITAS,
        INCIDENTES_PERIODO,
        CREDENCIALES_PROXIMAS_VENCER,
        PROMEDIO_PERMANENCIA,
        NO_RECONOCIDA
    }

    public record RespuestaAsistente(
            Intencion intencion,
            String respuesta,
            String fuenteVerificada,
            boolean esAsistenteBasadoEnReglas) {}

    public static final List<String> CONSULTAS_SUGERIDAS = List.of(
            "¿Cuántas personas tienen ingresos abiertos?",
            "¿Cuántas solicitudes están pendientes?",
            "¿Cuántas entradas se registraron hoy?",
            "¿Cuántas salidas se registraron hoy?",
            "¿Qué empresa registró más visitas?",
            "¿Cuántos incidentes existen registrados?",
            "¿Qué credenciales están próximas a vencer?",
            "¿Cuál es el promedio de permanencia registrada?");

    private final AutorizacionService autorizacion;
    private final VisitaService visitasService;
    private final IncidenteService incidentesService;
    private final AnalisisEstadisticoService estadisticasService;
    private final Clock reloj;

    public AsistenteConsultasService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            IncidenteService incidentesService,
            AnalisisEstadisticoService estadisticasService) {
        this(autorizacion, visitasService, incidentesService, estadisticasService, Clock.systemDefaultZone());
    }

    public AsistenteConsultasService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            IncidenteService incidentesService,
            AnalisisEstadisticoService estadisticasService,
            Clock reloj) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.visitasService = Objects.requireNonNull(visitasService);
        this.incidentesService = Objects.requireNonNull(incidentesService);
        this.estadisticasService = Objects.requireNonNull(estadisticasService);
        this.reloj = Objects.requireNonNull(reloj);
    }

    public RespuestaAsistente responder(Usuario actor, String pregunta) {
        Set<String> permisos = autorizacion.permisosDe(actor);
        String norm = normalizar(pregunta);
        if (norm.isEmpty()) {
            return new RespuestaAsistente(
                    Intencion.NO_RECONOCIDA,
                    "Escribe una consulta operativa o selecciona una pregunta sugerida. "
                            + "Este asistente funciona por reglas locales sobre los servicios autorizados de SICA.",
                    "Asistente basado en reglas (sin IA generativa)",
                    true);
        }

        if (contieneAlguno(norm, "ingreso abierto", "ingresos abiertos", "dentro", "ocupacion")) {
            exigir(permisos, "consultar_visita");
            var abiertos = visitasService.consultarIngresosAbiertos(actor, null);
            return new RespuestaAsistente(
                    Intencion.INGRESOS_ABIERTOS,
                    "Actualmente existen " + abiertos.size() + " ingreso(s) abierto(s) registrado(s) en SICA "
                            + "(refleja entradas sin salida registrada, no ubicación física verificada).",
                    "VisitaService.consultarIngresosAbiertos",
                    true);
        }

        if (contieneAlguno(norm, "solicitud", "solicitudes", "pendiente", "pendientes")) {
            exigir(permisos, "consultar_visita");
            List<Visita> pendientes = permisos.contains("aprobar_visita")
                    && "Funcionario de Empresa".equals(actor.rol().nombre())
                    ? visitasService.buscarPendientesDeAprobacion(actor)
                    : visitasService.buscarTodas(actor).stream()
                            .filter(v -> v.estado() == EstadoVisita.PENDIENTE_APROBACION
                                    || v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                            .toList();
            return new RespuestaAsistente(
                    Intencion.SOLICITUDES_PENDIENTES,
                    "Hay " + pendientes.size() + " solicitud(es) pendiente(s) de aprobación dentro de tu alcance autorizado.",
                    "VisitaService",
                    true);
        }

        if (contieneAlguno(norm, "entrada", "entradas") && contieneAlguno(norm, "hoy", "dia", "jornada")) {
            exigir(permisos, "consultar_visita");
            LocalDate hoy = LocalDate.now(reloj);
            long total = visitasService.buscarTodas(actor).stream()
                    .filter(v -> v.fechaEntrada() != null && v.fechaEntrada().toLocalDate().equals(hoy))
                    .count();
            return new RespuestaAsistente(
                    Intencion.ENTRADAS_HOY,
                    "Hoy (" + hoy + ") se registraron " + total + " entrada(s) en el ámbito autorizado para tu cuenta.",
                    "VisitaService.buscarTodas",
                    true);
        }

        if (contieneAlguno(norm, "salida", "salidas") && contieneAlguno(norm, "hoy", "dia", "jornada")) {
            exigir(permisos, "consultar_visita");
            LocalDate hoy = LocalDate.now(reloj);
            long total = visitasService.buscarTodas(actor).stream()
                    .filter(v -> v.fechaSalida() != null && v.estado() == EstadoVisita.FUERA
                            && v.fechaSalida().toLocalDate().equals(hoy))
                    .count();
            return new RespuestaAsistente(
                    Intencion.SALIDAS_HOY,
                    "Hoy (" + hoy + ") se registraron " + total + " salida(s) normal(es) en tu ámbito autorizado.",
                    "VisitaService.buscarTodas",
                    true);
        }

        if (contieneAlguno(norm, "empresa") && contieneAlguno(norm, "mas visita", "mayor actividad", "mas visitas")) {
            exigir(permisos, "consultar_visita");
            var resumen = estadisticasService.calcularResumen(actor);
            if (resumen.empresasConMayorActividad().isEmpty()) {
                return new RespuestaAsistente(
                        Intencion.EMPRESA_MAS_VISITAS,
                        "No hay visitas persistidas para determinar la empresa con mayor actividad.",
                        "AnalisisEstadisticoService",
                        true);
            }
            var top = resumen.empresasConMayorActividad().getFirst();
            return new RespuestaAsistente(
                    Intencion.EMPRESA_MAS_VISITAS,
                    "La empresa con más visitas registradas es " + top.empresa() + " con "
                            + top.totalVisitas() + " visita(s) (" + top.ingresosAbiertos() + " ingreso(s) abierto(s)).",
                    "AnalisisEstadisticoService.calcularResumen",
                    true);
        }

        if (contieneAlguno(norm, "incidente", "incidentes")) {
            exigir(permisos, "consultar_incidente");
            var todos = incidentesService.buscarTodos(actor);
            LocalDate hoy = LocalDate.now(reloj);
            long hoyCount = todos.stream().filter(i -> i.fecha().toLocalDate().equals(hoy)).count();
            return new RespuestaAsistente(
                    Intencion.INCIDENTES_PERIODO,
                    "Existen " + todos.size() + " incidente(s) registrado(s) en total (" + hoyCount + " el día de hoy).",
                    "IncidenteService.buscarTodos",
                    true);
        }

        if (contieneAlguno(norm, "credencial", "credenciales", "carne", "vencer", "vencimiento", "expira")) {
            exigir(permisos, "consultar_visita");
            LocalDateTime ahora = LocalDateTime.now(reloj);
            LocalDateTime en24h = ahora.plusHours(24);
            long proximas = visitasService.buscarTodas(actor).stream()
                    .filter(v -> v.estado() == EstadoVisita.APROBADO && v.fechaEntrada() == null)
                    .filter(v -> !v.fechaVisitaProgramada().isBefore(ahora)
                            && !v.fechaVisitaProgramada().isAfter(en24h))
                    .count();
            return new RespuestaAsistente(
                    Intencion.CREDENCIALES_PROXIMAS_VENCER,
                    "Hay " + proximas + " credencial(es) de visita aprobada(s) programada(s) en las próximas 24 h. "
                            + "Nota: los carnés físicos no tienen tabla independiente de vencimiento en el esquema actual.",
                    "VisitaService.buscarTodas",
                    true);
        }

        if (contieneAlguno(norm, "permanencia", "promedio", "duracion", "tiempo")) {
            exigir(permisos, "consultar_visita");
            var resumen = estadisticasService.calcularResumen(actor);
            String msg = resumen.promedioPermanenciaRegistradaMinutos().isPresent()
                    ? String.format(Locale.US,
                            "El promedio de permanencia registrada en visitas finalizadas es %.1f minutos (%s).",
                            resumen.promedioPermanenciaRegistradaMinutos().getAsDouble(),
                            resumen.notaPermanencia())
                    : "Aún no hay visitas finalizadas normalmente (Fuera) para calcular el promedio de permanencia.";
            return new RespuestaAsistente(
                    Intencion.PROMEDIO_PERMANENCIA, msg, "AnalisisEstadisticoService.calcularResumen", true);
        }

        return new RespuestaAsistente(
                Intencion.NO_RECONOCIDA,
                "No reconocí esa consulta en el catálogo predefinido. Prueba preguntas sobre ingresos abiertos, "
                        + "solicitudes pendientes, entradas/salidas de hoy, empresa con más visitas, incidentes, "
                        + "credenciales próximas o promedio de permanencia.",
                "Asistente basado en reglas (sin IA generativa)",
                true);
    }

    private static void exigir(Set<String> permisos, String requerido) {
        if (!permisos.contains(requerido)) {
            throw new SecurityException("Acceso denegado: tu cuenta no tiene el permiso '" + requerido + "'.");
        }
    }

    private static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        String sinAcentos = Normalizer.normalize(texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "");
        return sinAcentos.toLowerCase(Locale.ROOT).trim();
    }

    private static boolean contieneAlguno(String texto, String... claves) {
        for (String c : claves) {
            if (texto.contains(c)) {
                return true;
            }
        }
        return false;
    }
}
