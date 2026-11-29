package com.zona_acme.domain.entity;

import java.time.LocalDateTime;

/** Representa un evento con su fecha, actor y registro afectado cuando están disponibles. */
public record BitacoraAuditoria(
        Long id,
        UsuarioReferencia usuario,
        LocalDateTime fechaHora,
        String accionRealizada,
        String tablaAfectada,
        Integer registroIdAfectado,
        String detalles) {

    public BitacoraAuditoria {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id de auditoria debe ser positivo.");
        }

        if (fechaHora == null) {
            throw new IllegalArgumentException("La fecha y hora de auditoria son obligatorias.");
        }

        if (accionRealizada == null || accionRealizada.isBlank()) {
            throw new IllegalArgumentException("La accion realizada es obligatoria.");
        }

        if (registroIdAfectado != null && registroIdAfectado <= 0) {
            throw new IllegalArgumentException("El id del registro afectado debe ser positivo.");
        }

        accionRealizada = accionRealizada.trim();
        tablaAfectada = tablaAfectada == null ? null : tablaAfectada.trim();
        detalles = detalles == null ? null : detalles.trim();
    }
}
