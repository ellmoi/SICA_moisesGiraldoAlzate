package com.zona_acme.application.automation;

import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.ReporteService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.temporal.WeekFields;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.TreeMap;

/**
 * Servicio autorizado de análisis estadístico descriptivo y comparación de periodos
 * sobre registros persistidos en MySQL.
 *
 * <p>Principios de integridad analítica:
 * <ul>
 *   <li>Nunca inventa cifras ni extrapola predicciones como hechos observados.</li>
 *   <li>La permanencia registrada refleja exclusivamente el intervalo entrada-salida en SICA,
 *       nunca horas laborales.</li>
 *   <li>Las estadísticas son exclusivamente informativas y jamás sancionan personas.</li>
 * </ul>
 */
public final class AnalisisEstadisticoService {

    public enum TipoComparacion {
        HOY_VS_AYER,
        SEMANA_ACTUAL_VS_ANTERIOR,
        MES_ACTUAL_VS_ANTERIOR
    }

    public record ActividadEmpresa(String empresa, long totalVisitas, long ingresosAbiertos) {}

    public record ResumenEstadistico(
            LocalDateTime fechaCalculo,
            int totalVisitasAnalizadas,
            Map<Integer, Long> entradasPorHora,
            Map<Integer, Long> salidasPorHora,
            Map<LocalDate, Long> actividadPorDia,
            Map<String, Long> actividadSemanal,
            Map<YearMonth, Long> actividadMensual,
            List<ActividadEmpresa> empresasConMayorActividad,
            OptionalDouble promedioPermanenciaRegistradaMinutos,
            String notaPermanencia,
            Map<EstadoVisita, Long> distribucionPorEstado,
            OptionalDouble tiempoRespuestaSolicitudesMinutos,
            String notaTiempoRespuesta,
            long totalSalidasOlvidadas,
            double porcentajeSalidasOlvidadas,
            Map<String, Long> movimientosPorOperador,
            long totalIncidentes) {}

    public record MetricaComparada(
            String nombre,
            long valorActual,
            long valorAnterior,
            long variacionAbsoluta,
            Double variacionPorcentual,
            boolean baseCero) {}

    public record ComparacionPeriodos(
            String titulo,
            LocalDate desdeActual,
            LocalDate hastaActual,
            boolean periodoActualParcial,
            LocalDate desdeAnterior,
            LocalDate hastaAnterior,
            List<MetricaComparada> metricas) {}

    private final AutorizacionService autorizacion;
    private final VisitaService visitasService;
    private final IncidenteService incidentesService;
    private final ReporteService reporteService;
    private final Clock reloj;

    public AnalisisEstadisticoService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            IncidenteService incidentesService,
            ReporteService reporteService) {
        this(autorizacion, visitasService, incidentesService, reporteService, Clock.systemDefaultZone());
    }

    public AnalisisEstadisticoService(
            AutorizacionService autorizacion,
            VisitaService visitasService,
            IncidenteService incidentesService,
            ReporteService reporteService,
            Clock reloj) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.visitasService = Objects.requireNonNull(visitasService);
        this.incidentesService = Objects.requireNonNull(incidentesService);
        this.reporteService = reporteService;
        this.reloj = Objects.requireNonNull(reloj);
    }

    public ResumenEstadistico calcularResumen(Usuario actor) {
        Set<String> permisos = autorizacion.permisosDe(actor);
        if (!permisos.contains("consultar_visita")) {
            throw new SecurityException("Acceso denegado: se requiere el permiso 'consultar_visita'.");
        }
        LocalDateTime ahora = LocalDateTime.now(reloj);
        List<Visita> visitas = visitasService.buscarTodas(actor);
        List<Incidente> incidentes = permisos.contains("consultar_incidente")
                ? incidentesService.buscarTodos(actor) : List.of();

        Map<Integer, Long> entradasHora = new TreeMap<>();
        Map<Integer, Long> salidasHora = new TreeMap<>();
        for (int h = 0; h < 24; h++) {
            entradasHora.put(h, 0L);
            salidasHora.put(h, 0L);
        }
        Map<LocalDate, Long> porDia = new TreeMap<>();
        Map<String, Long> porSemana = new TreeMap<>();
        Map<YearMonth, Long> porMes = new TreeMap<>();
        Map<EstadoVisita, Long> porEstado = new EnumMap<>(EstadoVisita.class);
        Map<String, long[]> porEmpresa = new LinkedHashMap<>();

        long conEntrada = 0;
        long salidasOlvidadas = 0;
        long sumaMinutosPermanencia = 0;
        long conteoPermanenciaNormal = 0;
        WeekFields wf = WeekFields.ISO;

        for (Visita v : visitas) {
            porEstado.merge(v.estado(), 1L, Long::sum);
            String emp = v.persona().empresa() == null ? "Sin empresa" : v.persona().empresa().nombre();
            long[] acc = porEmpresa.computeIfAbsent(emp, k -> new long[2]);
            acc[0]++;
            if (v.estado() == EstadoVisita.DENTRO) {
                acc[1]++;
            }

            LocalDate fechaRef = v.fechaEntrada() != null
                    ? v.fechaEntrada().toLocalDate()
                    : v.fechaVisitaProgramada().toLocalDate();
            porDia.merge(fechaRef, 1L, Long::sum);
            int weekYear = fechaRef.get(wf.weekBasedYear());
            int weekNum = fechaRef.get(wf.weekOfWeekBasedYear());
            porSemana.merge(String.format("%d-W%02d", weekYear, weekNum), 1L, Long::sum);
            porMes.merge(YearMonth.from(fechaRef), 1L, Long::sum);

            if (v.fechaEntrada() != null) {
                conEntrada++;
                entradasHora.merge(v.fechaEntrada().getHour(), 1L, Long::sum);
            }
            if (v.fechaSalida() != null && v.estado() == EstadoVisita.FUERA) {
                salidasHora.merge(v.fechaSalida().getHour(), 1L, Long::sum);
                if (v.fechaEntrada() != null) {
                    long mins = Duration.between(v.fechaEntrada(), v.fechaSalida()).toMinutes();
                    if (mins >= 0) {
                        sumaMinutosPermanencia += mins;
                        conteoPermanenciaNormal++;
                    }
                }
            }
            if (v.estado() == EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA) {
                salidasOlvidadas++;
            }
        }

        List<ActividadEmpresa> topEmpresas = porEmpresa.entrySet().stream()
                .map(e -> new ActividadEmpresa(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .sorted(Comparator.comparingLong(ActividadEmpresa::totalVisitas).reversed()
                        .thenComparing(ActividadEmpresa::empresa))
                .limit(10)
                .toList();

        OptionalDouble promedioPermanencia = conteoPermanenciaNormal == 0
                ? OptionalDouble.empty()
                : OptionalDouble.of((double) sumaMinutosPermanencia / conteoPermanenciaNormal);
        double pctOlvidadas = conEntrada == 0 ? 0.0 : (salidasOlvidadas * 100.0) / conEntrada;

        // Movimientos por operador desde auditoría persistida solo si tiene permiso de auditoría
        Map<String, Long> porOperador = new LinkedHashMap<>();
        if (reporteService != null && permisos.contains("generar_reporte_auditoria")) {
            List<BitacoraAuditoria> eventos = reporteService.generarReporteAuditoria(
                    actor, ahora.minusDays(30), ahora);
            Map<String, Long> conteo = new LinkedHashMap<>();
            for (BitacoraAuditoria ev : eventos) {
                String op = ev.usuario() == null ? "Sistema" : ev.usuario().nombre();
                conteo.merge(op, 1L, Long::sum);
            }
            conteo.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed())
                    .forEach(e -> porOperador.put(e.getKey(), e.getValue()));
        }

        return new ResumenEstadistico(
                ahora,
                visitas.size(),
                Map.copyOf(entradasHora),
                Map.copyOf(salidasHora),
                Map.copyOf(porDia),
                Map.copyOf(porSemana),
                Map.copyOf(porMes),
                topEmpresas,
                promedioPermanencia,
                "Promedio sobre visitas finalizadas normalmente (Fuera). No representa horas laborales.",
                Map.copyOf(porEstado),
                OptionalDouble.empty(),
                "No calculable en el esquema actual: 'visitas' no almacena fecha independiente de aprobación.",
                salidasOlvidadas,
                pctOlvidadas,
                Map.copyOf(porOperador),
                incidentes.size());
    }

    public ComparacionPeriodos comparar(Usuario actor, TipoComparacion tipo) {
        Objects.requireNonNull(tipo, "El tipo de comparación es obligatorio.");
        LocalDate hoy = LocalDate.now(reloj);
        return switch (tipo) {
            case HOY_VS_AYER -> compararRangos(actor, "Hoy vs. ayer", hoy, hoy, hoy.minusDays(1), hoy.minusDays(1));
            case SEMANA_ACTUAL_VS_ANTERIOR -> {
                LocalDate iniSem = hoy.with(DayOfWeek.MONDAY);
                yield compararRangos(actor, "Semana actual vs. semana anterior",
                        iniSem, hoy, iniSem.minusWeeks(1), iniSem.minusDays(1));
            }
            case MES_ACTUAL_VS_ANTERIOR -> {
                LocalDate iniMes = hoy.withDayOfMonth(1);
                LocalDate iniAnt = iniMes.minusMonths(1);
                LocalDate finAnt = iniMes.minusDays(1);
                yield compararRangos(actor, "Mes actual vs. mes anterior", iniMes, hoy, iniAnt, finAnt);
            }
        };
    }

    public ComparacionPeriodos compararRangos(
            Usuario actor,
            String titulo,
            LocalDate desdeActual,
            LocalDate hastaActual,
            LocalDate desdeAnterior,
            LocalDate hastaAnterior) {
        Set<String> permisos = autorizacion.permisosDe(actor);
        if (!permisos.contains("consultar_visita")) {
            throw new SecurityException("Acceso denegado: se requiere el permiso 'consultar_visita'.");
        }
        if (desdeActual == null || hastaActual == null || desdeAnterior == null || hastaAnterior == null
                || hastaActual.isBefore(desdeActual) || hastaAnterior.isBefore(desdeAnterior)) {
            throw new IllegalArgumentException("Los rangos de fechas para comparación son inválidos.");
        }

        List<Visita> visitas = visitasService.buscarTodas(actor);
        List<Incidente> incidentes = permisos.contains("consultar_incidente")
                ? incidentesService.buscarTodos(actor) : List.of();

        long visAct = contarVisitasProgramadas(visitas, desdeActual, hastaActual);
        long visAnt = contarVisitasProgramadas(visitas, desdeAnterior, hastaAnterior);
        long entAct = contarEntradas(visitas, desdeActual, hastaActual);
        long entAnt = contarEntradas(visitas, desdeAnterior, hastaAnterior);
        long salAct = contarSalidas(visitas, desdeActual, hastaActual);
        long salAnt = contarSalidas(visitas, desdeAnterior, hastaAnterior);
        long olvAct = contarOlvidadas(visitas, desdeActual, hastaActual);
        long olvAnt = contarOlvidadas(visitas, desdeAnterior, hastaAnterior);

        List<MetricaComparada> metricas = new java.util.ArrayList<>(List.of(
                compararValor("Visitas programadas", visAct, visAnt),
                compararValor("Entradas registradas", entAct, entAnt),
                compararValor("Salidas registradas", salAct, salAnt),
                compararValor("Salidas olvidadas (regularizadas)", olvAct, olvAnt)));
        if (permisos.contains("consultar_incidente")) {
            long incAct = incidentes.stream()
                    .filter(i -> enRango(i.fecha().toLocalDate(), desdeActual, hastaActual)).count();
            long incAnt = incidentes.stream()
                    .filter(i -> enRango(i.fecha().toLocalDate(), desdeAnterior, hastaAnterior)).count();
            metricas.add(compararValor("Incidentes registrados", incAct, incAnt));
        }

        LocalDate hoy = LocalDate.now(reloj);
        boolean parcial = !hastaActual.isBefore(hoy);
        return new ComparacionPeriodos(
                titulo == null || titulo.isBlank() ? "Comparación personalizada" : titulo.strip(),
                desdeActual, hastaActual, parcial, desdeAnterior, hastaAnterior, List.copyOf(metricas));
    }

    public static MetricaComparada compararValor(String nombre, long actual, long anterior) {
        long diff = actual - anterior;
        if (anterior == 0) {
            return new MetricaComparada(nombre, actual, 0, diff, null, true);
        }
        double pct = Math.round(((diff * 100.0) / anterior) * 10.0) / 10.0;
        return new MetricaComparada(nombre, actual, anterior, diff, pct, false);
    }

    private static long contarVisitasProgramadas(List<Visita> visitas, LocalDate d, LocalDate h) {
        return visitas.stream().filter(v -> enRango(v.fechaVisitaProgramada().toLocalDate(), d, h)).count();
    }

    private static long contarEntradas(List<Visita> visitas, LocalDate d, LocalDate h) {
        return visitas.stream()
                .filter(v -> v.fechaEntrada() != null && enRango(v.fechaEntrada().toLocalDate(), d, h)).count();
    }

    private static long contarSalidas(List<Visita> visitas, LocalDate d, LocalDate h) {
        return visitas.stream()
                .filter(v -> v.fechaSalida() != null && v.estado() == EstadoVisita.FUERA
                        && enRango(v.fechaSalida().toLocalDate(), d, h)).count();
    }

    private static long contarOlvidadas(List<Visita> visitas, LocalDate d, LocalDate h) {
        return visitas.stream()
                .filter(v -> v.estado() == EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA
                        && v.fechaSalida() != null && enRango(v.fechaSalida().toLocalDate(), d, h)).count();
    }

    private static boolean enRango(LocalDate fecha, LocalDate desde, LocalDate hasta) {
        return !fecha.isBefore(desde) && !fecha.isAfter(hasta);
    }
}
