package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Define las consultas y escrituras de visitas, incluidas las transiciones con auditoría. */
public interface VisitaRepository {
    Optional<Visita> buscarPorId(int id);

    List<Visita> buscarPorPersonaId(int personaId);

    Optional<Visita> buscarVisitaDentroPorPersona(int personaId);

    List<Visita> buscarPendientesDeAprobacionPorFuncionario(int funcionarioId);

    List<Visita> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta);

    default List<Visita> buscarEntreFechasPorEmpresa(LocalDateTime desde, LocalDateTime hasta, int empresaId) {
        return buscarEntreFechas(desde, hasta).stream()
                .filter(visita -> visita.persona().empresa() != null
                        && Integer.valueOf(empresaId).equals(visita.persona().empresa().id()))
                .toList();
    }

    List<Visita> buscarTodas();

    default List<Visita> buscarPorMovimientos(LocalDateTime desde, LocalDateTime hastaExclusivo, Integer anfitrionId) {
        var visitas = anfitrionId == null ? buscarTodas() : buscarPorAnfitrionId(anfitrionId);
        return visitas.stream().filter(visita -> java.util.stream.Stream.of(visita.fechaEntrada(), visita.fechaSalida())
                .anyMatch(fecha -> fecha != null && !fecha.isBefore(desde) && fecha.isBefore(hastaExclusivo))).toList();
    }

    default List<Visita> buscarAgenda(LocalDateTime desde, LocalDateTime hastaExclusivo,
            Integer empresaId, Integer anfitrionId, Visita.EstadoVisita estado) {
        return buscarTodas().stream().filter(visita -> {
            var fecha = visita.fechaVisitaProgramada();
            return !fecha.isBefore(desde) && fecha.isBefore(hastaExclusivo)
                    && (empresaId == null || (visita.persona().empresa() != null
                        && empresaId.equals(visita.persona().empresa().id())))
                    && (anfitrionId == null || (visita.funcionarioAnfitrion() != null
                        && anfitrionId.equals(visita.funcionarioAnfitrion().id())))
                    && (estado == null || estado == visita.estado());
        }).sorted(java.util.Comparator.comparing(Visita::fechaVisitaProgramada)
                .thenComparing(Visita::id)).toList();
    }

    default List<Visita> buscarPorAnfitrionId(int anfitrionId) {
        return buscarTodas().stream()
                .filter(visita -> visita.funcionarioAnfitrion() != null
                        && Integer.valueOf(anfitrionId).equals(visita.funcionarioAnfitrion().id()))
                .toList();
    }

    default Optional<Visita> buscarPorIdYAnfitrionId(int visitaId, int anfitrionId) {
        return buscarPorId(visitaId)
                .filter(visita -> visita.funcionarioAnfitrion() != null
                        && Integer.valueOf(anfitrionId).equals(visita.funcionarioAnfitrion().id()));
    }

    default List<Visita> buscarProximasAprobadasPorAnfitrion(
            int anfitrionId, LocalDateTime desde, int limite) {
        return buscarPorAnfitrionId(anfitrionId).stream()
                .filter(visita -> visita.estado() == Visita.EstadoVisita.APROBADO
                        && !visita.fechaVisitaProgramada().isBefore(desde))
                .sorted(java.util.Comparator.comparing(Visita::fechaVisitaProgramada).thenComparing(Visita::id))
                .limit(limite)
                .toList();
    }

    default List<Visita> buscarDentro() {
        return buscarTodas().stream()
                .filter(visita -> visita.estado() == Visita.EstadoVisita.DENTRO)
                .toList();
    }

    default List<Visita> buscarDentroPorAnfitrion(int anfitrionId) {
        return buscarPorAnfitrionId(anfitrionId).stream()
                .filter(visita -> visita.estado() == Visita.EstadoVisita.DENTRO)
                .toList();
    }

    Visita guardar(Visita visita);

    Visita guardarConAuditoria(
            Visita visita,
            Visita.EstadoVisita estadoEsperado,
            BitacoraAuditoria eventoAuditoria);

    Visita registrarEntradaConRegularizacion(
            Visita visita,
            BitacoraAuditoria eventoEntrada,
            BitacoraAuditoria eventoCierre);

    default Visita registrarEntradaConRegularizacion(
            Visita visita, BitacoraAuditoria eventoEntrada, BitacoraAuditoria eventoCierre,
            Integer ingresoAbiertoEsperado) {
        return registrarEntradaConRegularizacion(visita, eventoEntrada, eventoCierre);
    }
}
