package com.zona_acme.domain.entity;

/** Representa una cuenta interna con su rol, estado activo y hash de contraseña. */
public record Usuario(
        Integer id,
        String nombre,
        String email,
        String passwordHash,
        Rol rol,
        boolean estaActivo) {

    public Usuario {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }

        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del usuario es obligatorio.");
        }

        if (email == null || email.isBlank() || email.chars().anyMatch(Character::isWhitespace)
                || !email.contains("@")) {
            throw new IllegalArgumentException("El email del usuario no es valido.");
        }

        if (passwordHash == null || passwordHash.isBlank()) {
            throw new IllegalArgumentException("El hash de la contrasena es obligatorio.");
        }

        if (rol == null) {
            throw new IllegalArgumentException("El rol del usuario es obligatorio.");
        }

        nombre = nombre.trim();
        email = email.trim();
    }

    @Override
    public String toString() {
        return "Usuario[id=%s, nombre=%s, email=%s, rol=%s, estaActivo=%s]"
                .formatted(id, nombre, email, rol, estaActivo);
    }
}
