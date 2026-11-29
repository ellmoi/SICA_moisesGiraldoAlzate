package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import java.util.List;
import java.util.Optional;

/** Define las operaciones de almacenamiento y consulta del catálogo de empresas. */
public interface EmpresaRepository {
    Optional<Empresa> buscarPorId(int id);

    Optional<Empresa> buscarPorNombre(String nombre);

    List<Empresa> buscarTodos();

    Empresa guardar(Empresa empresa);

    Empresa guardarConAuditoria(Empresa empresa, BitacoraAuditoria eventoAuditoria);

    void eliminar(int id);

    void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria);
}
