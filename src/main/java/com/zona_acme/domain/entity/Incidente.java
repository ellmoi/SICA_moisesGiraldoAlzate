package com.zona_acme.domain.entity;

import java.time.LocalDateTime;

/** Describe un hecho reportado por un usuario dentro de una visita concreta. */
public record Incidente(
        Integer id,
        Visita visita,
        UsuarioReferencia reportadoPor,
        LocalDateTime fecha,
        String descripcion) {

    public Incidente {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id del incidente debe ser positivo.");
        }

        if (visita == null) {
            throw new IllegalArgumentException("La visita asociada es obligatoria.");
        }

        if (reportadoPor == null) {
            throw new IllegalArgumentException("El usuario que reporta es obligatorio.");
        }

        if (fecha == null) {
            throw new IllegalArgumentException("La fecha del incidente es obligatoria.");
        }

        if (descripcion == null || descripcion.isBlank()) {
            throw new IllegalArgumentException("La descripcion del incidente es obligatoria.");
        }

        descripcion = descripcion.trim();
    }
}
