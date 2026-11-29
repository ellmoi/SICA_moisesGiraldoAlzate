package com.zona_acme.application;

import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

/** Reúne datos existentes de personas, visitas y movimientos según los permisos de consulta. */
public final class ExpedienteDigitalService {
    private final PersonaService personas;
    private final VisitaService visitas;
    private final IncidenteService incidentes;
    private final AutorizacionService autorizacion;

    public ExpedienteDigitalService(PersonaService personas, VisitaService visitas,
            IncidenteService incidentes, AutorizacionService autorizacion) {
        this.personas = Objects.requireNonNull(personas);
        this.visitas = Objects.requireNonNull(visitas);
        this.incidentes = Objects.requireNonNull(incidentes);
        this.autorizacion = Objects.requireNonNull(autorizacion);
    }

    // Una sección opcional ausente indica falta de permiso. Una lista vacía indica que no hay registros.
    public ExpedientePersona consultarPersona(Usuario actor, int personaId) {
        Persona persona = personas.buscarPorId(actor, personaId);
        var permisos = autorizacion.permisosDe(actor);
        Optional<List<Visita>> historial = permisos.contains("consultar_visita")
                ? Optional.of(List.copyOf(visitas.buscarPorPersona(actor, personaId)))
                : Optional.empty();
        Optional<List<Incidente>> relacionados = permisos.contains("consultar_incidente")
                ? historial.map(lista -> lista.stream()
                        .flatMap(visita -> incidentes.buscarPorVisita(actor, visita.id()).stream())
                        .toList())
                : Optional.empty();
        return new ExpedientePersona(persona, historial, relacionados);
    }

    public ExpedienteVisita consultarVisita(Usuario actor, int visitaId) {
        Visita visita = visitas.buscarPorId(actor, visitaId);
        Optional<List<Incidente>> relacionados = autorizacion.permisosDe(actor).contains("consultar_incidente")
                ? Optional.of(List.copyOf(incidentes.buscarPorVisita(actor, visitaId)))
                : Optional.empty();
        return new ExpedienteVisita(visita, movimientosDe(visita).toList(), relacionados);
    }

    public List<Movimiento> consultarHistorial(Usuario actor, int personaId, FiltroHistorial filtro) {
        Objects.requireNonNull(filtro);
        personas.buscarPorId(actor, personaId);
        return filtrarMovimientos(visitas.buscarPorPersona(actor, personaId), filtro);
    }

    /** Proporciona intervalos de permanencia a partir de visitas con una entrada registrada. */
    public List<Permanencia> consultarPermanencias(Usuario actor, int personaId) {
        personas.buscarPorId(actor, personaId);
        return permanenciasDe(visitas.buscarPorPersona(actor, personaId));
    }

    static List<Permanencia> permanenciasDe(List<Visita> historial) {
        return historial.stream()
                .filter(visita -> visita.fechaEntrada() != null)
                .map(visita -> {
                    boolean regularizada = visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA;
                    Optional<LocalDateTime> salidaRegistrada = Optional.ofNullable(visita.fechaSalida())
                            .filter(fecha -> !regularizada);
                    Optional<LocalDateTime> cierreAutomatico = Optional.ofNullable(visita.fechaSalida())
                            .filter(fecha -> regularizada);
                    return new Permanencia(visita.id(), visita.estado(), visita.fechaEntrada(), salidaRegistrada,
                            cierreAutomatico, salidaRegistrada.map(fecha -> Duration.between(visita.fechaEntrada(), fecha)));
                })
                .sorted(Comparator.comparing(Permanencia::entrada).reversed().thenComparing(Permanencia::visitaId))
                .toList();
    }

    static List<Movimiento> filtrarMovimientos(List<Visita> visitas, FiltroHistorial filtro) {
        return visitas.stream()
                .filter(filtro::coincideVisita)
                .flatMap(ExpedienteDigitalService::movimientosDe)
                .filter(filtro::coincideMovimiento)
                .sorted(Comparator.comparing(Movimiento::fecha).reversed()
                        .thenComparing(Movimiento::visitaId)
                        .thenComparing(Movimiento::tipo))
                .toList();
    }

    static Stream<Movimiento> movimientosDe(Visita visita) {
        TipoMovimiento tipoSalida = visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA
                ? TipoMovimiento.CIERRE_POR_SISTEMA : TipoMovimiento.SALIDA;
        return Stream.concat(
                Stream.ofNullable(visita.fechaEntrada())
                        .map(fecha -> new Movimiento(visita.id(), TipoMovimiento.ENTRADA, fecha)),
                Stream.ofNullable(visita.fechaSalida())
                        .map(fecha -> new Movimiento(visita.id(), tipoSalida, fecha)));
    }

    public enum TipoMovimiento { ENTRADA, SALIDA, CIERRE_POR_SISTEMA }

    public record Movimiento(int visitaId, TipoMovimiento tipo, LocalDateTime fecha) {}

    public record Permanencia(int visitaId, Visita.EstadoVisita estado, LocalDateTime entrada,
            Optional<LocalDateTime> salidaRegistrada, Optional<LocalDateTime> cierreAutomatico,
            Optional<Duration> duracionRegistrada) {}

    public record ExpedientePersona(Persona persona, Optional<List<Visita>> visitas,
            Optional<List<Incidente>> incidentes) {}

    public record ExpedienteVisita(Visita visita, List<Movimiento> movimientos,
            Optional<List<Incidente>> incidentes) {}

    public record FiltroHistorial(LocalDate desde, LocalDate hasta, TipoMovimiento tipo,
            Integer visitaId, Integer empresaId, Visita.EstadoVisita estado) {
        public FiltroHistorial {
            if (desde != null && hasta != null && desde.isAfter(hasta)) {
                throw new IllegalArgumentException("La fecha inicial debe ser anterior o igual a la final.");
            }
        }

        private boolean coincideVisita(Visita visita) {
            return (visitaId == null || visitaId.equals(visita.id()))
                    && (empresaId == null || (visita.persona().empresa() != null
                        && empresaId.equals(visita.persona().empresa().id())))
                    && (estado == null || estado == visita.estado());
        }

        private boolean coincideMovimiento(Movimiento movimiento) {
            LocalDate fecha = movimiento.fecha().toLocalDate();
            return (tipo == null || tipo == movimiento.tipo())
                    && (desde == null || !fecha.isBefore(desde))
                    && (hasta == null || !fecha.isAfter(hasta));
        }
    }
}
