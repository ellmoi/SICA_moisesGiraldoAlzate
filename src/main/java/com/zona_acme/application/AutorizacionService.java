package com.zona_acme.application;

import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Consulta el estado actual de la cuenta y calcula los permisos efectivos de su rol. */
public final class AutorizacionService {
    private final PermisoRepository permisoRepository;
    private final UsuarioRepository usuarioRepository;

    public AutorizacionService(
            PermisoRepository permisoRepository, UsuarioRepository usuarioRepository) {
        this.permisoRepository = Objects.requireNonNull(
                permisoRepository, "El repositorio de permisos es obligatorio.");
        this.usuarioRepository = Objects.requireNonNull(
                usuarioRepository, "El repositorio de usuarios es obligatorio.");
    }

    public void exigirPermiso(Usuario usuario, String nombrePermiso) {
        exigirPermisoYObtenerCuenta(usuario, nombrePermiso);
    }

    UsuarioReferencia exigirPermisoYObtenerCuenta(Usuario usuario, String nombrePermiso) {
        if (usuario == null) {
            throw new SecurityException("Acceso denegado: no hay un usuario autenticado.");
        }
        if (nombrePermiso == null || nombrePermiso.isBlank()) {
            throw new IllegalArgumentException("El permiso requerido es obligatorio.");
        }

        String permisoRequerido = nombrePermiso.trim();
        UsuarioReferencia cuenta = cuentaActiva(usuario);
        if (!nombresPermisos(cuenta.rol().id()).contains(permisoRequerido)) {
            throw new SecurityException(
                    "Acceso denegado: el usuario no tiene el permiso requerido '"
                            + permisoRequerido + "'.");
        }
        return cuenta;
    }

    // Consulta la cuenta vigente para aplicar cambios de rol o desactivaciones posteriores al inicio de sesión.
    public Set<String> permisosDe(Usuario usuario) {
        return nombresPermisos(cuentaActiva(usuario).rol().id());
    }

    UsuarioReferencia cuentaActiva(Usuario usuario) {
        if (usuario == null) {
            throw new SecurityException("Acceso denegado: no hay un usuario autenticado.");
        }

        if (!usuario.estaActivo()) {
            throw new SecurityException("Acceso denegado: el usuario esta inactivo.");
        }

        if (usuario.id() == null || usuario.id() <= 0) {
            throw new SecurityException("Acceso denegado: el usuario no tiene una cuenta guardada.");
        }

        UsuarioReferencia usuarioActual = usuarioRepository.buscarReferenciaPorId(usuario.id())
                .orElseThrow(() -> new SecurityException(
                        "Acceso denegado: la cuenta del usuario ya no existe."));
        if (!usuarioActual.estaActivo()) {
            throw new SecurityException("Acceso denegado: el usuario esta inactivo.");
        }
        if (usuarioActual.rol().id() == null) {
            throw new SecurityException("Acceso denegado: el usuario no tiene un rol asignado.");
        }

        return usuarioActual;
    }

    Set<String> consultarPermisosAsignados(Usuario actor, int rolId) {
        exigirPermiso(actor, "consultar_usuario");
        return nombresPermisos(rolId);
    }

    private Set<String> nombresPermisos(int rolId) {
        return permisoRepository.buscarPorRolId(rolId).stream()
                .map(permiso -> permiso.nombre())
                .collect(Collectors.toUnmodifiableSet());
    }
}
