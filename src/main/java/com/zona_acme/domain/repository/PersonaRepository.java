package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Persona;
import java.util.List;
import java.util.Optional;

/** Define cómo localizar personas por documento y conservar sus cambios. */
public interface PersonaRepository {
    Optional<Persona> buscarPorId(int id);

    Optional<Persona> buscarPorDocumentoIdentidad(String documentoIdentidad);

    List<Persona> buscarPorEstadoAcceso(Persona.EstadoAcceso estadoAcceso);

    List<Persona> buscarTodos();

    Persona guardar(Persona persona);

    Persona guardarConAuditoria(Persona persona, List<BitacoraAuditoria> eventosAuditoria);

    void eliminar(int id);

    void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria);
}
