package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.fail;

import com.zona_acme.application.CredencialesDemostracion;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.BusquedaSicaService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.infrastructure.persistence.JdbcPermisoRepository;
import com.zona_acme.infrastructure.persistence.JdbcUsuarioRepository;
import com.zona_acme.infrastructure.persistence.JdbcVisitaRepository;
import com.zona_acme.infrastructure.persistence.JdbcBusquedaSicaRepository;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Categoria;
import java.time.LocalDate;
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
    void bandejaDemoRespetaElAnfitrionYLosPermisosEnMySql() {
        var usuarios = new JdbcUsuarioRepository();
        var servicio = new VisitaService(new JdbcVisitaRepository(),
                new AutorizacionService(new JdbcPermisoRepository(), usuarios));
        var funcionario = usuarios.buscarPorEmail("funcionario@sica.local").orElseThrow();
        var administrador = usuarios.buscarPorEmail("admin@sica.local").orElseThrow();
        var guarda = usuarios.buscarPorEmail("guarda@sica.local").orElseThrow();
        var pendientes = servicio.buscarPendientesDeAprobacion(funcionario);
        assertFalse(pendientes.isEmpty(), "La cuenta demo necesita solicitudes propias pendientes.");
        assertTrue(pendientes.stream().allMatch(v -> funcionario.id().equals(v.funcionarioAnfitrion().id())));
        assertTrue(servicio.buscarPendientesDeAprobacion(administrador).stream()
                .allMatch(v -> administrador.id().equals(v.funcionarioAnfitrion().id())));
        assertThrows(SecurityException.class, () -> servicio.buscarPendientesDeAprobacion(guarda));
        var proximas = servicio.buscarMisProximasAprobadas(funcionario, 3);
        assertTrue(proximas.size() <= 3);
        assertTrue(proximas.stream().allMatch(v -> funcionario.id().equals(v.funcionarioAnfitrion().id())
                && v.estado() == com.zona_acme.domain.entity.Visita.EstadoVisita.APROBADO));
        System.out.println("Bandeja del funcionario demo: " + pendientes.size() + " solicitudes propias.");
        System.out.println("Agenda del funcionario demo: " + proximas.size() + " próximas aprobadas en Inicio.");
        var hoy = LocalDate.now();
        var agenda = servicio.consultarAgenda(funcionario, hoy, hoy.plusDays(30), null, null, null);
        assertTrue(agenda.stream().allMatch(v -> funcionario.id().equals(v.funcionarioAnfitrion().id())));
        assertThrows(SecurityException.class, () ->
                servicio.consultarAgenda(funcionario, hoy, hoy, null, administrador.id(), null));
        var movimientos = servicio.consultarMovimientosDelDia(guarda, hoy);
        assertTrue(movimientos.stream().allMatch(m -> m.movimiento().fecha().toLocalDate().equals(hoy)));
        var abiertos = servicio.consultarIngresosAbiertos(guarda, null);
        assertTrue(abiertos.stream().allMatch(ingreso -> ingreso.entradaRegistrada() != null));
        System.out.printf("Monitoreo demo: %d movimientos de hoy, %d ingresos abiertos.%n",
                movimientos.size(), abiertos.size());
        var buscador = new BusquedaSicaService(new AutorizacionService(new JdbcPermisoRepository(), usuarios),
                new JdbcBusquedaSicaRepository());
        String documento = pendientes.getFirst().persona().documentoIdentidad();
        assertFalse(buscador.buscar(funcionario, Categoria.PERSONAS, documento, 0, 5).isEmpty());
        assertTrue(buscador.buscar(administrador, Categoria.SOLICITUDES, documento, 0, 5).isEmpty());
        assertTrue(buscador.buscar(funcionario, Categoria.PERSONAS, "%_", 0, 5).isEmpty());
        assertThrows(SecurityException.class, () ->
                buscador.buscar(guarda, Categoria.USUARIOS, "admin", 0, 5));
    }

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
        Stage segundaVentana = ejecutarEnFx(() -> {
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
            ejecutarEnFx(() -> {
                seleccionarEIngresar(ventana, EspacioTrabajo.VIGILANCIA);
                seleccionarEIngresar(segundaVentana, EspacioTrabajo.FUNCIONARIO);
                return null;
            });
            esperarPanel(ventana, EspacioTrabajo.VIGILANCIA);
            esperarPanel(segundaVentana, EspacioTrabajo.FUNCIONARIO);
            ejecutarEnFx(() -> {
                boton(ventana.getScene().getRoot(), "Cerrar sesión").fire();
                assertTrue(ventana.getScene().getRoot() instanceof LoginView);
                assertTrue(segundaVentana.getScene().getRoot().getStyleClass()
                        .contains(EspacioTrabajo.FUNCIONARIO.estilo));
                boton(segundaVentana.getScene().getRoot(), "Cerrar sesión").fire();
                return null;
            });
        } finally {
            ejecutarEnFx(() -> {
                ventana.close();
                segundaVentana.close();
                return null;
            });
            Platform.exit();
        }
    }

    private static void seleccionarEIngresar(Stage ventana, EspacioTrabajo espacio) {
        Parent raiz = ventana.getScene().getRoot();
        boton(raiz, espacio.titulo).fire();
        boton(raiz, "Iniciar sesión").fire();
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
