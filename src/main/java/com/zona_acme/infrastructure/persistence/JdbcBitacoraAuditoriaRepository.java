package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Inserta eventos y recupera los registros de auditoría desde MySQL. */
public final class JdbcBitacoraAuditoriaRepository implements BitacoraAuditoriaRepository {
    private static final String SELECT_COLUMNS =
            "SELECT id, usuario_id, fecha_hora, accion_realizada, "
                    + "tabla_afectada, registro_id_afectado, detalles "
                    + "FROM bitacora_auditoria";
    private final DatabaseConnection databaseConnection;
    private final UsuarioRepository usuarioRepository;

    public JdbcBitacoraAuditoriaRepository() {
        this(DatabaseConnection.getInstance(), new JdbcUsuarioRepository());
    }

    JdbcBitacoraAuditoriaRepository(
            DatabaseConnection databaseConnection, UsuarioRepository usuarioRepository) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
        this.usuarioRepository = Objects.requireNonNull(usuarioRepository);
    }

    @Override
    public Optional<BitacoraAuditoria> buscarPorId(long id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de auditoria debe ser positivo.");
        }

        return buscarUna(SELECT_COLUMNS + " WHERE id = ?", statement -> statement.setLong(1, id));
    }

    @Override
    public List<BitacoraAuditoria> buscarPorUsuarioId(int usuarioId) {
        if (usuarioId <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }

        return buscarLista(
                SELECT_COLUMNS + " WHERE usuario_id = ? ORDER BY fecha_hora DESC",
                statement -> statement.setInt(1, usuarioId));
    }

    @Override
    public List<BitacoraAuditoria> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new IllegalArgumentException("El rango de fechas de auditoria no es valido.");
        }

        String sql = SELECT_COLUMNS + " WHERE fecha_hora >= ? AND fecha_hora <= ? "
                + "ORDER BY fecha_hora DESC";
        return buscarLista(sql, statement -> {
            statement.setTimestamp(1, Timestamp.valueOf(desde));
            statement.setTimestamp(2, Timestamp.valueOf(hasta));
        });
    }

    @Override
    public List<BitacoraAuditoria> buscarTodos() {
        return buscarLista(SELECT_COLUMNS + " ORDER BY fecha_hora DESC", statement -> {});
    }

    @Override
    public BitacoraAuditoria registrar(BitacoraAuditoria registro) {
        try (Connection connection = databaseConnection.getConnection()) {
            return registrarEnTransaccion(connection, registro);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo registrar el evento de auditoria.", exception);
        }
    }

    static BitacoraAuditoria registrarEnTransaccion(
            Connection connection, BitacoraAuditoria registro) throws SQLException {
        Objects.requireNonNull(registro, "El registro de auditoria es obligatorio.");
        if (registro.id() != null) {
            throw new IllegalArgumentException("Solo se pueden registrar eventos nuevos.");
        }

        String sql = "INSERT INTO bitacora_auditoria "
                + "(usuario_id, fecha_hora, accion_realizada, tabla_afectada, "
                + "registro_id_afectado, detalles) VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement =
                connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignarCampos(statement, registro);
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new BitacoraAuditoria(
                        generatedKeys.getLong(1),
                        registro.usuario(),
                        registro.fechaHora(),
                        registro.accionRealizada(),
                        registro.tablaAfectada(),
                        registro.registroIdAfectado(),
                        registro.detalles());
            }
        }
    }

    private Optional<BitacoraAuditoria> buscarUna(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar la bitacora de auditoria.", exception);
        }
    }

    private List<BitacoraAuditoria> buscarLista(String sql, ParametrosConsulta parametros) {
        List<BitacoraAuditoria> registros = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    registros.add(mapear(resultSet));
                }
            }
            return List.copyOf(registros);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar la bitacora de auditoria.", exception);
        }
    }

    private static void asignarCampos(PreparedStatement statement, BitacoraAuditoria registro)
            throws SQLException {
        asignarUsuario(statement, 1, registro.usuario());
        statement.setTimestamp(2, Timestamp.valueOf(registro.fechaHora()));
        statement.setString(3, registro.accionRealizada());
        statement.setString(4, registro.tablaAfectada());
        if (registro.registroIdAfectado() == null) {
            statement.setNull(5, Types.INTEGER);
        } else {
            statement.setInt(5, registro.registroIdAfectado());
        }
        statement.setString(6, registro.detalles());
    }

    private static void asignarUsuario(
            PreparedStatement statement, int indice, UsuarioReferencia usuario)
            throws SQLException {
        if (usuario == null) {
            statement.setNull(indice, Types.INTEGER);
        } else if (usuario.id() == null || usuario.id() <= 0) {
            throw new IllegalArgumentException("El usuario de auditoria debe estar guardado.");
        } else {
            statement.setInt(indice, usuario.id());
        }
    }

    private BitacoraAuditoria mapear(ResultSet resultSet) throws SQLException {
        int usuarioId = resultSet.getInt("usuario_id");
        UsuarioReferencia usuario = resultSet.wasNull()
                ? null
                : usuarioRepository.buscarReferenciaPorId(usuarioId)
                        .orElseThrow(() -> new SQLException(
                                "No existe el usuario asociado al evento de auditoria."));

        int registroId = resultSet.getInt("registro_id_afectado");
        Integer registroIdAfectado = resultSet.wasNull() ? null : registroId;
        return new BitacoraAuditoria(
                resultSet.getLong("id"),
                usuario,
                resultSet.getTimestamp("fecha_hora").toLocalDateTime(),
                resultSet.getString("accion_realizada"),
                resultSet.getString("tabla_afectada"),
                registroIdAfectado,
                resultSet.getString("detalles"));
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
