package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Incidente;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Define cómo localizar incidentes por visita y guardar un reporte con su auditoría. */
public interface IncidenteRepository {
    Optional<Incidente> buscarPorId(int id);

    List<Incidente> buscarPorVisitaId(int visitaId);

    List<Incidente> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta);

    List<Incidente> buscarTodos();

    Incidente guardar(Incidente incidente);

    Incidente guardarConAuditoria(Incidente incidente, BitacoraAuditoria eventoAuditoria);
}
