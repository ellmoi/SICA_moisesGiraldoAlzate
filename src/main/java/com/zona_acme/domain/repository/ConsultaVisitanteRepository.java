package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.time.LocalDateTime;
import java.util.Optional;

/** Expone solo el estado y los indicadores necesarios para la consulta pública de una visita verificada. */
public interface ConsultaVisitanteRepository {
    Optional<SituacionVisita> buscar(int visitaId, String documento);

    record SituacionVisita(EstadoVisita estado, LocalDateTime programada,
            boolean ingresoRegistrado, boolean accesoPermitido) {}
}
