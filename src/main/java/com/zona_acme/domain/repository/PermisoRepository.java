package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.Permiso;
import java.util.List;
import java.util.Optional;

/** Define la consulta de permisos y su relación con los roles. */
public interface PermisoRepository {
    Optional<Permiso> buscarPorId(int id);

    Optional<Permiso> buscarPorNombre(String nombre);

    List<Permiso> buscarTodos();

    List<Permiso> buscarPorRolId(int rolId);

    Permiso guardar(Permiso permiso);

    void asignarARol(int rolId, int permisoId);

    void revocarDeRol(int rolId, int permisoId);

    void eliminar(int id);
}
