package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.repository.PermisoRepository;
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

/** Consulta permisos y sus asociaciones con roles en MySQL. */
public final class JdbcPermisoRepository implements PermisoRepository {
    private static final String SELECT_COLUMNS =
            "SELECT id, nombre_permiso, descripcion FROM permisos";
    private final DatabaseConnection databaseConnection;

    public JdbcPermisoRepository() {
        this(DatabaseConnection.getInstance());
    }

    JdbcPermisoRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
    }

    @Override
    public Optional<Permiso> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del permiso debe ser positivo.");
        }

        return buscarUno(SELECT_COLUMNS + " WHERE id = ?", statement -> statement.setInt(1, id));
    }

    @Override
    public Optional<Permiso> buscarPorNombre(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del permiso es obligatorio.");
        }

        return buscarUno(
                SELECT_COLUMNS + " WHERE nombre_permiso = ?",
                statement -> statement.setString(1, nombre.trim()));
    }

    @Override
    public List<Permiso> buscarTodos() {
        List<Permiso> permisos = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery(
                        SELECT_COLUMNS + " ORDER BY nombre_permiso")) {
            while (resultSet.next()) {
                permisos.add(mapear(resultSet));
            }
            return List.copyOf(permisos);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar los permisos.", exception);
        }
    }

    @Override
    public List<Permiso> buscarPorRolId(int rolId) {
        if (rolId <= 0) {
            throw new IllegalArgumentException("El id del rol debe ser positivo.");
        }

        String sql = "SELECT p.id, p.nombre_permiso, p.descripcion "
                + "FROM permisos p "
                + "JOIN rol_permisos rp ON rp.permiso_id = p.id "
                + "WHERE rp.rol_id = ? ORDER BY p.nombre_permiso";
        List<Permiso> permisos = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, rolId);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    permisos.add(mapear(resultSet));
                }
            }
            return List.copyOf(permisos);
        } catch (SQLException exception) {
            throw new PersistenciaException(
                    "No se pudieron consultar los permisos asignados al rol.", exception);
        }
    }

    @Override
    public Permiso guardar(Permiso permiso) {
        Objects.requireNonNull(permiso, "El permiso es obligatorio.");
        if (permiso.id() == null) {
            return insertar(permiso);
        }

        String sql = "UPDATE permisos SET nombre_permiso = ?, descripcion = ? WHERE id = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, permiso.nombre());
            statement.setString(2, permiso.descripcion());
            statement.setInt(3, permiso.id());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe el permiso con id " + permiso.id() + ".");
            }
            return permiso;
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo actualizar el permiso.", exception);
        }
    }

    @Override
    public void asignarARol(int rolId, int permisoId) {
        validarIds(rolId, permisoId);
        String sql = "INSERT INTO rol_permisos (rol_id, permiso_id) VALUES (?, ?) "
                + "ON DUPLICATE KEY UPDATE rol_id = VALUES(rol_id)";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, rolId);
            statement.setInt(2, permisoId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo asignar el permiso al rol.", exception);
        }
    }

    @Override
    public void revocarDeRol(int rolId, int permisoId) {
        validarIds(rolId, permisoId);
        String sql = "DELETE FROM rol_permisos WHERE rol_id = ? AND permiso_id = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, rolId);
            statement.setInt(2, permisoId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo revocar el permiso del rol.", exception);
        }
    }

    @Override
    public void eliminar(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del permiso debe ser positivo.");
        }

        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement("DELETE FROM permisos WHERE id = ?")) {
            statement.setInt(1, id);
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe el permiso con id " + id + ".");
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo eliminar el permiso.", exception);
        }
    }

    private Optional<Permiso> buscarUno(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar el permiso.", exception);
        }
    }

    private Permiso insertar(Permiso permiso) {
        String sql = "INSERT INTO permisos (nombre_permiso, descripcion) VALUES (?, ?)";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, permiso.nombre());
            statement.setString(2, permiso.descripcion());
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Permiso(
                        generatedKeys.getInt(1), permiso.nombre(), permiso.descripcion());
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo crear el permiso.", exception);
        }
    }

    private void validarIds(int rolId, int permisoId) {
        if (rolId <= 0 || permisoId <= 0) {
            throw new IllegalArgumentException("Los ids del rol y permiso deben ser positivos.");
        }
    }

    private Permiso mapear(ResultSet resultSet) throws SQLException {
        return new Permiso(
                resultSet.getInt("id"),
                resultSet.getString("nombre_permiso"),
                resultSet.getString("descripcion"));
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
