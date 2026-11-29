package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.IncidenteRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Persiste incidentes y recupera su relación con la visita y el usuario que reportó. */
public final class JdbcIncidenteRepository implements IncidenteRepository {
    private static final String SELECT_COLUMNS =
            "SELECT id, visita_id, reportado_por_id, fecha, descripcion FROM incidentes";
    private final DatabaseConnection databaseConnection;
    private final VisitaRepository visitaRepository;
    private final UsuarioRepository usuarioRepository;

    public JdbcIncidenteRepository() {
        this(
                DatabaseConnection.getInstance(),
                new JdbcVisitaRepository(),
                new JdbcUsuarioRepository());
    }

    JdbcIncidenteRepository(
            DatabaseConnection databaseConnection,
            VisitaRepository visitaRepository,
            UsuarioRepository usuarioRepository) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
        this.visitaRepository = Objects.requireNonNull(visitaRepository);
        this.usuarioRepository = Objects.requireNonNull(usuarioRepository);
    }

    @Override
    public Optional<Incidente> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id del incidente debe ser positivo.");
        }

        return buscarUno(SELECT_COLUMNS + " WHERE id = ?", statement -> statement.setInt(1, id));
    }

    @Override
    public List<Incidente> buscarPorVisitaId(int visitaId) {
        if (visitaId <= 0) {
            throw new IllegalArgumentException("El id de la visita debe ser positivo.");
        }

        return buscarLista(
                SELECT_COLUMNS + " WHERE visita_id = ? ORDER BY fecha DESC",
                statement -> statement.setInt(1, visitaId));
    }

    @Override
    public List<Incidente> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta) {
        return buscarEntreFechas(desde, hasta, null);
    }

    @Override
    public List<Incidente> buscarEntreFechasPorEmpresa(LocalDateTime desde, LocalDateTime hasta, int empresaId) {
        return buscarEntreFechas(desde, hasta, empresaId);
    }

    private List<Incidente> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta, Integer empresaId) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new IllegalArgumentException("El rango de fechas no es valido.");
        }

        String sql = SELECT_COLUMNS + " WHERE fecha >= ? AND fecha <= ?"
                + (empresaId == null ? "" : """
                 AND EXISTS (
                     SELECT 1 FROM visitas v JOIN personas p ON p.id = v.persona_id
                     WHERE v.id = incidentes.visita_id AND p.empresa_id = ?
                 )
                """) + " ORDER BY fecha";
        return buscarLista(sql, statement -> {
            statement.setTimestamp(1, Timestamp.valueOf(desde));
            statement.setTimestamp(2, Timestamp.valueOf(hasta));
            if (empresaId != null) {
                statement.setInt(3, empresaId);
            }
        });
    }

    @Override
    public List<Incidente> buscarTodos() {
        return buscarLista(SELECT_COLUMNS + " ORDER BY fecha DESC", statement -> {});
    }

    @Override
    public Incidente guardar(Incidente incidente) {
        Objects.requireNonNull(incidente, "El incidente es obligatorio.");
        int visitaId = obtenerVisitaId(incidente.visita());
        int reportadoPorId = obtenerUsuarioId(incidente.reportadoPor());

        if (incidente.id() == null) {
            return insertar(incidente, visitaId, reportadoPorId);
        }

        String sql = "UPDATE incidentes SET visita_id = ?, reportado_por_id = ?, "
                + "fecha = ?, descripcion = ? WHERE id = ?";
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            asignarCampos(statement, incidente, visitaId, reportadoPorId);
            statement.setInt(5, incidente.id());
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException(
                        "No existe el incidente con id " + incidente.id() + ".");
            }
            return incidente;
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo actualizar el incidente.", exception);
        }
    }

    @Override
    public Incidente guardarConAuditoria(
            Incidente incidente, BitacoraAuditoria eventoAuditoria) {
        Objects.requireNonNull(incidente, "El incidente es obligatorio.");
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        if (incidente.id() != null) {
            throw new IllegalArgumentException("Solo se pueden registrar incidentes nuevos.");
        }

        int visitaId = obtenerVisitaId(incidente.visita());
        int reportadoPorId = obtenerUsuarioId(incidente.reportadoPor());
        try (Connection connection = databaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                Incidente creado = insertar(connection, incidente, visitaId, reportadoPorId);
                BitacoraAuditoria eventoCompleto = new BitacoraAuditoria(
                        null,
                        eventoAuditoria.usuario(),
                        eventoAuditoria.fechaHora(),
                        eventoAuditoria.accionRealizada(),
                        "incidentes",
                        creado.id(),
                        eventoAuditoria.detalles());
                JdbcBitacoraAuditoriaRepository.registrarEnTransaccion(
                        connection, eventoCompleto);
                connection.commit();
                return creado;
            } catch (SQLException exception) {
                revertir(connection, exception);
                throw exception;
            } catch (RuntimeException exception) {
                revertir(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new PersistenciaException(
                    "No se pudo guardar el incidente y su evento de auditoria.", exception);
        }
    }

    private Optional<Incidente> buscarUno(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar el incidente.", exception);
        }
    }

    private List<Incidente> buscarLista(String sql, ParametrosConsulta parametros) {
        List<Incidente> incidentes = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    incidentes.add(mapear(resultSet));
                }
            }
            return List.copyOf(incidentes);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar los incidentes.", exception);
        }
    }

    private Incidente insertar(Incidente incidente, int visitaId, int reportadoPorId) {
        try (Connection connection = databaseConnection.getConnection()) {
            return insertar(connection, incidente, visitaId, reportadoPorId);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo registrar el incidente.", exception);
        }
    }

    private Incidente insertar(
            Connection connection, Incidente incidente, int visitaId, int reportadoPorId)
            throws SQLException {
        String sql = "INSERT INTO incidentes (visita_id, reportado_por_id, fecha, descripcion) "
                + "VALUES (?, ?, ?, ?)";
        try (PreparedStatement statement =
                connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignarCampos(statement, incidente, visitaId, reportadoPorId);
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Incidente(
                        generatedKeys.getInt(1),
                        incidente.visita(),
                        incidente.reportadoPor(),
                        incidente.fecha(),
                        incidente.descripcion());
            }
        }
    }

    private void revertir(Connection connection, Exception causa) {
        try {
            connection.rollback();
        } catch (SQLException excepcionRollback) {
            causa.addSuppressed(excepcionRollback);
        }
    }

    private void asignarCampos(
            PreparedStatement statement, Incidente incidente, int visitaId, int reportadoPorId)
            throws SQLException {
        statement.setInt(1, visitaId);
        statement.setInt(2, reportadoPorId);
        statement.setTimestamp(3, Timestamp.valueOf(incidente.fecha()));
        statement.setString(4, incidente.descripcion());
    }

    private int obtenerVisitaId(Visita visita) {
        if (visita.id() == null || visita.id() <= 0) {
            throw new IllegalArgumentException("La visita del incidente debe estar guardada.");
        }
        return visita.id();
    }

    private int obtenerUsuarioId(UsuarioReferencia usuario) {
        if (usuario == null || usuario.id() == null || usuario.id() <= 0) {
            throw new IllegalArgumentException("El usuario que reporta debe estar guardado.");
        }
        return usuario.id();
    }

    private Incidente mapear(ResultSet resultSet) throws SQLException {
        int visitaId = resultSet.getInt("visita_id");
        int reportadoPorId = resultSet.getInt("reportado_por_id");
        Visita visita = visitaRepository.buscarPorId(visitaId)
                .orElseThrow(() -> new SQLException("No existe la visita asociada al incidente."));
        UsuarioReferencia reportadoPor = usuarioRepository.buscarReferenciaPorId(reportadoPorId)
                .orElseThrow(() -> new SQLException("No existe el usuario asociado al incidente."));
        return new Incidente(
                resultSet.getInt("id"),
                visita,
                reportadoPor,
                resultSet.getTimestamp("fecha").toLocalDateTime(),
                resultSet.getString("descripcion"));
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
