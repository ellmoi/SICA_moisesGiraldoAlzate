package com.zona_acme.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/** Ofrece credenciales ficticias para los cuatro roles cuando la terminal activa el modo demo. */
public final class CredencialesDemostracion {
    private static final Map<String, String> CUENTAS = Map.of(
            "Superusuario", "admin@sica.local",
            "Supervisor de Seguridad", "supervisor@sica.local",
            "Guarda de Seguridad", "guarda@sica.local",
            "Funcionario de Empresa", "funcionario@sica.local");
    private final String contrasena;

    public CredencialesDemostracion() {
        this(System.getenv(), Path.of(".sica-demo.properties"));
    }

    CredencialesDemostracion(Map<String, String> entorno) {
        this(entorno, null);
    }

    CredencialesDemostracion(Map<String, String> entorno, Path archivoLocal) {
        if (entorno.containsKey("SICA_MODO_DEMO")) {
            contrasena = "true".equals(entorno.get("SICA_MODO_DEMO"))
                    ? entorno.get("SICA_DEMO_PASSWORD") : null;
            return;
        }
        Properties configuracion = new Properties();
        if (archivoLocal != null && Files.isRegularFile(archivoLocal)) {
            try (var lector = Files.newBufferedReader(archivoLocal)) {
                configuracion.load(lector);
            } catch (IOException | IllegalArgumentException ex) {
                System.getLogger(CredencialesDemostracion.class.getName()).log(
                        System.Logger.Level.WARNING, "No se pudo leer la configuración local de demostración.");
                configuracion.clear();
            }
        }
        contrasena = "true".equals(configuracion.getProperty("demo.enabled"))
                ? configuracion.getProperty("demo.password") : null;
    }

    public Optional<Credencial> paraRol(String rol) {
        if (rol == null || contrasena == null || contrasena.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(CUENTAS.get(rol)).map(email -> new Credencial(email, contrasena));
    }

    public record Credencial(String email, String contrasena) {
        @Override
        public String toString() {
            return "CredencialDemostracion";
        }
    }
}
