package com.zona_acme.domain.entity;

import java.time.LocalDateTime;

/** Reúne la programación, el estado y las fechas efectivas de una visita. */
public record Visita(
        Integer id,
        Persona persona,
        LocalDateTime fechaVisitaProgramada,
        LocalDateTime fechaEntrada,
        LocalDateTime fechaSalida,
        EstadoVisita estado,
        String vehiculoPlaca,
        UsuarioReferencia funcionarioAnfitrion,
        UsuarioReferencia visitaAprobadaPor) {

    public enum EstadoVisita {
        APROBADO("Aprobado"),
        RECHAZADO("Rechazado"),
        EXPIRADO("Expirado"),
        DENTRO("Dentro"),
        FUERA("Fuera"),
        PENDIENTE_APROBACION("Pendiente de Aprobacion"),
        PENDIENTE_APROBACION_POR_OLVIDO("Pendiente de Aprobacion por Olvido"),
        CERRADA_POR_SISTEMA_SALIDA_OLVIDADA("Cerrada por Sistema (Salida Olvidada)");

        private final String nombreEnCatalogo;

        EstadoVisita(String nombreEnCatalogo) {
            this.nombreEnCatalogo = nombreEnCatalogo;
        }

        public String nombreEnCatalogo() {
            return nombreEnCatalogo;
        }
    }

    public Visita {
        if (id != null && id <= 0) {
            throw new IllegalArgumentException("El id de la visita debe ser positivo.");
        }

        if (persona == null) {
            throw new IllegalArgumentException("La persona de la visita es obligatoria.");
        }

        if (fechaVisitaProgramada == null) {
            throw new IllegalArgumentException("La fecha programada de la visita es obligatoria.");
        }

        if (estado == null) {
            throw new IllegalArgumentException("El estado de la visita es obligatorio.");
        }

        if (fechaEntrada == null && fechaSalida != null) {
            throw new IllegalArgumentException("La visita no puede tener salida sin una entrada.");
        }

        if (fechaEntrada != null && fechaSalida != null && fechaSalida.isBefore(fechaEntrada)) {
            throw new IllegalArgumentException("La salida no puede ser anterior a la entrada.");
        }

        vehiculoPlaca = vehiculoPlaca == null ? null : vehiculoPlaca.trim();
    }
}
