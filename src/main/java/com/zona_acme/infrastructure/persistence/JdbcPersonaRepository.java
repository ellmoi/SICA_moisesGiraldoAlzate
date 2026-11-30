package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.repository.DocumentoPersonaDuplicadoException;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.repository.PersonaRepository;
import com.zona_acme.domain.repository.FotoPerfilRepository;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Traduce entre filas de personas y sus fichas de dominio, incluidas sus relaciones. */
public final class JdbcPersonaRepository implements PersonaRepository, FotoPerfilRepository {
    private static final String SELECT_COLUMNS =
            "SELECT p.id, p.nombre, p.documento_identidad, p.empresa_id, "
                    + "e.nombre AS empresa_nombre, e.contacto_principal, "
                    + "p.tipo_persona, pea.nombre_estado, p.url_foto "
                    + "FROM personas p "
                    + "LEFT JOIN empresas e ON e.id = p.empresa_id "
                    + "JOIN persona_estados_acceso pea ON pea.id = p.estado_acceso_id";
    private final DatabaseConnection databaseConnection;

    public JdbcPersonaRepository() {
        this(DatabaseConnection.getInstance());
    }

    JdbcPersonaRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
    }

    @Override
    public Optional<Persona> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }

        return buscarUna(SELECT_COLUMNS + " WHERE p.id = ?", statement -> statement.setInt(1, id));
    }

    @Override
    public Optional<Persona> buscarPorDocumentoIdentidad(String documentoIdentidad) {
        if (documentoIdentidad == null || documentoIdentidad.isBlank()) {
            throw new IllegalArgumentException("El documento de identidad es obligatorio.");
        }

        return buscarUna(
                SELECT_COLUMNS + " WHERE p.documento_identidad = ?",
                statement -> statement.setString(1, documentoIdentidad.trim()));
    }

    @Override
    public List<Persona> buscarPorEstadoAcceso(Persona.EstadoAcceso estadoAcceso) {
        Objects.requireNonNull(estadoAcceso, "El estado de acceso es obligatorio.");
        List<Persona> personas = new ArrayList<>();
        String sql = SELECT_COLUMNS + " WHERE pea.nombre_estado = ? ORDER BY p.nombre";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nombreEstado(estadoAcceso));
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    personas.add(mapear(resultSet));
                }
            }
            return List.copyOf(personas);
        } catch (SQLException exception) {
            throw new PersistenciaException(
                    "No se pudieron consultar las personas por estado de acceso.", exception);
        }
    }

    @Override
    public List<Persona> buscarTodos() {
        List<Persona> personas = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                Statement statement = connection.createStatement();
                ResultSet resultSet = statement.executeQuery(SELECT_COLUMNS + " ORDER BY p.nombre")) {
            while (resultSet.next()) {
                personas.add(mapear(resultSet));
            }
            return List.copyOf(personas);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar las personas.", exception);
        }
    }

    @Override
    public Persona guardar(Persona persona) {
        Objects.requireNonNull(persona, "La persona es obligatoria.");
        if (persona.id() == null) {
            return insertar(persona);
        }

        try (Connection connection = databaseConnection.getConnection()) {
            return actualizar(connection, persona);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo actualizar la persona.", exception);
        }
    }

    @Override
    public boolean asociarSiFalta(int personaId, String documento, String referencia, BitacoraAuditoria evento) {
        return JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection, "No se pudo asociar el avatar de demostración.", connection -> {
                    String sql = """
                            UPDATE personas SET url_foto = ?
                            WHERE id = ? AND documento_identidad = ?
                              AND (url_foto IS NULL OR TRIM(url_foto) = '')
                            """;
                    try (PreparedStatement statement = connection.prepareStatement(sql)) {
                        statement.setString(1, referencia);
                        statement.setInt(2, personaId);
                        statement.setString(3, documento);
                        if (statement.executeUpdate() == 0) {
                            return false;
                        }
                    }
                    JdbcAuditoriaTransaccion.registrarEventos(connection, List.of(evento), "personas", personaId);
                    return true;
                });
    }

    @Override
    public Persona guardarConAuditoria(
            Persona persona, List<BitacoraAuditoria> eventosAuditoria) {
        Objects.requireNonNull(persona, "La persona es obligatoria.");
        Objects.requireNonNull(eventosAuditoria, "Los eventos de auditoria son obligatorios.");
        return JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection,
                "No se pudo guardar la persona y sus eventos de auditoria.",
                connection -> {
                    Persona guardada;
                    try {
                        guardada = persona.id() == null ? insertar(connection, persona) : actualizar(connection, persona);
                    } catch (SQLException error) {
                        if (persona.id() == null && error.getErrorCode() == 1062) {
                            throw new DocumentoPersonaDuplicadoException(error);
                        }
                        throw error;
                    }
                    JdbcAuditoriaTransaccion.registrarEventos(
                            connection, eventosAuditoria, "personas", guardada.id());
                    return guardada;
                });
    }

    @Override
    public void eliminar(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }

        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement =
                        connection.prepareStatement("DELETE FROM personas WHERE id = ?")) {
            statement.setInt(1, id);
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException("No existe la persona con id " + id + ".");
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo eliminar la persona.", exception);
        }
    }

    @Override
    public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        JdbcAuditoriaTransaccion.ejecutar(
                databaseConnection::getConnection,
                "No se pudo eliminar la persona y registrar su auditoria.",
                connection -> {
                    try (PreparedStatement statement =
                            connection.prepareStatement("DELETE FROM personas WHERE id = ?")) {
                        statement.setInt(1, id);
                        if (statement.executeUpdate() == 0) {
                            throw new IllegalStateException(
                                    "No existe la persona con id " + id + ".");
                        }
                    }
                    JdbcAuditoriaTransaccion.registrarEventos(
                            connection, List.of(eventoAuditoria), "personas", id);
                    return null;
                });
    }

    private Optional<Persona> buscarUna(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar la persona.", exception);
        }
    }

    private Persona insertar(Persona persona) {
        try (Connection connection = databaseConnection.getConnection()) {
            return insertar(connection, persona);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo crear la persona.", exception);
        }
    }

    private Persona insertar(Connection connection, Persona persona) throws SQLException {
        String sql = "INSERT INTO personas "
                + "(nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id, url_foto) "
                + "VALUES (?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement =
                connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, persona.nombre());
            statement.setString(2, persona.documentoIdentidad());
            asignarEmpresa(statement, 3, persona.empresa());
            statement.setString(4, nombreTipo(persona.tipoPersona()));
            statement.setInt(5, obtenerEstadoId(connection, persona.estadoAcceso()));
            statement.setString(6, persona.urlFoto());
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Persona(
                        generatedKeys.getInt(1),
                        persona.nombre(),
                        persona.documentoIdentidad(),
                        persona.empresa(),
                        persona.tipoPersona(),
                        persona.estadoAcceso(),
                        persona.urlFoto());
            }
        }
    }

    private Persona actualizar(Connection connection, Persona persona) throws SQLException {
        String sql = "UPDATE personas SET nombre = ?, documento_identidad = ?, empresa_id = ?, "
                + "tipo_persona = ?, estado_acceso_id = ?, url_foto = ? WHERE id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, persona.nombre());
            statement.setString(2, persona.documentoIdentidad());
            asignarEmpresa(statement, 3, persona.empresa());
            statement.setString(4, nombreTipo(persona.tipoPersona()));
            statement.setInt(5, obtenerEstadoId(connection, persona.estadoAcceso()));
            statement.setString(6, persona.urlFoto());
            statement.setInt(7, persona.id());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException(
                        "No existe la persona con id " + persona.id() + ".");
            }
            return persona;
        }
    }

    private int obtenerEstadoId(Connection connection, Persona.EstadoAcceso estado)
            throws SQLException {
        String sql = "SELECT id FROM persona_estados_acceso WHERE nombre_estado = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, nombreEstado(estado));
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("No existe el estado de acceso requerido.");
                }
                return resultSet.getInt("id");
            }
        }
    }

    private void asignarEmpresa(PreparedStatement statement, int indice, Empresa empresa)
            throws SQLException {
        if (empresa == null) {
            statement.setNull(indice, Types.INTEGER);
        } else if (empresa.id() == null || empresa.id() <= 0) {
            throw new IllegalArgumentException("La empresa asociada debe estar guardada previamente.");
        } else {
            statement.setInt(indice, empresa.id());
        }
    }

    private Persona mapear(ResultSet resultSet) throws SQLException {
        int empresaId = resultSet.getInt("empresa_id");
        Empresa empresa = resultSet.wasNull()
                ? null
                : new Empresa(
                        empresaId,
                        resultSet.getString("empresa_nombre"),
                        resultSet.getString("contacto_principal"));

        return new Persona(
                resultSet.getInt("id"),
                resultSet.getString("nombre"),
                resultSet.getString("documento_identidad"),
                empresa,
                tipoPersonaDesde(resultSet.getString("tipo_persona")),
                estadoDesde(resultSet.getString("nombre_estado")),
                resultSet.getString("url_foto"));
    }

    private Persona.TipoPersona tipoPersonaDesde(String valor) throws SQLException {
        return switch (valor) {
            case "Trabajador" -> Persona.TipoPersona.TRABAJADOR;
            case "Invitado" -> Persona.TipoPersona.INVITADO;
            default -> throw new SQLException("Tipo de persona no reconocido en la base de datos.");
        };
    }

    private Persona.EstadoAcceso estadoDesde(String valor) throws SQLException {
        return switch (valor) {
            case "Activo" -> Persona.EstadoAcceso.ACTIVO;
            case "Con Prohibicion de Ingreso" -> Persona.EstadoAcceso.CON_PROHIBICION_INGRESO;
            default -> throw new SQLException("Estado de acceso no reconocido en la base de datos.");
        };
    }

    private String nombreTipo(Persona.TipoPersona tipoPersona) {
        return switch (tipoPersona) {
            case TRABAJADOR -> "Trabajador";
            case INVITADO -> "Invitado";
        };
    }

    private String nombreEstado(Persona.EstadoAcceso estadoAcceso) {
        return switch (estadoAcceso) {
            case ACTIVO -> "Activo";
            case CON_PROHIBICION_INGRESO -> "Con Prohibicion de Ingreso";
        };
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
