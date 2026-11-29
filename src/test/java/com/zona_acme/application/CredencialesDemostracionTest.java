package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CredencialesDemostracionTest {
    @Test
    void unaCuentaAlternativaSoloPuedePrecargarseEnSuRolYConModoDemoActivo() {
        String correo = "sim6m-15@sim6m.sica.local";
        var demo = new CredencialesDemostracion(
                Map.of("SICA_MODO_DEMO", "true", "SICA_DEMO_PASSWORD", "ficticia"));
        var normal = new CredencialesDemostracion(
                Map.of("SICA_MODO_DEMO", "false", "SICA_DEMO_PASSWORD", "ficticia"));

        assertEquals(correo, demo.paraCuenta("Guarda de Seguridad", correo).orElseThrow().email());
        assertTrue(demo.paraCuenta("Superusuario", correo).isEmpty());
        assertTrue(normal.paraCuenta("Guarda de Seguridad", correo).isEmpty());
    }

    @Test
    void archivoLocalRequiereActivacionYElEntornoPuedeDeshabilitarlo(@TempDir Path directorio)
            throws IOException {
        Path archivo = directorio.resolve(".sica-demo.properties");
        assertTrue(new CredencialesDemostracion(Map.of(), archivo).paraRol("Superusuario").isEmpty());
        Files.writeString(archivo, "demo.enabled=false\ndemo.password=ficticia\n");
        assertTrue(new CredencialesDemostracion(Map.of(), archivo).paraRol("Superusuario").isEmpty());
        Files.writeString(archivo, "demo.enabled=true\ndemo.password=ficticia\n");
        assertTrue(new CredencialesDemostracion(Map.of(), archivo).paraRol("Superusuario").isPresent());
        assertTrue(new CredencialesDemostracion(Map.of("SICA_MODO_DEMO", "false"), archivo)
                .paraRol("Superusuario").isEmpty());
    }

    @Test
    void soloPrecargaCuentasFicticiasConActivacionExplicita() {
        assertTrue(new CredencialesDemostracion(Map.of("SICA_DEMO_PASSWORD", "ficticia"))
                .paraRol("Superusuario").isEmpty());
        assertTrue(new CredencialesDemostracion(Map.of("SICA_MODO_DEMO", "true"))
                .paraRol("Superusuario").isEmpty());
        var demo = new CredencialesDemostracion(
                Map.of("SICA_MODO_DEMO", "true", "SICA_DEMO_PASSWORD", "ficticia"));
        Map.of("Superusuario", "admin@sica.local",
                "Supervisor de Seguridad", "supervisor@sica.local",
                "Guarda de Seguridad", "guarda@sica.local",
                "Funcionario de Empresa", "funcionario@sica.local").forEach((rol, correo) -> {
                    var credencial = demo.paraRol(rol).orElseThrow();
                    assertEquals(correo, credencial.email());
                    assertEquals("ficticia", credencial.contrasena());
                    assertFalse(credencial.toString().contains("ficticia"));
                });
        assertTrue(demo.paraRol("Visitante").isEmpty());
        assertTrue(demo.paraRol(null).isEmpty());
    }
}
