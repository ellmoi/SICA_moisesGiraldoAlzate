package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.repository.RolRepository;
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

/** Recupera los roles configurados en MySQL. */
public final class JdbcRolRepository implements RolRepository {
    private static final String SELECT_COLUMNS = "SELECT id, nombre_rol FROM roles";
    private final DatabaseConnection databaseConnection;

    public JdbcRolRepository() {
        this(DatabaseConnection.getInstance());
    }

    JdbcRolRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
    }

    @Override
    public Optional<Rol> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del rol debe ser positivo.");
        }

        String sql = SELECT_COLUMNS + " WHERE id = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar el rol.", exception);
        }
    }

    @Override
    public Optional<Rol> buscarPorNombre(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre del rol es obligatorio.");
        }

        String sql = SELECT_COLUMNS + " WHERE nombre_rol = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nombre.trim());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar el rol.", exception);
        }
    }

    @Override
    public List<Rol> buscarTodos() {
        List<Rol> roles = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery(SELECT_COLUMNS + " ORDER BY nombre_rol")) {
            while (resultSet.next()) {
                roles.add(mapear(resultSet));
            }
            return List.copyOf(roles);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar los roles.", exception);
        }
    }

    @Override
    public Rol guardar(Rol rol) {
        Objects.requireNonNull(rol, "El rol es obligatorio.");
        if (rol.id() == null) {
            return insertar(rol);
        }

        String sql = "UPDATE roles SET nombre_rol = ? WHERE id = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, rol.nombre());
            statement.setInt(2, rol.id());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe el rol con id " + rol.id() + ".");
            }
            return rol;
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo actualizar el rol.", exception);
        }
    }

    @Override
    public void eliminar(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del rol debe ser positivo.");
        }

        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement("DELETE FROM roles WHERE id = ?")) {
            statement.setInt(1, id);
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe el rol con id " + id + ".");
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo eliminar el rol.", exception);
        }
    }

    private Rol insertar(Rol rol) {
        String sql = "INSERT INTO roles (nombre_rol) VALUES (?)";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, rol.nombre());
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Rol(generatedKeys.getInt(1), rol.nombre());
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo crear el rol.", exception);
        }
    }

    private Rol mapear(ResultSet resultSet) throws SQLException {
        return new Rol(resultSet.getInt("id"), resultSet.getString("nombre_rol"));
    }
}
