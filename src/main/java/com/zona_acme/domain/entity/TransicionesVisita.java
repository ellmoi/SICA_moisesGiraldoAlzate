package com.zona_acme.domain.entity;

import com.zona_acme.domain.entity.Visita.EstadoVisita;

/** Política común de estados para los servicios y la persistencia de visitas. */
public final class TransicionesVisita {
    private TransicionesVisita() {}

    public static boolean permite(EstadoVisita origen, EstadoVisita destino) {
        return switch (destino) {
            case PENDIENTE_APROBACION, PENDIENTE_APROBACION_POR_OLVIDO -> origen == null;
            case APROBADO -> origen == null || pendiente(origen);
            case RECHAZADO -> pendiente(origen);
            case DENTRO -> origen == EstadoVisita.APROBADO;
            case FUERA, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> origen == EstadoVisita.DENTRO;
            case EXPIRADO -> false;
        };
    }

    public static String permiso(EstadoVisita origen, EstadoVisita destino) {
        if (!permite(origen, destino)) {
            throw new IllegalStateException("La transición de visita no está permitida.");
        }
        return switch (destino) {
            case PENDIENTE_APROBACION -> "registrar_visita";
            case APROBADO -> origen == null ? "registrar_visita" : "aprobar_visita";
            case RECHAZADO -> "rechazar_visita";
            case FUERA -> "check_out";
            default -> "check_in";
        };
    }

    private static boolean pendiente(EstadoVisita estado) {
        return estado == EstadoVisita.PENDIENTE_APROBACION
                || estado == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO;
    }
}
