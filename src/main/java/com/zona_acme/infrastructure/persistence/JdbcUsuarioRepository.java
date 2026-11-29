package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.UsuarioRepository;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Persiste las cuentas y permite leer referencias sin seleccionar el hash de contraseña. */
public final class JdbcUsuarioRepository implements UsuarioRepository {
    private static final String SELECT_COLUMNS =
            "SELECT u.id, u.nombre, u.email, u.password_hash, u.rol_id, "
                    + "r.nombre_rol, u.esta_activo "
                    + "FROM usuarios u JOIN roles r ON r.id = u.rol_id";
    private static final String SELECT_REFERENCE_COLUMNS =
            "SELECT u.id, u.nombre, u.email, u.rol_id, r.nombre_rol, u.esta_activo "
                    + "FROM usuarios u JOIN roles r ON r.id = u.rol_id";
    private final DatabaseConnection databaseConnection;

    public JdbcUsuarioRepository() {
        this(DatabaseConnection.getInstance());
    }

    JdbcUsuarioRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
    }

    @Override
    public Optional<Usuario> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }

        return buscarUno(SELECT_COLUMNS + " WHERE u.id = ?", statement -> statement.setInt(1, id));
    }

    @Override
    public Optional<UsuarioReferencia> buscarReferenciaPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }

        String sql = SELECT_REFERENCE_COLUMNS + " WHERE u.id = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next()
                        ? Optional.of(mapearReferencia(resultSet))
                        : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar la referencia del usuario.", exception);
        }
    }

    @Override
    public Optional<Usuario> buscarPorEmail(String email) {
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("El email del usuario es obligatorio.");
        }

        return buscarUno(
                SELECT_COLUMNS + " WHERE u.email = ?",
                statement -> statement.setString(1, email.trim()));
    }

    @Override
    public List<Usuario> buscarTodos() {
        List<Usuario> usuarios = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery(SELECT_COLUMNS + " ORDER BY u.nombre")) {
            while (resultSet.next()) {
                usuarios.add(mapear(resultSet));
            }
            return List.copyOf(usuarios);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar los usuarios.", exception);
        }
    }

    @Override
    public Usuario guardar(Usuario usuario) {
        Objects.requireNonNull(usuario, "El usuario es obligatorio.");
        int rolId = obtenerRolPersistido(usuario);
        if (usuario.id() == null) {
            return insertar(usuario, rolId);
        }

        try (Connection connection = databaseConnection.getConnection()) {
            return actualizar(connection, usuario, rolId);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo actualizar el usuario.", exception);
        }
    }

    @Override
    public Usuario guardarConAuditoria(Usuario usuario, BitacoraAuditoria eventoAuditoria) {
        Objects.requireNonNull(usuario, "El usuario es obligatorio.");
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        int rolId = obtenerRolPersistido(usuario);
        return JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection,
                "No se pudo guardar el usuario y su evento de auditoria.",
                connection -> {
                    Usuario guardado = usuario.id() == null
                            ? insertar(connection, usuario, rolId)
                            : actualizar(connection, usuario, rolId);
                    JdbcAuditoriaTransaccion.registrarEventos(
                            connection, List.of(eventoAuditoria), "usuarios", guardado.id());
                    return guardado;
                });
    }

    @Override
    public void eliminar(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }

        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement("DELETE FROM usuarios WHERE id = ?")) {
            statement.setInt(1, id);
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe el usuario con id " + id + ".");
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo eliminar el usuario.", exception);
        }
    }

    @Override
    public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection,
                "No se pudo eliminar el usuario y registrar su auditoria.",
                connection -> {
                    try (PreparedStatement statement =
                            connection.prepareStatement("DELETE FROM usuarios WHERE id = ?")) {
                        statement.setInt(1, id);
                        if (statement.executeUpdate() == 0) {
                            throw new IllegalStateException(
                                    "No existe el usuario con id " + id + ".");
                        }
                    }
                    JdbcAuditoriaTransaccion.registrarEventos(
                            connection, List.of(eventoAuditoria), "usuarios", id);
                    return null;
                });
    }

    private Optional<Usuario> buscarUno(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar el usuario.", exception);
        }
    }

    private Usuario insertar(Usuario usuario, int rolId) {
        try (Connection connection = databaseConnection.getConnection()) {
            return insertar(connection, usuario, rolId);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo crear el usuario.", exception);
        }
    }

    private Usuario insertar(Connection connection, Usuario usuario, int rolId)
            throws SQLException {
        String sql = "INSERT INTO usuarios "
                + "(nombre, email, password_hash, rol_id, esta_activo) VALUES (?, ?, ?, ?, ?)";
        try (PreparedStatement statement =
                connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, usuario.nombre());
            statement.setString(2, usuario.email());
            statement.setString(3, usuario.passwordHash());
            statement.setInt(4, rolId);
            statement.setBoolean(5, usuario.estaActivo());
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Usuario(
                        generatedKeys.getInt(1),
                        usuario.nombre(),
                        usuario.email(),
                        usuario.passwordHash(),
                        usuario.rol(),
                        usuario.estaActivo());
            }
        }
    }

    private Usuario actualizar(Connection connection, Usuario usuario, int rolId)
            throws SQLException {
        String sql = "UPDATE usuarios "
                + "SET nombre = ?, email = ?, password_hash = ?, rol_id = ?, esta_activo = ? "
                + "WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, usuario.nombre());
            statement.setString(2, usuario.email());
            statement.setString(3, usuario.passwordHash());
            statement.setInt(4, rolId);
            statement.setBoolean(5, usuario.estaActivo());
            statement.setInt(6, usuario.id());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException(
                        "No existe el usuario con id " + usuario.id() + ".");
            }
            return usuario;
        }
    }

    private int obtenerRolPersistido(Usuario usuario) {
        if (usuario.rol().id() == null || usuario.rol().id() <= 0) {
            throw new IllegalArgumentException("El usuario debe tener un rol previamente guardado.");
        }
        return usuario.rol().id();
    }

    private Usuario mapear(ResultSet resultSet) throws SQLException {
        Rol rol = new Rol(resultSet.getInt("rol_id"), resultSet.getString("nombre_rol"));
        return new Usuario(
                resultSet.getInt("id"),
                resultSet.getString("nombre"),
                resultSet.getString("email"),
                resultSet.getString("password_hash"),
                rol,
                resultSet.getBoolean("esta_activo"));
    }

    private UsuarioReferencia mapearReferencia(ResultSet resultSet) throws SQLException {
        Rol rol = new Rol(resultSet.getInt("rol_id"), resultSet.getString("nombre_rol"));
        return new UsuarioReferencia(
                resultSet.getInt("id"),
                resultSet.getString("nombre"),
                resultSet.getString("email"),
                rol,
                resultSet.getBoolean("esta_activo"));
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
