package com.zona_acme.infrastructure.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.UsuarioReferencia;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class JdbcAuditoriaTransaccionTest {
    @Test
    void registraLosDatosDelActorYDelRegistroAfectado() throws SQLException {
        Map<Integer, Object> campos = new HashMap<>();
        Connection connection = crearConexionAuditoria(campos);
        LocalDateTime fechaHora = LocalDateTime.of(2026, 11, 30, 12, 0);
        UsuarioReferencia actor = new UsuarioReferencia(
                5, "Admin", "admin@zona-acme.test", new Rol(1, "Administrador"), true);
        BitacoraAuditoria evento = new BitacoraAuditoria(
                null,
                actor,
                fechaHora,
                "ACTUALIZACION_PERSONA",
                "otra_tabla",
                99,
                "Cambio de datos");

        JdbcAuditoriaTransaccion.registrarEventos(
                connection, List.of(evento), "personas", 7);

        assertEquals(5, campos.get(1));
        assertEquals(Timestamp.valueOf(fechaHora), campos.get(2));
        assertEquals("ACTUALIZACION_PERSONA", campos.get(3));
        assertEquals("personas", campos.get(4));
        assertEquals(7, campos.get(5));
        assertEquals("Cambio de datos", campos.get(6));
    }

    @Test
    void confirmaYLiberaLaConexionCuandoElTrabajoTerminaCorrectamente() {
        EstadoConexion estado = new EstadoConexion();
        Connection connection = crearConexion(estado);

        String resultado = JdbcAuditoriaTransaccion.ejecutar(
                () -> connection,
                "No se pudo completar la transaccion.",
                conexionTrabajo -> {
                    assertSame(connection, conexionTrabajo);
                    return "completado";
                });

        assertEquals("completado", resultado);
        assertTrue(estado.autoCommitDesactivado);
        assertEquals(1, estado.confirmaciones.get());
        assertEquals(0, estado.reversiones.get());
        assertEquals(1, estado.cierres.get());
    }

    @Test
    void revierteYExponeLaCausaCuandoElTrabajoFallaConSqlException() {
        EstadoConexion estado = new EstadoConexion();
        SQLException causa = new SQLException("fallo de persistencia");

        PersistenciaException resultado = assertThrows(
                PersistenciaException.class,
                () -> JdbcAuditoriaTransaccion.ejecutar(
                        () -> crearConexion(estado),
                        "No se pudo completar la transaccion.",
                        conexion -> {
                            throw causa;
                        }));

        assertSame(causa, resultado.getCause());
        assertTrue(estado.autoCommitDesactivado);
        assertEquals(0, estado.confirmaciones.get());
        assertEquals(1, estado.reversiones.get());
        assertEquals(1, estado.cierres.get());
    }

    @Test
    void revierteYPropagaElErrorCuandoElTrabajoFallaEnTiempoDeEjecucion() {
        EstadoConexion estado = new EstadoConexion();
        IllegalArgumentException causa = new IllegalArgumentException("fallo de validacion");

        IllegalArgumentException resultado = assertThrows(
                IllegalArgumentException.class,
                () -> JdbcAuditoriaTransaccion.ejecutar(
                        () -> crearConexion(estado),
                        "No se pudo completar la transaccion.",
                        conexion -> {
                            throw causa;
                        }));

        assertSame(causa, resultado);
        assertTrue(estado.autoCommitDesactivado);
        assertEquals(0, estado.confirmaciones.get());
        assertEquals(1, estado.reversiones.get());
        assertEquals(1, estado.cierres.get());
    }

    private Connection crearConexion(EstadoConexion estado) {
        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "setAutoCommit" -> estado.autoCommitDesactivado = !(boolean) arguments[0];
                        case "commit" -> estado.confirmaciones.incrementAndGet();
                        case "rollback" -> estado.reversiones.incrementAndGet();
                        case "close" -> estado.cierres.incrementAndGet();
                        default -> {
                        }
                    }
                    return null;
                });
    }

    private Connection crearConexionAuditoria(Map<Integer, Object> campos) {
        ResultSet generatedKeys = (ResultSet) Proxy.newProxyInstance(
                ResultSet.class.getClassLoader(),
                new Class<?>[] {ResultSet.class},
                (proxy, method, arguments) -> switch (method.getName()) {
                    case "next" -> true;
                    case "getLong" -> 42L;
                    default -> null;
                });
        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(
                PreparedStatement.class.getClassLoader(),
                new Class<?>[] {PreparedStatement.class},
                (proxy, method, arguments) -> {
                    switch (method.getName()) {
                        case "setInt", "setString", "setTimestamp" ->
                                campos.put((Integer) arguments[0], arguments[1]);
                        case "setNull" -> campos.put((Integer) arguments[0], null);
                        case "executeUpdate" -> {
                            return 1;
                        }
                        case "getGeneratedKeys" -> {
                            return generatedKeys;
                        }
                        default -> {
                        }
                    }
                    return null;
                });

        return (Connection) Proxy.newProxyInstance(
                Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class},
                (proxy, method, arguments) ->
                        "prepareStatement".equals(method.getName()) ? statement : null);
    }

    private static final class EstadoConexion {
        private boolean autoCommitDesactivado;
        private final AtomicInteger confirmaciones = new AtomicInteger();
        private final AtomicInteger reversiones = new AtomicInteger();
        private final AtomicInteger cierres = new AtomicInteger();
    }
}
