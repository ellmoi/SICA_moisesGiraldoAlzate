package com.zona_acme.application.automation;

import com.zona_acme.application.AutorizacionService;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import com.zona_acme.infrastructure.database.DiagnosticoMySql;
import java.io.File;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * Centro de diagnóstico real de salud del sistema SICA.
 * Ejecuta comprobaciones verificables de MySQL/JDBC, 11 tablas del esquema, recursos locales,
 * configuración sin exponer secretos, tareas programadas y espacio de almacenamiento.
 */
public final class CentroDiagnosticoService {

    public enum EstadoSalud {
        DISPONIBLE, DEGRADADO, NO_DISPONIBLE, NO_COMPROBADO
    }

    public record ComprobacionSalud(
            String componente,
            EstadoSalud estado,
            String resumen) {}

    public record InformeSalud(
            LocalDateTime fechaComprobacion,
            EstadoSalud estadoGlobal,
            List<ComprobacionSalud> comprobaciones) {}

    private static final List<String> TABLAS_REQUERIDAS = List.of(
            "roles", "permisos", "rol_permisos", "usuarios",
            "persona_estados_acceso", "visita_estados", "empresas",
            "personas", "visitas", "incidentes", "bitacora_auditoria");

    private final AutorizacionService autorizacion;
    private final ProgramadorTareasSica programador;
    private final ConexionProveedor proveedorConexion;

    @FunctionalInterface
    public interface ConexionProveedor {
        Connection abrir() throws SQLException;
    }

    public CentroDiagnosticoService(AutorizacionService autorizacion, ProgramadorTareasSica programador) {
        this(autorizacion, programador, () -> DatabaseConnection.getInstance().getConnection());
    }

    public CentroDiagnosticoService(
            AutorizacionService autorizacion,
            ProgramadorTareasSica programador,
            ConexionProveedor proveedorConexion) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.programador = programador;
        this.proveedorConexion = Objects.requireNonNull(proveedorConexion);
    }

    public InformeSalud ejecutarDiagnostico(Usuario actor) {
        // Exige cuenta activa con permiso operativo básico
        autorizacion.permisosDe(actor);
        LocalDateTime ahora = LocalDateTime.now();
        List<ComprobacionSalud> checks = new ArrayList<>();

        // 1. Disponibilidad de MySQL, conexión JDBC y existencia de las 11 tablas
        comprobarBaseDeDatos(checks);

        // 2. Recursos gráficos empaquetados (CSS, manifest, retratos y avatares)
        checks.add(comprobarRecursosGraficos());

        // 3. Configuración necesaria (presencia sin exponer credenciales ni valores)
        checks.add(comprobarConfiguracion());

        // 4. Estado de tareas programadas y errores recientes
        checks.add(comprobarTareasProgramadas());

        // 5. Espacio de almacenamiento disponible
        checks.add(comprobarAlmacenamiento());

        EstadoSalud global = calcularEstadoGlobal(checks);
        return new InformeSalud(ahora, global, List.copyOf(checks));
    }

    private void comprobarBaseDeDatos(List<ComprobacionSalud> checks) {
        long inicio = System.nanoTime();
        try (Connection conn = proveedorConexion.abrir()) {
            boolean valida = conn != null && conn.isValid(3);
            long ms = (System.nanoTime() - inicio) / 1_000_000L;
            if (!valida) {
                checks.add(new ComprobacionSalud("Conexión MySQL / JDBC", EstadoSalud.NO_DISPONIBLE,
                        "La conexión JDBC no respondió como válida."));
                checks.add(new ComprobacionSalud("Esquema SQL (11 tablas)", EstadoSalud.NO_COMPROBADO,
                        "No comprobado por falta de conexión activa."));
                return;
            }
            checks.add(new ComprobacionSalud("Conexión MySQL / JDBC", EstadoSalud.DISPONIBLE,
                    "Conectado y verificado en " + ms + " ms."));

            Set<String> existentes = new HashSet<>();
            DatabaseMetaData meta = conn.getMetaData();
            try (ResultSet rs = meta.getTables(conn.getCatalog(), null, "%", new String[] {"TABLE"})) {
                while (rs.next()) {
                    String t = rs.getString("TABLE_NAME");
                    if (t != null) {
                        existentes.add(t.toLowerCase(Locale.ROOT));
                    }
                }
            }
            List<String> faltantes = TABLAS_REQUERIDAS.stream()
                    .filter(t -> !existentes.contains(t)).toList();
            if (faltantes.isEmpty()) {
                checks.add(new ComprobacionSalud("Esquema SQL (11 tablas)", EstadoSalud.DISPONIBLE,
                        "Las 11 tablas requeridas por SICA existen en el catálogo activo."));
            } else {
                checks.add(new ComprobacionSalud("Esquema SQL (11 tablas)", EstadoSalud.NO_DISPONIBLE,
                        "Faltan tablas requeridas: " + String.join(", ", faltantes) + "."));
            }
        } catch (SQLException ex) {
            DiagnosticoMySql clase = DiagnosticoMySql.clasificar(ex);
            checks.add(new ComprobacionSalud("Conexión MySQL / JDBC", EstadoSalud.NO_DISPONIBLE,
                    "Error clasificado: " + clase.name() + " (sin exponer credenciales)."));
            checks.add(new ComprobacionSalud("Esquema SQL (11 tablas)", EstadoSalud.NO_COMPROBADO,
                    "No comprobado debido al estado de la conexión (" + clase.name() + ")."));
        } catch (RuntimeException ex) {
            checks.add(new ComprobacionSalud("Conexión MySQL / JDBC", EstadoSalud.NO_DISPONIBLE,
                    "Error de configuración o proveedor JDBC (" + ex.getClass().getSimpleName() + ")."));
            checks.add(new ComprobacionSalud("Esquema SQL (11 tablas)", EstadoSalud.NO_COMPROBADO,
                    "No comprobado."));
        }
    }

    private ComprobacionSalud comprobarRecursosGraficos() {
        boolean css = getClass().getResource("/styles/sica.css") != null;
        boolean manifest = getClass().getResource("/media/manifest.json") != null;
        int retratos = 0;
        for (int i = 1; i <= 24; i++) {
            String path = String.format("/media/profiles/portrait-%02d.jpg", i);
            if (getClass().getResource(path) != null) {
                retratos++;
            }
        }
        if (css && manifest && retratos == 24) {
            return new ComprobacionSalud("Recursos gráficos locales", EstadoSalud.DISPONIBLE,
                    "CSS, manifiesto y 24/24 retratos sintéticos locales disponibles en classpath.");
        }
        if (css && retratos > 0) {
            return new ComprobacionSalud("Recursos gráficos locales", EstadoSalud.DEGRADADO,
                    "CSS presente; " + retratos + "/24 retratos disponibles (respaldo por monograma activo).");
        }
        return new ComprobacionSalud("Recursos gráficos locales", EstadoSalud.NO_DISPONIBLE,
                "Faltan recursos gráficos esenciales en classpath.");
    }

    private ComprobacionSalud comprobarConfiguracion() {
        boolean envCompleta = tieneValor(System.getenv("SICA_DB_URL"))
                && tieneValor(System.getenv("SICA_DB_USER"))
                && tieneValor(System.getenv("SICA_DB_PASSWORD"));
        boolean archivoClasspath = getClass().getResource("/config.properties") != null;
        if (envCompleta) {
            return new ComprobacionSalud("Configuración de conexión", EstadoSalud.DISPONIBLE,
                    "Variables de entorno SICA_DB_* presentes (valores protegidos).");
        }
        if (archivoClasspath) {
            return new ComprobacionSalud("Configuración de conexión", EstadoSalud.DISPONIBLE,
                    "Archivo local config.properties detectado en classpath (valores protegidos).");
        }
        return new ComprobacionSalud("Configuración de conexión", EstadoSalud.DEGRADADO,
                "No se detectaron variables SICA_DB_* ni config.properties en classpath.");
    }

    private ComprobacionSalud comprobarTareasProgramadas() {
        if (programador == null) {
            return new ComprobacionSalud("Tareas programadas", EstadoSalud.NO_COMPROBADO,
                    "No hay un programador de automatización asociado en este contexto.");
        }
        if (programador.estaCerrado()) {
            return new ComprobacionSalud("Tareas programadas", EstadoSalud.DEGRADADO,
                    "El programador de tareas se encuentra detenido.");
        }
        var estados = programador.estados();
        long activas = estados.stream().filter(ProgramadorTareasSica.EstadoTarea::activa).count();
        long conError = estados.stream().filter(t -> t.errores() > 0).count();
        if (conError > 0) {
            return new ComprobacionSalud("Tareas programadas", EstadoSalud.DEGRADADO,
                    activas + "/" + estados.size() + " activas; " + conError + " tarea(s) registran errores recientes.");
        }
        return new ComprobacionSalud("Tareas programadas", EstadoSalud.DISPONIBLE,
                activas + "/" + estados.size() + " tarea(s) periódica(s) activas sin errores.");
    }

    private ComprobacionSalud comprobarAlmacenamiento() {
        File dir = new File(System.getProperty("user.dir", "."));
        long libreBytes = dir.getUsableSpace();
        if (libreBytes <= 0) {
            return new ComprobacionSalud("Almacenamiento local", EstadoSalud.NO_COMPROBADO,
                    "No fue posible determinar el espacio libre del volumen.");
        }
        double libreGb = libreBytes / (1024.0 * 1024.0 * 1024.0);
        String texto = String.format(Locale.US, "%.1f GB disponibles en el volumen local.", libreGb);
        return new ComprobacionSalud("Almacenamiento local",
                libreGb >= 1.0 ? EstadoSalud.DISPONIBLE : EstadoSalud.DEGRADADO, texto);
    }

    private static EstadoSalud calcularEstadoGlobal(List<ComprobacionSalud> checks) {
        if (checks.stream().anyMatch(c -> c.estado() == EstadoSalud.NO_DISPONIBLE)) {
            return EstadoSalud.NO_DISPONIBLE;
        }
        if (checks.stream().anyMatch(c -> c.estado() == EstadoSalud.DEGRADADO)) {
            return EstadoSalud.DEGRADADO;
        }
        if (checks.stream().allMatch(c -> c.estado() == EstadoSalud.NO_COMPROBADO)) {
            return EstadoSalud.NO_COMPROBADO;
        }
        return EstadoSalud.DISPONIBLE;
    }

    private static boolean tieneValor(String v) {
        return v != null && !v.isBlank();
    }
}
