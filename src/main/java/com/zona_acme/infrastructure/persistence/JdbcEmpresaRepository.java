package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.repository.EmpresaRepository;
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

/** Ejecuta las operaciones SQL de empresas y reconstruye las entidades con el resultado. */
public final class JdbcEmpresaRepository implements EmpresaRepository {
    private static final String SELECT_COLUMNS =
            "SELECT id, nombre, contacto_principal FROM empresas";
    private final DatabaseConnection databaseConnection;

    public JdbcEmpresaRepository() {
        this(DatabaseConnection.getInstance());
    }

    JdbcEmpresaRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
    }

    @Override
    public Optional<Empresa> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la empresa debe ser positivo.");
        }

        return buscarUna(SELECT_COLUMNS + " WHERE id = ?", statement -> statement.setInt(1, id));
    }

    @Override
    public Optional<Empresa> buscarPorNombre(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            throw new IllegalArgumentException("El nombre de la empresa es obligatorio.");
        }

        return buscarUna(
                SELECT_COLUMNS + " WHERE nombre = ?",
                statement -> statement.setString(1, nombre.trim()));
    }

    @Override
    public List<Empresa> buscarTodos() {
        List<Empresa> empresas = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery(SELECT_COLUMNS + " ORDER BY nombre")) {
            while (resultSet.next()) {
                empresas.add(mapear(resultSet));
            }
            return List.copyOf(empresas);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar las empresas.", exception);
        }
    }

    @Override
    public Empresa guardar(Empresa empresa) {
        Objects.requireNonNull(empresa, "La empresa es obligatoria.");
        if (empresa.id() == null) {
            return insertar(empresa);
        }

        try (Connection connection = databaseConnection.getConnection()) {
            return actualizar(connection, empresa);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo actualizar la empresa.", exception);
        }
    }

    @Override
    public Empresa guardarConAuditoria(Empresa empresa, BitacoraAuditoria eventoAuditoria) {
        Objects.requireNonNull(empresa, "La empresa es obligatoria.");
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        return JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection,
                "No se pudo guardar la empresa y su evento de auditoria.",
                connection -> {
                    Empresa guardada = empresa.id() == null
                            ? insertar(connection, empresa)
                            : actualizar(connection, empresa);
                    JdbcAuditoriaTransaccion.registrarEventos(
                            connection, List.of(eventoAuditoria), "empresas", guardada.id());
                    return guardada;
                });
    }

    @Override
    public void eliminar(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la empresa debe ser positivo.");
        }

        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement("DELETE FROM empresas WHERE id = ?")) {
            statement.setInt(1, id);
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe la empresa con id " + id + ".");
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo eliminar la empresa.", exception);
        }
    }

    @Override
    public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la empresa debe ser positivo.");
        }
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection,
                "No se pudo eliminar la empresa y registrar su auditoria.",
                connection -> {
                    try (PreparedStatement statement =
                            connection.prepareStatement("DELETE FROM empresas WHERE id = ?")) {
                        statement.setInt(1, id);
                        if (statement.executeUpdate() == 0) {
                            throw new IllegalStateException(
                                    "No existe la empresa con id " + id + ".");
                        }
                    }
                    JdbcAuditoriaTransaccion.registrarEventos(
                            connection, List.of(eventoAuditoria), "empresas", id);
                    return null;
                });
    }

    private Optional<Empresa> buscarUna(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar la empresa.", exception);
        }
    }

    private Empresa insertar(Empresa empresa) {
        try (Connection connection = databaseConnection.getConnection()) {
            return insertar(connection, empresa);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo crear la empresa.", exception);
        }
    }

    private Empresa insertar(Connection connection, Empresa empresa) throws SQLException {
        String sql = "INSERT INTO empresas (nombre, contacto_principal) VALUES (?, ?)";
        try (PreparedStatement statement =
                connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, empresa.nombre());
            statement.setString(2, empresa.contactoPrincipal());
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Empresa(
                        generatedKeys.getInt(1), empresa.nombre(), empresa.contactoPrincipal());
            }
        }
    }

    private Empresa actualizar(Connection connection, Empresa empresa) throws SQLException {
        String sql = "UPDATE empresas SET nombre = ?, contacto_principal = ? WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, empresa.nombre());
            statement.setString(2, empresa.contactoPrincipal());
            statement.setInt(3, empresa.id());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException(
                        "No existe la empresa con id " + empresa.id() + ".");
            }
            return empresa;
        }
    }

    private Empresa mapear(ResultSet resultSet) throws SQLException {
        return new Empresa(
                resultSet.getInt("id"),
                resultSet.getString("nombre"),
                resultSet.getString("contacto_principal"));
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
