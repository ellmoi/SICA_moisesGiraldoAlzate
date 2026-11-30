package com.zona_acme.domain.entity;

/** Identifica una operación que se puede conceder a un rol. */
public record Permiso(Integer id, String nombre, String descripcion) {
    public Permiso {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id del permiso debe ser positivo.");
        }

        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del permiso es obligatorio.");
        }

        nombre = nombre.trim();
        descripcion = descripcion == null ? null : descripcion.trim();
    }
}
