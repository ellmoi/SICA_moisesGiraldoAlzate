package com.zona_acme.domain.entity;

/** Identifica un perfil al que MySQL asigna un conjunto de permisos. */
public record Rol(Integer id, String nombre) {
    public Rol {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id del rol debe ser positivo.");
        }

        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del rol es obligatorio.");
        }

        nombre = nombre.trim();
    }
}
