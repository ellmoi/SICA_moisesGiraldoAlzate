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

    List<Visita> buscarTodas();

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

    default List<Visita> buscarDentro() {
        return buscarTodas().stream()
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
}
