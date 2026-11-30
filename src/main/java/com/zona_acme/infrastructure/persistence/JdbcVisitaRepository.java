package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.TransicionesVisita;
import com.zona_acme.domain.repository.VisitaRepository;
import com.zona_acme.domain.repository.ConsultaVisitanteRepository;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import com.zona_acme.infrastructure.database.DiagnosticoMySql;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Ejecuta las consultas de visitas y protege sus transiciones frente a operaciones concurrentes. */
public final class JdbcVisitaRepository implements VisitaRepository, ConsultaVisitanteRepository {
    private static final String SELECT_COLUMNS =
            "SELECT v.id, v.fecha_visita_programada, v.fecha_entrada, v.fecha_salida, "
                    + "v.vehiculo_placa, ve.nombre_estado AS visita_estado, "
                    + "p.id AS persona_id, p.nombre AS persona_nombre, "
                    + "p.documento_identidad, p.empresa_id AS persona_empresa_id, "
                    + "e.nombre AS persona_empresa_nombre, "
                    + "e.contacto_principal AS persona_empresa_contacto, "
                    + "p.tipo_persona, pea.nombre_estado AS persona_estado, p.url_foto, "
                    + "h.id AS anfitrion_id, h.nombre AS anfitrion_nombre, "
                    + "h.email AS anfitrion_email, "
                    + "h.rol_id AS anfitrion_rol_id, hr.nombre_rol AS anfitrion_rol_nombre, "
                    + "h.esta_activo AS anfitrion_esta_activo, "
                    + "a.id AS aprobador_id, a.nombre AS aprobador_nombre, "
                    + "a.email AS aprobador_email, "
                    + "a.rol_id AS aprobador_rol_id, ar.nombre_rol AS aprobador_rol_nombre, "
                    + "a.esta_activo AS aprobador_esta_activo "
                    + "FROM visitas v "
                    + "JOIN personas p ON p.id = v.persona_id "
                    + "LEFT JOIN empresas e ON e.id = p.empresa_id "
                    + "JOIN persona_estados_acceso pea ON pea.id = p.estado_acceso_id "
                    + "JOIN visita_estados ve ON ve.id = v.estado_visita_id "
                    + "LEFT JOIN usuarios h ON h.id = v.funcionario_anfitrion_id "
                    + "LEFT JOIN roles hr ON hr.id = h.rol_id "
                    + "LEFT JOIN usuarios a ON a.id = v.visita_aprobada_por "
                    + "LEFT JOIN roles ar ON ar.id = a.rol_id";
    private final DatabaseConnection databaseConnection;

    @Override
    public List<Visita> buscarPorAnfitrionId(int anfitrionId) {
        return buscarLista(
                SELECT_COLUMNS + " WHERE v.funcionario_anfitrion_id = ? "
                        + "ORDER BY v.fecha_visita_programada DESC, v.id DESC",
                statement -> statement.setInt(1, anfitrionId));
    }

    @Override
    public List<Visita> buscarProximasAprobadasPorAnfitrion(
            int anfitrionId, LocalDateTime desde, int limite) {
        return buscarLista(SELECT_COLUMNS
                        + " WHERE v.funcionario_anfitrion_id = ? AND ve.nombre_estado = ?"
                        + " AND v.fecha_visita_programada >= ?"
                        + " ORDER BY v.fecha_visita_programada, v.id LIMIT ?",
                statement -> {
                    statement.setInt(1, anfitrionId);
                    statement.setString(2, Visita.EstadoVisita.APROBADO.nombreEnCatalogo());
                    statement.setTimestamp(3, Timestamp.valueOf(desde));
                    statement.setInt(4, limite);
                });
    }

    @Override
    public List<Visita> buscarPorMovimientos(LocalDateTime desde, LocalDateTime hastaExclusivo, Integer anfitrionId) {
        String sql = SELECT_COLUMNS + " WHERE ((v.fecha_entrada >= ? AND v.fecha_entrada < ?)"
                + " OR (v.fecha_salida >= ? AND v.fecha_salida < ?))"
                + (anfitrionId == null ? "" : " AND v.funcionario_anfitrion_id = ?");
        return buscarLista(sql, statement -> {
            statement.setTimestamp(1, Timestamp.valueOf(desde));
            statement.setTimestamp(2, Timestamp.valueOf(hastaExclusivo));
            statement.setTimestamp(3, Timestamp.valueOf(desde));
            statement.setTimestamp(4, Timestamp.valueOf(hastaExclusivo));
            if (anfitrionId != null) {
                statement.setInt(5, anfitrionId);
            }
        });
    }

    @Override
    public List<Visita> buscarAgenda(LocalDateTime desde, LocalDateTime hastaExclusivo,
            Integer empresaId, Integer anfitrionId, Visita.EstadoVisita estado) {
        String sql = SELECT_COLUMNS + " WHERE v.fecha_visita_programada >= ? AND v.fecha_visita_programada < ?"
                + (empresaId == null ? "" : " AND p.empresa_id = ?")
                + (anfitrionId == null ? "" : " AND v.funcionario_anfitrion_id = ?")
                + (estado == null ? "" : " AND ve.nombre_estado = ?")
                + " ORDER BY v.fecha_visita_programada, v.id";
        return buscarLista(sql, statement -> {
            statement.setTimestamp(1, Timestamp.valueOf(desde));
            statement.setTimestamp(2, Timestamp.valueOf(hastaExclusivo));
            int indice = 3;
            if (empresaId != null) {
                statement.setInt(indice++, empresaId);
            }
            if (anfitrionId != null) {
                statement.setInt(indice++, anfitrionId);
            }
            if (estado != null) {
                statement.setString(indice, estado.nombreEnCatalogo());
            }
        });
    }

    @Override
    public Optional<Visita> buscarPorIdYAnfitrionId(int visitaId, int anfitrionId) {
        return buscarUna(SELECT_COLUMNS + " WHERE v.id = ? AND v.funcionario_anfitrion_id = ?",
                statement -> {
                    statement.setInt(1, visitaId);
                    statement.setInt(2, anfitrionId);
                });
    }

    public JdbcVisitaRepository() {
        this(DatabaseConnection.getInstance());
    }

    JdbcVisitaRepository(DatabaseConnection databaseConnection) {
        this.databaseConnection = Objects.requireNonNull(databaseConnection);
    }

    @Override
    public Optional<SituacionVisita> buscar(int visitaId, String documento) {
        String sql = """
                SELECT ve.nombre_estado AS visita_estado, v.fecha_visita_programada,
                       v.fecha_entrada IS NOT NULL AS ingreso_registrado,
                       pea.nombre_estado AS persona_estado
                FROM visitas v
                JOIN personas p ON p.id = v.persona_id
                JOIN visita_estados ve ON ve.id = v.estado_visita_id
                JOIN persona_estados_acceso pea ON pea.id = p.estado_acceso_id
                WHERE v.id = ? AND p.documento_identidad = ?
                """;
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, visitaId);
            statement.setString(2, documento);
            try (ResultSet registro = statement.executeQuery()) {
                if (!registro.next()) {
                    return Optional.empty();
                }
                return Optional.of(new SituacionVisita(
                        estadoDesde(registro.getString("visita_estado")),
                        obtenerFecha(registro, "fecha_visita_programada"),
                        registro.getBoolean("ingreso_registrado"),
                        estadoAccesoDesde(registro.getString("persona_estado")) == Persona.EstadoAcceso.ACTIVO));
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar el estado de la visita.", exception);
        }
    }

    @Override
    public Optional<Visita> buscarPorId(int id) {
        if (id <= 0) {
            throw new IllegalArgumentException("El id de la visita debe ser positivo.");
        }

        return buscarUna(SELECT_COLUMNS + " WHERE v.id = ?", statement -> statement.setInt(1, id));
    }

    @Override
    public List<Visita> buscarPorPersonaId(int personaId) {
        if (personaId <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }

        return buscarLista(
                SELECT_COLUMNS + " WHERE v.persona_id = ? ORDER BY v.fecha_visita_programada DESC",
                statement -> statement.setInt(1, personaId));
    }

    @Override
    public Optional<Visita> buscarVisitaDentroPorPersona(int personaId) {
        if (personaId <= 0) {
            throw new IllegalArgumentException("El id de la persona debe ser positivo.");
        }

        String sql = SELECT_COLUMNS
                + " WHERE v.persona_id = ? AND ve.nombre_estado = ? "
                + "ORDER BY v.fecha_entrada DESC LIMIT 1";
        return buscarUna(sql, statement -> {
            statement.setInt(1, personaId);
            statement.setString(2, Visita.EstadoVisita.DENTRO.nombreEnCatalogo());
        });
    }

    @Override
    public List<Visita> buscarDentro() {
        return buscarDentro(null);
    }

    @Override
    public List<Visita> buscarDentroPorAnfitrion(int anfitrionId) {
        return buscarDentro(anfitrionId);
    }

    private List<Visita> buscarDentro(Integer anfitrionId) {
        String sql = SELECT_COLUMNS + " WHERE ve.nombre_estado = ?"
                + (anfitrionId == null ? "" : " AND v.funcionario_anfitrion_id = ?")
                + " ORDER BY v.fecha_entrada DESC";
        return buscarLista(sql, statement -> {
            statement.setString(1, Visita.EstadoVisita.DENTRO.nombreEnCatalogo());
            if (anfitrionId != null) {
                statement.setInt(2, anfitrionId);
            }
        });
    }

    @Override
    public List<Visita> buscarPendientesDeAprobacionPorFuncionario(int funcionarioId) {
        if (funcionarioId <= 0) {
            throw new IllegalArgumentException("El id del funcionario debe ser positivo.");
        }

        String sql = SELECT_COLUMNS
                + " WHERE v.funcionario_anfitrion_id = ? "
                + "AND ve.nombre_estado IN (?, ?) "
                + "ORDER BY v.fecha_visita_programada";
        return buscarLista(sql, statement -> {
            statement.setInt(1, funcionarioId);
            statement.setString(2, Visita.EstadoVisita.PENDIENTE_APROBACION.nombreEnCatalogo());
            statement.setString(
                    3,
                    Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO.nombreEnCatalogo());
        });
    }

    @Override
    public List<Visita> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta) {
        return buscarEntreFechas(desde, hasta, null);
    }

    @Override
    public List<Visita> buscarEntreFechasPorEmpresa(LocalDateTime desde, LocalDateTime hasta, int empresaId) {
        return buscarEntreFechas(desde, hasta, empresaId);
    }

    private List<Visita> buscarEntreFechas(LocalDateTime desde, LocalDateTime hasta, Integer empresaId) {
        validarRangoFechas(desde, hasta);
        String sql = SELECT_COLUMNS
                + " WHERE v.fecha_visita_programada >= ? AND v.fecha_visita_programada <= ?"
                + (empresaId == null ? "" : " AND p.empresa_id = ?")
                + " ORDER BY v.fecha_visita_programada";
        return buscarLista(sql, statement -> {
            statement.setTimestamp(1, Timestamp.valueOf(desde));
            statement.setTimestamp(2, Timestamp.valueOf(hasta));
            if (empresaId != null) {
                statement.setInt(3, empresaId);
            }
        });
    }

    @Override
    public List<Visita> buscarTodas() {
        return buscarLista(SELECT_COLUMNS + " ORDER BY v.fecha_visita_programada DESC", statement -> {});
    }

    @Override
    public Visita guardar(Visita visita) {
        Objects.requireNonNull(visita, "La visita es obligatoria.");
        throw new IllegalStateException("Las escrituras de visitas requieren una operación auditada.");
    }

    @Override
    public Visita guardarConAuditoria(
            Visita visita,
            Visita.EstadoVisita estadoEsperado,
            BitacoraAuditoria eventoAuditoria) {
        Objects.requireNonNull(visita, "La visita es obligatoria.");
        Objects.requireNonNull(eventoAuditoria, "El evento de auditoria es obligatorio.");
        int personaId = obtenerIdPersona(visita.persona());

        if ((visita.id() == null) != (estadoEsperado == null)) {
            throw new IllegalArgumentException(
                    "La creacion no lleva estado anterior y una transicion requiere estado esperado.");
        }
        String permiso = TransicionesVisita.permiso(estadoEsperado, visita.estado());
        if (visita.estado() == Visita.EstadoVisita.DENTRO
                || visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA) {
            throw new IllegalStateException("El ingreso y la regularización requieren la misma transacción.");
        }

        try (Connection connection = databaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                int actorId = bloquearPermisoVigente(connection, eventoAuditoria, permiso);
                if (estadoEsperado == null) {
                    bloquearAnfitrionActivo(connection, visita);
                } else if (visita.estado() == Visita.EstadoVisita.APROBADO
                        || visita.estado() == Visita.EstadoVisita.RECHAZADO) {
                    if (visita.funcionarioAnfitrion() == null || !Integer.valueOf(actorId)
                            .equals(visita.funcionarioAnfitrion().id())) {
                        throw new SecurityException("Solo el anfitrión puede decidir la visita.");
                    }
                }
                if (estadoEsperado == null || visita.estado() == Visita.EstadoVisita.APROBADO) {
                    bloquearPersonaYVerificarAcceso(connection, personaId);
                }
                if (estadoEsperado == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                        && visita.estado() == Visita.EstadoVisita.APROBADO
                        && !visita.fechaVisitaProgramada().toLocalDate()
                                .equals(eventoAuditoria.fechaHora().toLocalDate())) {
                    throw new IllegalStateException("El pase temporal solo se puede aprobar el día de la solicitud.");
                }
                Visita guardada = visita.id() == null
                        ? insertar(connection, visita, personaId)
                        : actualizar(connection, visita, personaId, estadoEsperado);
                BitacoraAuditoria eventoCompleto = new BitacoraAuditoria(
                        null,
                        eventoAuditoria.usuario(),
                        eventoAuditoria.fechaHora(),
                        eventoAuditoria.accionRealizada(),
                        "visitas",
                        guardada.id(),
                        eventoAuditoria.detalles());
                JdbcBitacoraAuditoriaRepository.registrarEnTransaccion(
                        connection, eventoCompleto);
                confirmar(connection);
                return guardada;
            } catch (SQLException exception) {
                revertir(connection, exception);
                throw exception;
            } catch (RuntimeException exception) {
                revertir(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new PersistenciaException(
                    "No se pudo guardar la visita y su evento de auditoria.", exception);
        }
    }

    @Override
    // Registra la entrada, un posible cierre anterior y la auditoría en una transacción.
    public Visita registrarEntradaConRegularizacion(
            Visita visita,
            BitacoraAuditoria eventoEntrada,
            BitacoraAuditoria eventoCierre) {
        int personaId = obtenerIdPersona(visita.persona());
        Integer ingresoAbierto = buscarVisitaDentroPorPersona(personaId).map(Visita::id).orElse(null);
        return registrarEntradaConRegularizacion(visita, eventoEntrada, eventoCierre, ingresoAbierto);
    }

    @Override
    public Visita registrarEntradaConRegularizacion(
            Visita visita, BitacoraAuditoria eventoEntrada, BitacoraAuditoria eventoCierre,
            Integer ingresoAbiertoEsperado) {
        Objects.requireNonNull(visita, "La visita es obligatoria.");
        Objects.requireNonNull(eventoEntrada, "El evento de entrada es obligatorio.");
        Objects.requireNonNull(eventoCierre, "El evento de cierre es obligatorio.");
        if (visita.id() == null || visita.estado() != Visita.EstadoVisita.DENTRO) {
            throw new IllegalArgumentException(
                    "El registro de entrada requiere una visita existente en estado Dentro.");
        }

        int personaId = obtenerIdPersona(visita.persona());
        try (Connection connection = databaseConnection.getConnection()) {
            connection.setAutoCommit(false);
            try {
                bloquearPermisoVigente(connection, eventoEntrada,
                        TransicionesVisita.permiso(Visita.EstadoVisita.APROBADO, visita.estado()));
                bloquearPersonaYVerificarAcceso(connection, personaId);
                verificarVigenciaPaseTemporal(connection, visita);
                Optional<Visita> visitaAbierta =
                        buscarVisitaDentroPorPersona(connection, personaId);
                if (!Objects.equals(ingresoAbiertoEsperado, visitaAbierta.map(Visita::id).orElse(null))) {
                    throw new IllegalStateException("Cambió el ingreso abierto de la persona; vuelva a consultarlo.");
                }
                if (visitaAbierta.isPresent()) {
                    Visita abierta = visitaAbierta.get();
                    if (abierta.id().equals(visita.id())) {
                        throw new IllegalStateException(
                                "La visita ya aparece como activa dentro del complejo.");
                    }

                    Visita cerrada = new Visita(
                            abierta.id(),
                            abierta.persona(),
                            abierta.fechaVisitaProgramada(),
                            abierta.fechaEntrada(),
                            eventoCierre.fechaHora(),
                            Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA,
                            abierta.vehiculoPlaca(),
                            abierta.funcionarioAnfitrion(),
                            abierta.visitaAprobadaPor());
                    actualizar(
                            connection,
                            cerrada,
                            personaId,
                            Visita.EstadoVisita.DENTRO);
                    registrarEvento(connection, eventoCierre, cerrada.id());
                }

                Visita guardada = actualizar(
                        connection,
                        visita,
                        personaId,
                        Visita.EstadoVisita.APROBADO);
                registrarEvento(connection, eventoEntrada, guardada.id());
                confirmar(connection);
                return guardada;
            } catch (SQLException exception) {
                revertir(connection, exception);
                throw exception;
            } catch (RuntimeException exception) {
                revertir(connection, exception);
                throw exception;
            }
        } catch (SQLException exception) {
            throw new PersistenciaException(
                    "No se pudo registrar la entrada y regularizar la visita anterior.",
                    exception);
        }
    }

    private int bloquearPermisoVigente(Connection connection, BitacoraAuditoria evento, String permiso)
            throws SQLException {
        if (evento.usuario() == null || evento.usuario().id() == null) {
            throw new SecurityException("La operación requiere un operador autenticado.");
        }
        int actorId = evento.usuario().id();
        String sql = """
                SELECT u.id FROM usuarios u
                JOIN rol_permisos rp ON rp.rol_id = u.rol_id
                JOIN permisos p ON p.id = rp.permiso_id
                WHERE u.id = ? AND u.esta_activo AND p.nombre_permiso = ? FOR SHARE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, actorId);
            statement.setString(2, permiso);
            try (ResultSet filas = statement.executeQuery()) {
                if (!filas.next()) {
                    throw new SecurityException("La cuenta perdió el permiso o fue desactivada.");
                }
                return actorId;
            }
        }
    }

    private void bloquearAnfitrionActivo(Connection connection, Visita visita) throws SQLException {
        var anfitrion = visita.funcionarioAnfitrion();
        if (anfitrion == null || anfitrion.id() == null) {
            throw new SecurityException("La visita requiere un anfitrión activo.");
        }
        String sql = """
                SELECT u.id FROM usuarios u JOIN roles r ON r.id = u.rol_id
                WHERE u.id = ? AND u.esta_activo AND r.nombre_rol = ? FOR SHARE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, anfitrion.id());
            statement.setString(2, "Funcionario de Empresa");
            try (ResultSet filas = statement.executeQuery()) {
                if (!filas.next()) {
                    throw new SecurityException("El anfitrión ya no es un funcionario activo.");
                }
            }
        }
    }

    private void bloquearPersonaYVerificarAcceso(Connection connection, int personaId) throws SQLException {
        String sql = """
                SELECT estado_acceso_id = (
                    SELECT id FROM persona_estados_acceso WHERE nombre_estado = ?
                ) AS acceso_permitido
                FROM personas WHERE id = ? FOR UPDATE
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, "Activo");
            statement.setInt(2, personaId);
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("No existe la persona asociada a la visita.");
                }
                if (!resultSet.getBoolean("acceso_permitido")) {
                    throw new SecurityException("No se puede registrar la entrada de una persona con ingreso prohibido.");
                }
            }
        }
    }

    private void verificarVigenciaPaseTemporal(Connection connection, Visita visita) throws SQLException {
        if (visita.fechaEntrada() == null) {
            throw new IllegalArgumentException("El ingreso requiere una fecha de entrada.");
        }
        String sql = """
                SELECT 1 FROM visitas v JOIN bitacora_auditoria b ON b.registro_id_afectado = v.id
                WHERE v.id = ? AND b.tabla_afectada = 'visitas'
                  AND b.accion_realizada = 'APROBACION_PASE_TEMPORAL'
                  AND DATE(v.fecha_visita_programada) <> DATE(?)
                LIMIT 1
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, visita.id());
            statement.setTimestamp(2, Timestamp.valueOf(visita.fechaEntrada()));
            try (ResultSet filas = statement.executeQuery()) {
                if (filas.next()) {
                    throw new IllegalStateException("El pase temporal perdió vigencia al finalizar el día.");
                }
            }
        }
    }

    private Optional<Visita> buscarVisitaDentroPorPersona(
            Connection connection, int personaId) throws SQLException {
        String sql = SELECT_COLUMNS
                + " WHERE v.persona_id = ? AND ve.nombre_estado = ? "
                + "ORDER BY v.fecha_entrada DESC LIMIT 1 FOR UPDATE";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, personaId);
            statement.setString(2, Visita.EstadoVisita.DENTRO.nombreEnCatalogo());
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        }
    }

    private void registrarEvento(
            Connection connection, BitacoraAuditoria evento, Integer visitaId)
            throws SQLException {
        BitacoraAuditoria eventoCompleto = new BitacoraAuditoria(
                null,
                evento.usuario(),
                evento.fechaHora(),
                evento.accionRealizada(),
                "visitas",
                visitaId,
                evento.detalles());
        JdbcBitacoraAuditoriaRepository.registrarEnTransaccion(connection, eventoCompleto);
    }

    private Optional<Visita> buscarUna(String sql, ParametrosConsulta parametros) {
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                return resultSet.next() ? Optional.of(mapear(resultSet)) : Optional.empty();
            }
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudo consultar la visita.", exception);
        }
    }

    private List<Visita> buscarLista(String sql, ParametrosConsulta parametros) {
        List<Visita> visitas = new ArrayList<>();
        try (Connection connection = databaseConnection.getConnection();
                PreparedStatement statement = connection.prepareStatement(sql)) {
            parametros.aplicar(statement);
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    visitas.add(mapear(resultSet));
                }
            }
            return List.copyOf(visitas);
        } catch (SQLException exception) {
            throw new PersistenciaException("No se pudieron consultar las visitas.", exception);
        }
    }

    private Visita insertar(Connection connection, Visita visita, int personaId)
            throws SQLException {
        String sql = "INSERT INTO visitas "
                + "(persona_id, fecha_visita_programada, fecha_entrada, fecha_salida, "
                + "estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement statement =
                connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            asignarCampos(statement, connection, visita, personaId);
            statement.executeUpdate();
            try (ResultSet generatedKeys = statement.getGeneratedKeys()) {
                if (!generatedKeys.next()) {
                    throw new SQLException("La base de datos no devolvio el id generado.");
                }
                return new Visita(
                        generatedKeys.getInt(1),
                        visita.persona(),
                        visita.fechaVisitaProgramada(),
                        visita.fechaEntrada(),
                        visita.fechaSalida(),
                        visita.estado(),
                        visita.vehiculoPlaca(),
                        visita.funcionarioAnfitrion(),
                        visita.visitaAprobadaPor());
            }
        }
    }

    private Visita actualizar(
            Connection connection,
            Visita visita,
            int personaId,
            Visita.EstadoVisita estadoEsperado)
            throws SQLException {
        TransicionesVisita.permiso(estadoEsperado, visita.estado());
        boolean decision = visita.estado() == Visita.EstadoVisita.APROBADO
                || visita.estado() == Visita.EstadoVisita.RECHAZADO;
        String sql = "UPDATE visitas SET estado_visita_id = ?, fecha_entrada = ?, fecha_salida = ?, "
                + "visita_aprobada_por = ? WHERE id = ? AND persona_id = ? AND estado_visita_id = ?"
                + (decision ? " AND funcionario_anfitrion_id = ?" : "");

        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setInt(1, obtenerEstadoId(connection, visita.estado()));
            asignarFecha(statement, 2, visita.fechaEntrada());
            asignarFecha(statement, 3, visita.fechaSalida());
            asignarUsuario(statement, 4, visita.visitaAprobadaPor());
            statement.setInt(5, visita.id());
            statement.setInt(6, personaId);
            statement.setInt(7, obtenerEstadoId(connection, estadoEsperado));
            if (decision) {
                statement.setInt(8, visita.funcionarioAnfitrion().id());
            }
            if (statement.executeUpdate() == 0) {
                throw new IllegalStateException(
                        "La visita fue modificada por otra operación; vuelva a consultarla.");
            }
            return visita;
        }
    }

    private void confirmar(Connection connection) throws SQLException {
        try {
            connection.commit();
        } catch (SQLException causa) {
            switch (DiagnosticoMySql.clasificar(causa)) {
                case NO_DISPONIBLE, CONEXION_INTERRUMPIDA, TIEMPO_AGOTADO, RESULTADO_INCIERTO ->
                    throw new PersistenciaException(
                            "No se pudo confirmar el resultado de la visita. Consulte su estado antes de repetir.",
                            new SQLException("Resultado de commit incierto.", "08007", causa));
                default -> throw causa;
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
            PreparedStatement statement, Connection connection, Visita visita, int personaId)
            throws SQLException {
        statement.setInt(1, personaId);
        statement.setTimestamp(2, Timestamp.valueOf(visita.fechaVisitaProgramada()));
        asignarFecha(statement, 3, visita.fechaEntrada());
        asignarFecha(statement, 4, visita.fechaSalida());
        statement.setInt(5, obtenerEstadoId(connection, visita.estado()));
        statement.setString(6, visita.vehiculoPlaca());
        asignarUsuario(statement, 7, visita.funcionarioAnfitrion());
        asignarUsuario(statement, 8, visita.visitaAprobadaPor());
    }

    private int obtenerEstadoId(Connection connection, Visita.EstadoVisita estado)
            throws SQLException {
        String sql = "SELECT id FROM visita_estados WHERE nombre_estado = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, estado.nombreEnCatalogo());
            try (ResultSet resultSet = statement.executeQuery()) {
                if (!resultSet.next()) {
                    throw new SQLException("No existe el estado de visita requerido.");
                }
                return resultSet.getInt("id");
            }
        }
    }

    private int obtenerIdPersona(Persona persona) {
        if (persona.id() == null || persona.id() <= 0) {
            throw new IllegalArgumentException("La persona de la visita debe estar guardada.");
        }
        return persona.id();
    }

    private void validarRangoFechas(LocalDateTime desde, LocalDateTime hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) {
            throw new IllegalArgumentException("El rango de fechas no es valido.");
        }
    }

    private void asignarFecha(PreparedStatement statement, int indice, LocalDateTime fecha)
            throws SQLException {
        if (fecha == null) {
            statement.setNull(indice, Types.TIMESTAMP);
        } else {
            statement.setTimestamp(indice, Timestamp.valueOf(fecha));
        }
    }

    private void asignarUsuario(
            PreparedStatement statement, int indice, UsuarioReferencia usuario)
            throws SQLException {
        if (usuario == null) {
            statement.setNull(indice, Types.INTEGER);
        } else if (usuario.id() == null || usuario.id() <= 0) {
            throw new IllegalArgumentException("El usuario asociado debe estar guardado.");
        } else {
            statement.setInt(indice, usuario.id());
        }
    }

    private Visita mapear(ResultSet resultSet) throws SQLException {
        return new Visita(
                resultSet.getInt("id"),
                mapearPersona(resultSet),
                obtenerFecha(resultSet, "fecha_visita_programada"),
                obtenerFecha(resultSet, "fecha_entrada"),
                obtenerFecha(resultSet, "fecha_salida"),
                estadoDesde(resultSet.getString("visita_estado")),
                resultSet.getString("vehiculo_placa"),
                mapearUsuario(resultSet, "anfitrion"),
                mapearUsuario(resultSet, "aprobador"));
    }

    private Persona mapearPersona(ResultSet resultSet) throws SQLException {
        int empresaId = resultSet.getInt("persona_empresa_id");
        Empresa empresa = resultSet.wasNull()
                ? null
                : new Empresa(
                        empresaId,
                        resultSet.getString("persona_empresa_nombre"),
                        resultSet.getString("persona_empresa_contacto"));
        return new Persona(
                resultSet.getInt("persona_id"),
                resultSet.getString("persona_nombre"),
                resultSet.getString("documento_identidad"),
                empresa,
                tipoPersonaDesde(resultSet.getString("tipo_persona")),
                estadoAccesoDesde(resultSet.getString("persona_estado")),
                resultSet.getString("url_foto"));
    }

    private UsuarioReferencia mapearUsuario(ResultSet resultSet, String prefijo)
            throws SQLException {
        int usuarioId = resultSet.getInt(prefijo + "_id");
        if (resultSet.wasNull()) {
            return null;
        }

        Rol rol = new Rol(
                resultSet.getInt(prefijo + "_rol_id"),
                resultSet.getString(prefijo + "_rol_nombre"));
        return new UsuarioReferencia(
                usuarioId,
                resultSet.getString(prefijo + "_nombre"),
                resultSet.getString(prefijo + "_email"),
                rol,
                resultSet.getBoolean(prefijo + "_esta_activo"));
    }

    private LocalDateTime obtenerFecha(ResultSet resultSet, String columna) throws SQLException {
        Timestamp timestamp = resultSet.getTimestamp(columna);
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private Visita.EstadoVisita estadoDesde(String nombre) throws SQLException {
        return Arrays.stream(Visita.EstadoVisita.values())
                .filter(estado -> estado.nombreEnCatalogo().equals(nombre))
                .findFirst()
                .orElseThrow(() -> new SQLException("Estado de visita no reconocido."));
    }

    private Persona.TipoPersona tipoPersonaDesde(String valor) throws SQLException {
        return switch (valor) {
            case "Trabajador" -> Persona.TipoPersona.TRABAJADOR;
            case "Invitado" -> Persona.TipoPersona.INVITADO;
            default -> throw new SQLException("Tipo de persona no reconocido.");
        };
    }

    private Persona.EstadoAcceso estadoAccesoDesde(String valor) throws SQLException {
        return switch (valor) {
            case "Activo" -> Persona.EstadoAcceso.ACTIVO;
            case "Con Prohibicion de Ingreso" -> Persona.EstadoAcceso.CON_PROHIBICION_INGRESO;
            default -> throw new SQLException("Estado de acceso no reconocido.");
        };
    }

    @FunctionalInterface
    private interface ParametrosConsulta {
        void aplicar(PreparedStatement statement) throws SQLException;
    }
}
