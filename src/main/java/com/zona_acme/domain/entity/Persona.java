package com.zona_acme.domain.entity;

/** Representa a un trabajador o invitado y su estado general de acceso. */
public record Persona(
        Integer id,
        String nombre,
        String documentoIdentidad,
        Empresa empresa,
        TipoPersona tipoPersona,
        EstadoAcceso estadoAcceso,
        String urlFoto) {

    public enum TipoPersona {
        TRABAJADOR,
        INVITADO
    }

    public enum EstadoAcceso {
        ACTIVO,
        CON_PROHIBICION_INGRESO
    }

    public Persona {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }

        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la persona es obligatorio.");
        }

        if (documentoIdentidad == null || documentoIdentidad.isBlank()) {
            throw new IllegalArgumentException("El documento de identidad es obligatorio.");
        }

        if (tipoPersona == null) {
            throw new IllegalArgumentException("El tipo de persona es obligatorio.");
        }

        if (estadoAcceso == null) {
            throw new IllegalArgumentException("El estado de acceso es obligatorio.");
        }

        nombre = nombre.trim();
        documentoIdentidad = documentoIdentidad.trim();
        urlFoto = urlFoto == null ? null : urlFoto.trim();
    }
}
