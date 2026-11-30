package com.zona_acme.domain.entity;

/** Describe la empresa vinculada a una persona y su contacto principal. */
public record Empresa(Integer id, String nombre, String contactoPrincipal) {
    public Empresa {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id de la empresa debe ser positivo.");
        }

        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la empresa es obligatorio.");
        }

        nombre = nombre.trim();
        contactoPrincipal = contactoPrincipal == null ? null : contactoPrincipal.trim();
    }
}
