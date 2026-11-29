package com.zona_acme.domain.entity;

/** Describe una cuenta asociada a otros registros sin incluir su hash de contraseña. */
public record UsuarioReferencia(
        Integer id, String nombre, String email, Rol rol, boolean estaActivo) {

    public UsuarioReferencia {
        if (id == null || id <= 0) {
            throw new IllegalArgumentException("La referencia del usuario requiere un id guardado.");
        }
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del usuario es obligatorio.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("El email del usuario es obligatorio.");
        }
        if (rol == null) {
            throw new IllegalArgumentException("El rol del usuario es obligatorio.");
        }

        nombre = nombre.trim();
        email = email.trim();
    }

    public static UsuarioReferencia desdeUsuario(Usuario usuario) {
        if (usuario == null) {
            throw new IllegalArgumentException("El usuario es obligatorio.");
        }
        return new UsuarioReferencia(
                usuario.id(),
                usuario.nombre(),
                usuario.email(),
                usuario.rol(),
                usuario.estaActivo());
    }
}
