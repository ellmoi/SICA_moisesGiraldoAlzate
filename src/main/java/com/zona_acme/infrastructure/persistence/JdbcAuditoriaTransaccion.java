package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;

/** Agrupa el cambio de negocio y su auditoría en la misma transacción JDBC. */
final class JdbcAuditoriaTransaccion {
    private JdbcAuditoriaTransaccion() {}

    static <T> T ejecutar(
            ProveedorConexion proveedorConexion,
            String mensajeError,
            TrabajoTransaccional<T> trabajo) {
        try (Connection connection = proveedorConexion.obtener()) {
            connection.setAutoCommit(false);
            try {
                T resultado = trabajo.ejecutar(connection);
                connection.commit();
                return resultado;
            } catch (SQLException exception) {
                revertir(connection, exception);
                throw new PersistenciaException(mensajeError, exception);
            } catch (RuntimeException exception) {
                revertir(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new PersistenciaException(mensajeError, exception);
        }
    }

    static void registrarEventos(
            Connection connection,
            List<BitacoraAuditoria> eventos,
            String tablaAfectada,
            int registroId) throws SQLException {
        Objects.requireNonNull(eventos, "Los eventos de auditoria son obligatorios.");
        if (eventos.isEmpty()) {
            throw new IllegalArgumentException("Debe registrarse al menos un evento de auditoria.");
        }
        if (registroId <= 0) {
            throw new IllegalArgumentException("El id afectado debe ser positivo.");
        }

        for (BitacoraAuditoria evento : eventos) {
            Objects.requireNonNull(evento, "El evento de auditoria es obligatorio.");
            BitacoraAuditoria completo = new BitacoraAuditoria(
                    null,
                    evento.usuario(),
                    evento.fechaHora(),
                    evento.accionRealizada(),
                    tablaAfectada,
                    registroId,
                    evento.detalles());
            JdbcBitacoraAuditoriaRepository.registrarEnTransaccion(connection, completo);
        }
    }

    private static void revertir(Connection connection, Exception causa) {
        try {
            connection.rollback();
        } catch (SQLException excepcionRollback) {
            causa.addSuppressed(excepcionRollback);
        }
    }

    @FunctionalInterface
    interface TrabajoTransaccional<T> {
        T ejecutar(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    interface ProveedorConexion {
        Connection obtener() throws SQLException;
    }
}
