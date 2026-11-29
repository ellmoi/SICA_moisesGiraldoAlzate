package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.Rol;
import java.util.List;
import java.util.Optional;

/** Define las consultas de los perfiles asignables a las cuentas internas. */
public interface RolRepository {
    Optional<Rol> buscarPorId(int id);

    Optional<Rol> buscarPorNombre(String nombre);

    List<Rol> buscarTodos();

    Rol guardar(Rol rol);

    void eliminar(int id);
}
