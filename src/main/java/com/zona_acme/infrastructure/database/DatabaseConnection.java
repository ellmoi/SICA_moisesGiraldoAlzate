package com.zona_acme.infrastructure.database;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

/** Lee la configuración local y proporciona conexiones JDBC a MySQL. */
public final class DatabaseConnection {
    private static final DatabaseConnection INSTANCE = new DatabaseConnection();
    private final Properties properties;

    private DatabaseConnection() {
        properties = loadProperties();
    }

    public static DatabaseConnection getInstance() {
        return INSTANCE;
    }

    public Connection getConnection() throws SQLException {
        String url = getRequiredSetting("SICA_DB_URL", "db.url");
        String user = getRequiredSetting("SICA_DB_USER", "db.user");
        String password = getRequiredSetting("SICA_DB_PASSWORD", "db.password");

        Properties opciones = new Properties();
        opciones.setProperty("user", user);
        opciones.setProperty("password", password);
        opciones.setProperty("connectTimeout", "3000");
        opciones.setProperty("socketTimeout", "15000");
        opciones.setProperty("autoReconnect", "false");
        try {
            return DriverManager.getConnection(url, opciones);
        } catch (SQLException primera) {
            if (DiagnosticoMySql.clasificar(primera) != DiagnosticoMySql.NO_DISPONIBLE
                    || Thread.currentThread().isInterrupted()) {
                throw primera;
            }
            try {
                return DriverManager.getConnection(url, opciones);
            } catch (SQLException segunda) {
                segunda.addSuppressed(primera);
                throw segunda;
            }
        }
    }

    private String getRequiredSetting(String environmentVariable, String propertyName) {
        String value = System.getenv(environmentVariable);
        if (value == null || value.isBlank()) {
            value = properties.getProperty(propertyName);
        }

        if (value == null || value.isBlank() || value.startsWith("REPLACE_WITH_")) {
            throw new IllegalStateException(
                    "Database setting is missing. Configure " + environmentVariable
                            + " or " + propertyName + " in config.properties.");
        }

        return propertyName.equals("db.password") ? value : value.trim();
    }

    private Properties loadProperties() {
        Properties loadedProperties = new Properties();
        try (InputStream input = DatabaseConnection.class.getClassLoader()
                .getResourceAsStream("config.properties")) {
            if (input != null) {
                loadedProperties.load(input);
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Could not read config.properties.", exception);
        }

        return loadedProperties;
    }
}
