package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/** Define cómo consultar o agregar eventos de auditoría. */
public interface BitacoraAuditoriaRepository {
    Optional<BitacoraAuditoria> buscarPorId(long id);

    List<BitacoraAuditoria> buscarPorUsuarioId(int usuarioId);

    List<BitacoraAuditoria> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta);

    List<BitacoraAuditoria> buscarTodos();

    BitacoraAuditoria registrar(BitacoraAuditoria registro);
}
