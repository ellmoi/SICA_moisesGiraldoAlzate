package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

import com.zona_acme.application.CredencialesDemostracion;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import javafx.application.Platform;
import javafx.scene.Parent;
import javafx.scene.control.ButtonBase;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

class InicioDemoMySqlTest {
    @Test
    @EnabledIfSystemProperty(named = "sica.demo.smoke", matches = "true")
    void abreLosCuatroPanelesConCredencialesPrecargadasYRegresaAlSelector() throws Exception {
        var credenciales = new CredencialesDemostracion();
        assertTrue(AccesoRapidoDemo.modoDemoActivo(credenciales), "Se requiere configuración demo local.");
        Platform.startup(() -> Platform.setImplicitExit(false));
        Stage ventana = ejecutarEnFx(() -> {
            var stage = new Stage();
            new SicaApplication().start(stage);
            return stage;
        });
        try {
            for (EspacioTrabajo espacio : List.of(EspacioTrabajo.ADMINISTRACION,
                    EspacioTrabajo.SUPERVISION, EspacioTrabajo.VIGILANCIA, EspacioTrabajo.FUNCIONARIO)) {
                var cuenta = credenciales.paraRol(espacio.rol).orElseThrow();
                ejecutarEnFx(() -> {
                    Parent raiz = ventana.getScene().getRoot();
                    boton(raiz, espacio.titulo).fire();
                    raiz.applyCss();
                    TextField correo = raiz.lookupAll(".text-field").stream()
                            .filter(TextField.class::isInstance).map(TextField.class::cast)
                            .filter(campo -> "nombre@empresa.com".equals(campo.getPromptText()))
                            .findFirst().orElseThrow();
                    PasswordField clave = (PasswordField) raiz.lookup(".password-field");
                    assertEquals(cuenta.email(), correo.getText());
                    assertTrue(clave.isVisible() && clave.isEditable() && correo.isEditable());
                    assertTrue(cuenta.contrasena().equals(clave.getText()), "La clave demo no se precargó.");
                    boton(raiz, "Mostrar").fire();
                    assertFalse(clave.isVisible());
                    boton(raiz, "Ocultar").fire();
                    assertTrue(clave.isVisible());
                    boton(raiz, "Iniciar sesión").fire();
                    return null;
                });
                esperarPanel(ventana, espacio);
                ejecutarEnFx(() -> {
                    boton(ventana.getScene().getRoot(), "Cerrar sesión").fire();
                    assertTrue(ventana.getScene().getRoot() instanceof LoginView);
                    return null;
                });
            }
            ejecutarEnFx(() -> {
                boton(ventana.getScene().getRoot(), EspacioTrabajo.VISITANTES.titulo).fire();
                Parent portal = ventana.getScene().getRoot();
                assertTrue(portal.lookup(".password-field") == null);
                boton(portal, "Consultar visita");
                boton(portal, "← Regresar").fire();
                assertTrue(ventana.getScene().getRoot() instanceof LoginView);
                return null;
            });
        } finally {
            ejecutarEnFx(() -> {
                ventana.close();
                return null;
            });
            Platform.exit();
        }
    }

    private static void esperarPanel(Stage ventana, EspacioTrabajo espacio) throws Exception {
        long limite = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
        while (System.nanoTime() < limite) {
            if (ejecutarEnFx(() -> ventana.getScene().getRoot().getStyleClass().contains(espacio.estilo))) {
                return;
            }
            Thread.sleep(100);
        }
        fail("No se abrió el panel de " + espacio.rol);
    }

    private static ButtonBase boton(Parent raiz, String texto) {
        raiz.applyCss();
        return raiz.lookupAll("*").stream()
                .filter(ButtonBase.class::isInstance)
                .map(ButtonBase.class::cast)
                .filter(b -> texto.equals(b.getText()) || texto.equals(b.getAccessibleText()))
                .findFirst().orElseThrow(() -> new IllegalStateException("Control no encontrado: " + texto));
    }

    private static <T> T ejecutarEnFx(Callable<T> accion) throws Exception {
        var tarea = new FutureTask<>(accion);
        Platform.runLater(tarea);
        return tarea.get(15, TimeUnit.SECONDS);
    }
}
