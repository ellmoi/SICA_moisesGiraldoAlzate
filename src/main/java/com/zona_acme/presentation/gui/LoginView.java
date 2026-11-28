package com.zona_acme.presentation.gui;

import com.zona_acme.application.AutenticacionService;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.ClosePath;
import javafx.scene.shape.LineTo;
import javafx.scene.shape.MoveTo;
import javafx.scene.shape.Path;
import javafx.scene.shape.QuadCurveTo;

final class LoginView extends VBox {
    private final AutenticacionService autenticacion;
    private final Consumer<Usuario> alAutenticar;
    private final TextField correo = new TextField();
    private final PasswordField contrasena = new PasswordField();
    private final TextField contrasenaVisible = new TextField();
    private final Label mensaje = new Label();
    private final Button ingresar = new Button("Iniciar sesión");
    private final ToggleButton mostrarContrasena = new ToggleButton("Mostrar");
    private Task<Usuario> intentoEnCurso;

    LoginView(AutenticacionService autenticacion, Consumer<Usuario> alAutenticar) {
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
        VBox campos = new VBox(13,
                rolInfo,
                new VBox(6, etiquetaCorreo, correo),
                new VBox(6, etiquetaContrasena, filaContrasena),
                ingresar,
                mensaje);
        campos.managedProperty().bind(campos.visibleProperty());
        Button visitante = new Button("Información para visitantes");
        visitante.getStyleClass().add("login-visitor");
        visitante.disableProperty().bind(ingresar.disableProperty());
        visitante.setOnAction(event -> {
            boolean mostrarFormulario = !campos.isVisible();
            campos.setVisible(mostrarFormulario);
            ingresar.setDefaultButton(mostrarFormulario);
            encabezado.setText(mostrarFormulario ? "Bienvenido" : "Solicitar visita");
            ayuda.setText(mostrarFormulario ? "Inicia sesión para continuar"
                    : "Este acceso no registra visitas. Presenta tu documento en portería; si tu visita "
                            + "no está anunciada, el guarda "
                            + "registrará la solicitud y el funcionario anfitrión decidirá sobre el ingreso.");
            visitante.setText(mostrarFormulario
                    ? "Información para visitantes" : "Volver al inicio de sesión");
            if (mostrarFormulario) {
                correo.requestFocus();
            } else {
                contrasena.clear();
                mensaje.setText("");
            }
        });
        HBox pie = new HBox(visitante);
        pie.setAlignment(Pos.CENTER);
        Separator separadorFormulario = new Separator();
        separadorFormulario.visibleProperty().bind(campos.visibleProperty());
        separadorFormulario.managedProperty().bind(campos.visibleProperty());
        tarjeta.getChildren().addAll(cabecera, separadorFormulario, campos, new Separator(), pie);
        getChildren().add(tarjeta);
        javafx.application.Platform.runLater(correo::requestFocus);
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

    private void iniciarSesion() {
        if (intentoEnCurso != null) {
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
            alAutenticar.accept(intento.getValue());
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
