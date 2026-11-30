package com.zona_acme.presentation.gui;

import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.CredencialesDemostracion;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BiConsumer;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.QuadCurveTo;

/** Recoge las credenciales y delega la autenticación al servicio. El espacio elegido orienta la navegación. */
final class LoginView extends VBox {
    private final AutenticacionService autenticacion;
    private final BiConsumer<Usuario, EspacioTrabajo> alAutenticar;
    private EspacioTrabajo espacioSeleccionado;
    private final TextField correo = new TextField();
    private final PasswordField contrasena = new PasswordField();
    private final TextField contrasenaVisible = new TextField();
    private final Label mensaje = new Label();
    private final Button ingresar = new Button("Iniciar sesión");
    private final ToggleButton mostrarContrasena = new ToggleButton("Mostrar");
    private Task<Usuario> intentoEnCurso;
    private Task<?> consultaDemo;

    LoginView(AutenticacionService autenticacion, CredencialesDemostracion credencialesDemo,
            BiConsumer<Usuario, EspacioTrabajo> alAutenticar, Runnable abrirVisitantes) {
        this.autenticacion = Objects.requireNonNull(autenticacion);
        this.alAutenticar = Objects.requireNonNull(alAutenticar);

        TemaSica.aplicar(this);
        getStyleClass().add("login-root");
        setAlignment(Pos.CENTER);
        setPadding(new Insets(24));

        VBox tarjeta = new VBox(14);
        tarjeta.setMaxWidth(490);
        tarjeta.setFillWidth(true);
        tarjeta.setPadding(new Insets(25, 34, 22, 34));
        tarjeta.getStyleClass().add("login-card");

        Label marca = new Label("SICA · Zona Acme");
        marca.getStyleClass().add("login-brand-name");
        Label encabezado = new Label("Bienvenido");
        encabezado.getStyleClass().add("login-title");
        Label ayuda = new Label("Inicia sesión para continuar");
        ayuda.getStyleClass().add("login-help");
        ayuda.setWrapText(true);
        ayuda.setAlignment(Pos.CENTER);
        ayuda.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);
        VBox cabecera = new VBox(4, crearEscudo(), marca, encabezado, ayuda);
        cabecera.setAlignment(Pos.CENTER);
        if (AccesoRapidoDemo.modoDemoActivo(credencialesDemo)) {
            cabecera.getChildren().add(AccesoRapidoDemo.crearBadgeModoDemo());
        }

        Label etiquetaCorreo = new Label("Correo institucional");
        etiquetaCorreo.getStyleClass().add("login-field-label");
        etiquetaCorreo.setLabelFor(correo);
        correo.setPromptText("nombre@empresa.com");
        correo.setPrefHeight(44);
        correo.getStyleClass().add("login-input");
        Label etiquetaContrasena = new Label("Contraseña");
        etiquetaContrasena.getStyleClass().add("login-field-label");
        etiquetaContrasena.setLabelFor(contrasena);
        contrasena.setPromptText("Ingresa tu contraseña");
        contrasena.setPrefHeight(44);
        contrasena.getStyleClass().add("login-input");
        contrasenaVisible.setPromptText("Ingresa tu contraseña");
        contrasenaVisible.setPrefHeight(44);
        contrasenaVisible.getStyleClass().add("login-input");
        contrasena.textProperty().bindBidirectional(contrasenaVisible.textProperty());
        contrasena.visibleProperty().bind(mostrarContrasena.selectedProperty().not());
        contrasena.managedProperty().bind(contrasena.visibleProperty());
        contrasenaVisible.visibleProperty().bind(mostrarContrasena.selectedProperty());
        contrasenaVisible.managedProperty().bind(contrasenaVisible.visibleProperty());
        StackPane campoContrasena = new StackPane(contrasena, contrasenaVisible);
        HBox.setHgrow(campoContrasena, Priority.ALWAYS);
        mostrarContrasena.getStyleClass().add("password-toggle");
        mostrarContrasena.setAccessibleText("Mostrar u ocultar la contraseña");
        mostrarContrasena.disableProperty().bind(ingresar.disableProperty());
        mostrarContrasena.selectedProperty().addListener((observable, anterior, visible) -> {
            mostrarContrasena.setText(visible ? "Ocultar" : "Mostrar");
            TextField campoActivo = visible ? contrasenaVisible : contrasena;
            campoActivo.requestFocus();
            campoActivo.positionCaret(campoActivo.getText().length());
        });
        HBox filaContrasena = new HBox(8, campoContrasena, mostrarContrasena);
        filaContrasena.setAlignment(Pos.CENTER_LEFT);
        contrasenaVisible.setOnAction(event -> iniciarSesion());
        mensaje.setWrapText(true);
        mensaje.getStyleClass().add("login-message");
        mensaje.visibleProperty().bind(mensaje.textProperty().isNotEmpty());
        mensaje.managedProperty().bind(mensaje.visibleProperty());

        ingresar.setMaxWidth(Double.MAX_VALUE);
        ingresar.setPrefHeight(44);
        ingresar.getStyleClass().add("login-submit");
        ingresar.setDefaultButton(true);
        ingresar.setOnAction(event -> iniciarSesion());
        contrasena.setOnAction(event -> iniciarSesion());

        Label rolInfo = new Label("Las opciones disponibles dependen del rol de tu cuenta.");
        rolInfo.getStyleClass().add("login-help");
        rolInfo.setWrapText(true);

        // Selector de múltiples cuentas activas en modo demostración (AutenticacionService)
        ComboBox<UsuarioReferencia> selectorCuentaDemo = new ComboBox<>();
        selectorCuentaDemo.setMaxWidth(Double.MAX_VALUE);
        selectorCuentaDemo.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(UsuarioReferencia u, boolean empty) {
                super.updateItem(u, empty);
                setText(empty || u == null ? null : u.nombre() + " · " + u.email());
            }
        });
        selectorCuentaDemo.setButtonCell(new ListCell<>() {
            @Override
            protected void updateItem(UsuarioReferencia u, boolean empty) {
                super.updateItem(u, empty);
                setText(empty || u == null ? null : u.nombre() + " (" + u.email() + ")");
            }
        });
        Label lblCuentaDemo = new Label("Cuenta de demostración activa");
        lblCuentaDemo.getStyleClass().add("login-field-label");
        VBox cajaCuentasDemo = new VBox(6, lblCuentaDemo, selectorCuentaDemo);
        cajaCuentasDemo.setVisible(false);
        cajaCuentasDemo.managedProperty().bind(cajaCuentasDemo.visibleProperty());

        AtomicLong generacionDemo = new AtomicLong();
        selectorCuentaDemo.setOnAction(ev -> {
            UsuarioReferencia elegida = selectorCuentaDemo.getValue();
            EspacioTrabajo esp = espacioSeleccionado;
            if (elegida == null || esp == null || esp.rol == null) {
                return;
            }
            AccesoRapidoDemo.limpiarCampos(correo, contrasena);
            long ticket = generacionDemo.incrementAndGet();
            Task<Optional<CredencialesDemostracion.Credencial>> tarea = new Task<>() {
                @Override
                protected Optional<CredencialesDemostracion.Credencial> call() {
                    return autenticacion.precargarDemostracion(credencialesDemo, esp.rol, elegida.email());
                }
            };
            tarea.setOnSucceeded(e -> {
                if (ticket != generacionDemo.get() || espacioSeleccionado != esp) {
                    return;
                }
                tarea.getValue().ifPresentOrElse(
                        cred -> {
                            correo.setText(cred.email());
                            contrasena.setText(cred.contrasena());
                        },
                        () -> AccesoRapidoDemo.limpiarCampos(correo, contrasena));
            });
            iniciarConsultaDemo(tarea, "sica-login-precarga-demo");
        });

        VBox campos = new VBox(13,
                rolInfo,
                cajaCuentasDemo,
                new VBox(6, etiquetaCorreo, correo),
                new VBox(6, etiquetaContrasena, filaContrasena),
                ingresar,
                mensaje);
        campos.managedProperty().bind(campos.visibleProperty());
        campos.setVisible(false);
        ingresar.setDefaultButton(false);
        encabezado.setText("Elige un espacio");
        ayuda.setText("Usa tu cuenta institucional o consulta cómo ingresar como visitante.");
        GridPane selector = new GridPane();
        selector.setHgap(12);
        selector.setVgap(10);
        selector.setMaxHeight(Region.USE_PREF_SIZE);
        for (int i = 0; i < 2; i++) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(50);
            selector.getColumnConstraints().add(columna);
        }
        selector.managedProperty().bind(selector.visibleProperty());
        int indice = 0;
        for (EspacioTrabajo espacio : EspacioTrabajo.values()) {
            if (espacio == EspacioTrabajo.GENERAL) {
                continue;
            }
            Label titulo = new Label(espacio.icono + "  " + espacio.titulo);
            titulo.getStyleClass().add("workspace-option-title");
            Label descripcion = new Label(espacio.descripcion);
            descripcion.setWrapText(true);
            Button opcion = new Button(null, new VBox(4, titulo, descripcion));
            opcion.setAccessibleText(espacio.titulo);
            opcion.setMaxWidth(Double.MAX_VALUE);
            opcion.setPrefHeight(80);
            opcion.setMaxHeight(80);
            opcion.getStyleClass().addAll("workspace-option", espacio.estilo);
            opcion.setOnAction(event -> {
                if (espacio == EspacioTrabajo.VISITANTES) {
                    AccesoRapidoDemo.limpiarCampos(correo, contrasena);
                    abrirVisitantes.run();
                    return;
                }
                mostrarContrasena.setSelected(false);
                cajaCuentasDemo.setVisible(false);
                selectorCuentaDemo.getItems().clear();
                AccesoRapidoDemo.aplicarPrecarga(espacio, credencialesDemo, correo, contrasena);
                espacioSeleccionado = espacio;
                encabezado.setText(espacio.titulo);
                ayuda.setText("Inicia sesión para continuar");
                selector.setVisible(false);
                campos.setVisible(true);
                AnimacionesSica.aparecerPanel(campos, true);
                ingresar.setDefaultButton(true);
                tarjeta.setMaxWidth(490);
                correo.requestFocus();
                if (espacio.rol != null && AccesoRapidoDemo.modoDemoActivo(credencialesDemo)) {
                    long ticket = generacionDemo.incrementAndGet();
                    Task<List<UsuarioReferencia>> cargarCuentas = new Task<>() {
                        @Override
                        protected List<UsuarioReferencia> call() {
                            return autenticacion.cuentasDemostracion(credencialesDemo, espacio.rol);
                        }
                    };
                    cargarCuentas.setOnSucceeded(e -> {
                        if (ticket != generacionDemo.get() || espacioSeleccionado != espacio) {
                            return;
                        }
                        List<UsuarioReferencia> lista = cargarCuentas.getValue();
                        if (lista.size() > 1) {
                            selectorCuentaDemo.getItems().setAll(lista);
                            lista.stream()
                                    .filter(u -> u.email().equalsIgnoreCase(correo.getText()))
                                    .findFirst()
                                    .ifPresent(selectorCuentaDemo::setValue);
                            cajaCuentasDemo.setVisible(true);
                        }
                    });
                    iniciarConsultaDemo(cargarCuentas, "sica-login-cuentas-demo");
                }
            });
            if (espacio == EspacioTrabajo.VISITANTES) {
                selector.add(opcion, 0, indice / 2, 2, 1);
            } else {
                selector.add(opcion, indice % 2, indice / 2);
            }
            indice++;
        }
        Button volver = new Button("Volver a los espacios");
        volver.getStyleClass().add("login-visitor");
        volver.disableProperty().bind(ingresar.disableProperty());
        volver.visibleProperty().bind(selector.visibleProperty().not());
        volver.managedProperty().bind(volver.visibleProperty());
        volver.setOnAction(event -> {
            generacionDemo.incrementAndGet();
            cancelarConsultaDemo();
            cajaCuentasDemo.setVisible(false);
            selectorCuentaDemo.getItems().clear();
            campos.setVisible(false);
            ingresar.setDefaultButton(false);
            selector.setVisible(true);
            espacioSeleccionado = null;
            AccesoRapidoDemo.limpiarCampos(correo, contrasena);
            mostrarContrasena.setSelected(false);
            mensaje.setText("");
            encabezado.setText("Elige un espacio");
            ayuda.setText("Usa tu cuenta institucional o consulta cómo ingresar como visitante.");
            tarjeta.setMaxWidth(650);
            selector.getChildren().getFirst().requestFocus();
        });
        HBox pie = new HBox(volver);
        pie.managedProperty().bind(volver.visibleProperty());
        pie.setAlignment(Pos.CENTER);
        Separator separadorFormulario = new Separator();
        separadorFormulario.visibleProperty().bind(campos.visibleProperty());
        separadorFormulario.managedProperty().bind(campos.visibleProperty());
        tarjeta.setMaxWidth(650);
        tarjeta.getChildren().addAll(cabecera, separadorFormulario, selector, campos, pie);
        getChildren().add(tarjeta);
        sceneProperty().addListener((obs, anterior, actual) -> {
            if (anterior != null && actual == null) {
                generacionDemo.incrementAndGet();
                cancelarConsultaDemo();
                if (intentoEnCurso != null) {
                    intentoEnCurso.cancel();
                    intentoEnCurso = null;
                }
                AccesoRapidoDemo.limpiarCampos(correo, contrasena);
            }
        });
    }

    private void iniciarConsultaDemo(Task<?> tarea, String nombre) {
        cancelarConsultaDemo();
        consultaDemo = tarea;
        Thread hilo = new Thread(tarea, nombre);
        hilo.setDaemon(true);
        hilo.start();
    }

    private void cancelarConsultaDemo() {
        if (consultaDemo != null) {
            consultaDemo.cancel();
            consultaDemo = null;
        }
    }

    private Path crearEscudo() {
        Path escudo = new Path(
                new MoveTo(24, 1),
                new QuadCurveTo(33, 7, 45, 9),
                new LineTo(45, 21),
                new QuadCurveTo(45, 40, 24, 50),
                new QuadCurveTo(3, 40, 3, 21),
                new LineTo(3, 9),
                new QuadCurveTo(15, 7, 24, 1),
                new ClosePath(),
                new MoveTo(16, 24),
                new LineTo(16, 19),
                new QuadCurveTo(24, 8, 32, 19),
                new LineTo(32, 24),
                new MoveTo(14, 24),
                new LineTo(34, 24),
                new LineTo(34, 35),
                new LineTo(14, 35),
                new ClosePath());
        escudo.getStyleClass().add("login-shield");
        escudo.setMouseTransparent(true);
        return escudo;
    }

    // Solicita la autenticación antes de abrir el espacio de trabajo.
    private void iniciarSesion() {
        if (intentoEnCurso != null || espacioSeleccionado == null || espacioSeleccionado == EspacioTrabajo.VISITANTES) {
            return;
        }
        String email = correo.getText();
        String clave = contrasena.getText();
        Task<Usuario> intento = new Task<>() {
            @Override
            protected Usuario call() {
                return autenticacion.autenticar(email, clave);
            }
        };
        intentoEnCurso = intento;
        actualizarCarga(true);
        mensaje.setText("");
        intento.setOnSucceeded(event -> {
            terminarIntento();
            correo.clear();
            alAutenticar.accept(intento.getValue(), espacioSeleccionado);
        });
        intento.setOnFailed(event -> {
            terminarIntento();
            Throwable causa = intento.getException();
            if (causa instanceof SecurityException) {
                mensaje.setText("Credenciales inválidas.");
            } else if (causa instanceof IllegalStateException estado
                    && estado.getMessage() != null
                    && estado.getMessage().contains("Database setting is missing")) {
                mensaje.setText(
                        "Falta configurar la conexión a MySQL. Define SICA_DB_URL, SICA_DB_USER "
                                + "y SICA_DB_PASSWORD o configura config.properties.");
                System.getLogger(LoginView.class.getName()).log(
                        System.Logger.Level.WARNING, "No hay configuración de base de datos", causa);
            } else if (causa instanceof PersistenciaException || causa instanceof IllegalStateException) {
                mensaje.setText(
                        "No se pudo conectar con MySQL. Verifica que el servicio esté activo y "
                                + "la configuración de conexión.");
                System.getLogger(LoginView.class.getName()).log(
                        System.Logger.Level.ERROR, "Falló la autenticación por un error de persistencia", causa);
            } else {
                System.getLogger(LoginView.class.getName()).log(System.Logger.Level.ERROR,
                        "Error inesperado durante la autenticación", causa);
                mensaje.setText("Ocurrió un error al iniciar sesión. Inténtalo de nuevo.");
            }
            contrasena.requestFocus();
        });
        Thread hilo = new Thread(intento, "sica-autenticacion");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void terminarIntento() {
        contrasena.clear();
        intentoEnCurso = null;
        actualizarCarga(false);
    }

    private void actualizarCarga(boolean cargando) {
        ingresar.setText(cargando ? "Verificando…" : "Iniciar sesión");
        ingresar.setDisable(cargando);
        correo.setDisable(cargando);
        contrasena.setDisable(cargando);
        contrasenaVisible.setDisable(cargando);
    }
}
