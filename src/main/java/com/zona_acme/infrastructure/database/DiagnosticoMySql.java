package com.zona_acme.infrastructure.database;

import java.sql.SQLException;
import java.sql.SQLTimeoutException;

/** Clasifica fallos de MySQL sin copiar mensajes que puedan contener datos sensibles. */
public enum DiagnosticoMySql {
    NO_DISPONIBLE,
    CREDENCIALES,
    BASE_INEXISTENTE,
    PERMISOS,
    TIEMPO_AGOTADO,
    INTERBLOQUEO,
    CONEXION_INTERRUMPIDA,
    RESULTADO_INCIERTO,
    CONSULTA;

    public static DiagnosticoMySql clasificar(SQLException error) {
        return switch (error.getErrorCode()) {
            case 1045, 1698 -> CREDENCIALES;
            case 1049 -> BASE_INEXISTENTE;
            case 1044, 1142, 1143, 1227, 1370 -> PERMISOS;
            case 1205, 3024 -> TIEMPO_AGOTADO;
            case 1213 -> INTERBLOQUEO;
            case 2006, 2013 -> CONEXION_INTERRUMPIDA;
            default -> {
                String estado = error.getSQLState();
                if ("08007".equals(estado)) {
                    yield RESULTADO_INCIERTO;
                }
                if (error instanceof SQLTimeoutException || "HYT00".equals(estado) || "HYT01".equals(estado)) {
                    yield TIEMPO_AGOTADO;
                }
                if ("40001".equals(estado)) {
                    yield INTERBLOQUEO;
                }
                if ("28000".equals(estado)) {
                    yield CREDENCIALES;
                }
                yield estado != null && estado.startsWith("08") ? NO_DISPONIBLE : CONSULTA;
            }
        };
    }
}
