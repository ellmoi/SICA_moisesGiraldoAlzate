package com.zona_acme.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

/** Ofrece credenciales ficticias para los cuatro roles cuando la terminal activa el modo demo. */
public final class CredencialesDemostracion {
    private static final Map<String, List<String>> CUENTAS = Map.of(
            "Superusuario", List.of("admin@sica.local", simulada("01"), simulada("02")),
            "Supervisor de Seguridad", List.of("supervisor@sica.local", simulada("05"), simulada("06")),
            "Guarda de Seguridad", List.of("guarda@sica.local", simulada("15"), simulada("16")),
            "Funcionario de Empresa", List.of("funcionario@sica.local", simulada("35"), simulada("36")));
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
        return correosConfigurados(rol).stream().findFirst()
                .flatMap(email -> paraCuenta(rol, email));
    }

    List<String> correosConfigurados(String rol) {
        return rol == null || contrasena == null || contrasena.isBlank()
                ? List.of() : CUENTAS.getOrDefault(rol, List.of());
    }

    Optional<Credencial> paraCuenta(String rol, String email) {
        return email != null && correosConfigurados(rol).contains(email)
                ? Optional.of(new Credencial(email, contrasena)) : Optional.empty();
    }

    private static String simulada(String numero) {
        return "sim6m-" + numero + "@sim6m.sica.local";
    }

    public record Credencial(String email, String contrasena) {
        @Override
        public String toString() {
            return "CredencialDemostracion";
        }
    }
}
