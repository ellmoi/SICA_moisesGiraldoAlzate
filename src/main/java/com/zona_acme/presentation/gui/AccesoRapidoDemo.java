package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialesDemostracion;
import com.zona_acme.application.CredencialesDemostracion.Credencial;
import java.util.Objects;
import java.util.Optional;
import javafx.geometry.Pos;
import javafx.scene.control.Label;
import javafx.scene.control.TextInputControl;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Auxiliar visual opt-in para el modo de demostración local.
 * Delega la obtención de credenciales exclusivamente a {@link CredencialesDemostracion}
 * (variables de entorno {@code SICA_MODO_DEMO=true} y {@code SICA_DEMO_PASSWORD}),
 * sin incluir jamás contraseñas en código fuente y manteniendo la autenticación BCrypt normal.
 */
final class AccesoRapidoDemo {
    private AccesoRapidoDemo() {}

    /**
     * Indica si el modo demostración local está habilitado para al menos un espacio protegido.
     */
    static boolean modoDemoActivo(CredencialesDemostracion credenciales) {
        Objects.requireNonNull(credenciales, "CredencialesDemostracion es obligatorio.");
        for (EspacioTrabajo espacio : EspacioTrabajo.values()) {
            if (espacio.rol != null && credenciales.paraRol(espacio.rol).isPresent()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Devuelve la credencial demo configurada para un espacio protegido, o vacío para
     * espacios no protegidos ({@code VISITANTES}, {@code GENERAL}) o cuando el modo demo está inactivo.
     */
    static Optional<Credencial> precargarPara(EspacioTrabajo espacio, CredencialesDemostracion credenciales) {
        Objects.requireNonNull(credenciales, "CredencialesDemostracion es obligatorio.");
        if (espacio == null || espacio.rol == null) {
            return Optional.empty();
        }
        return credenciales.paraRol(espacio.rol);
    }

    /**
     * Precarga los controles de correo y contraseña únicamente cuando el modo demostración local
     * está activo; de lo contrario limpia los campos para un inicio de sesión estándar.
     * El usuario siempre debe pulsar "Ingresar" para autenticar mediante BCrypt y auditoría.
     */
    static boolean aplicarPrecarga(
            EspacioTrabajo espacio,
            CredencialesDemostracion credenciales,
            TextInputControl campoCorreo,
            TextInputControl campoContrasena) {
        Optional<Credencial> credencial = precargarPara(espacio, credenciales);
        if (credencial.isPresent()) {
            if (campoCorreo != null) {
                campoCorreo.setText(credencial.get().email());
            }
            if (campoContrasena != null) {
                campoContrasena.setText(credencial.get().contrasena());
            }
            return true;
        }
        limpiarCampos(campoCorreo, campoContrasena);
        return false;
    }

    /** Limpia correo y contraseña al cambiar de espacio o cerrar sesión. */
    static void limpiarCampos(TextInputControl campoCorreo, TextInputControl campoContrasena) {
        if (campoCorreo != null) {
            campoCorreo.clear();
        }
        if (campoContrasena != null) {
            campoContrasena.clear();
        }
    }

    /** Etiqueta visual discreta para identificar visualmente que el entorno local está en modo demo. */
    static HBox crearBadgeModoDemo() {
        Label punto = new Label("●");
        punto.setStyle("-fx-text-fill: #D97706; -fx-font-size: 10px;");
        Label texto = new Label("Modo demostración");
        texto.setStyle("-fx-font-weight: 700; -fx-font-size: 12px;");
        HBox badge = new HBox(6, punto, texto);
        badge.setAlignment(Pos.CENTER_LEFT);
        badge.setMaxWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        badge.getStyleClass().add("demo-mode-pill");
        return badge;
    }

    /** Tarjeta informativa para pruebas simultáneas con múltiples sesiones independientes. */
    static VBox crearTarjetaSesionesSimultaneas() {
        VBox tarjeta = new VBox(6);
        tarjeta.getStyleClass().add("data-panel");
        Label titulo = new Label("Sesiones simultáneas independientes");
        titulo.getStyleClass().add("section-title");
        Label cuerpo = new Label(
                "Para demostrar dos roles a la vez (por ejemplo, Funcionario y Guarda), "
                        + "inicia dos instancias con `mvn javafx:run` desde terminales separadas "
                        + "compartiendo la misma base demo y `SICA_QR_SECRET`.");
        cuerpo.getStyleClass().add("panel-subtitle");
        cuerpo.setWrapText(true);
        tarjeta.getChildren().addAll(titulo, cuerpo);
        return tarjeta;
    }
}
