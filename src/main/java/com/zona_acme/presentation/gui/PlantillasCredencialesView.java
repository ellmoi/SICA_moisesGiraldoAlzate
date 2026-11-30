package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.IdentificacionAccesoService;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Plantillas visuales profesionales de carne empresarial (con vista previa de impresion)
 * y pase individual de visita con codigo QR real generado por el servicio autorizado.
 */
final class PlantillasCredencialesView {
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private PlantillasCredencialesView() {}

    static VBox crearTarjetaCarne(Persona persona) {
        Objects.requireNonNull(persona, "La persona es obligatoria.");
        String codigo = IdentificacionAccesoService.generarCodigoCarne(persona);
        boolean activo = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;

        Label banda = new Label("ZONA ACME  ·  CARNÉ EMPRESARIAL DE IDENTIFICACIÓN");
        banda.getStyleClass().add("pass-card-header");
        banda.setMaxWidth(Double.MAX_VALUE);

        Node foto = AvataresSica.crearAvatar(persona, 88);
        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("section-title");
        nombre.setWrapText(true);
        Label empresa = new Label(persona.empresa() == null ? "Visitante externo" : persona.empresa().nombre());
        empresa.getStyleClass().add("help-copy");
        Label tipo = new Label("Categoría: " + (persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR
                ? "Trabajador" : "Invitado"));
        tipo.getStyleClass().add("panel-subtitle");
        Label idCredencial = new Label("Identificador: " + codigo);
        idCredencial.getStyleClass().add("form-label");
        idCredencial.setWrapText(true);
        Label estado = new Label(activo ? "✓ Acceso vigente: Activo" : "⊘ Acceso restringido: Ingreso prohibido");
        estado.getStyleClass().addAll("status-chip", activo ? "status-success" : "status-danger");
        estado.setMaxWidth(Region.USE_PREF_SIZE);

        VBox datos = new VBox(5, nombre, empresa, tipo, idCredencial, estado);
        HBox.setHgrow(datos, Priority.ALWAYS);

        Canvas qr = GeneradorQrSica.renderizarEnCanvas(codigo, 134);
        StackPane marcoQr = new StackPane(qr);
        marcoQr.getStyleClass().add("qr-frame");

        HBox cuerpo = new HBox(16, foto, datos, marcoQr);
        cuerpo.setAlignment(Pos.CENTER_LEFT);
        cuerpo.getStyleClass().add("badge-card-body");

        Label pie = new Label(
                "Vigencia determinada por el estado activo en SICA · Presentar en portería para verificación.");
        pie.setWrapText(true);
        pie.getStyleClass().add("form-hint");

        VBox tarjeta = new VBox(12, banda, cuerpo, pie);
        tarjeta.getStyleClass().add("pass-card");
        return tarjeta;
    }

    static void mostrarVistaImpresionCarne(Stage owner, ConfiguracionVisual config, Persona persona) {
        VBox tarjeta = crearTarjetaCarne(persona);
        String codigo = IdentificacionAccesoService.generarCodigoCarne(persona);

        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Vista previa de carné · " + persona.nombre());
        dialogo.setHeaderText("Plantilla de carné empresarial");
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Label estadoImpresion = new Label();
        estadoImpresion.getStyleClass().add("panel-subtitle");

        Button btnImprimir = new Button("Imprimir carné");
        btnImprimir.getStyleClass().addAll("quick-action-button", "action-entry");
        btnImprimir.setOnAction(e -> {
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) {
                estadoImpresion.setText("No se detectó una impresora instalada en este equipo.");
                return;
            }
            if (job.showPrintDialog(owner)) {
                boolean ok = job.printPage(tarjeta);
                if (ok) {
                    job.endJob();
                    estadoImpresion.setText("✓ Carné enviado a la cola de impresión.");
                } else {
                    estadoImpresion.setText("No se pudo completar la impresión.");
                }
            }
        });

        Button btnCopiar = new Button("Copiar código");
        btnCopiar.getStyleClass().add("quick-action-button");
        btnCopiar.setOnAction(e -> {
            ClipboardContent cc = new ClipboardContent();
            cc.putString(codigo);
            Clipboard.getSystemClipboard().setContent(cc);
            estadoImpresion.setText("✓ Código " + codigo + " copiado al portapapeles.");
        });

        HBox acciones = new HBox(10, btnImprimir, btnCopiar, estadoImpresion);
        acciones.setAlignment(Pos.CENTER_LEFT);

        VBox contenedor = new VBox(12, tarjeta, acciones);
        contenedor.setPrefWidth(620);
        contenedor.getStyleClass().add("dialog-fields");
        dialogo.getDialogPane().setContent(contenedor);
        dialogo.showAndWait();
    }

    static VBox crearPlantillaPaseVisita(Visita visita, CredencialQrService qrService) {
        Objects.requireNonNull(visita, "La visita es obligatoria.");
        Persona persona = visita.persona();

        Label banda = new Label("ZONA ACME  ·  PASE DE VISITA #" + visita.id());
        banda.getStyleClass().add("pass-card-header");
        banda.setMaxWidth(Double.MAX_VALUE);

        Node foto = AvataresSica.crearAvatar(persona, 84);
        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("section-title");
        nombre.setWrapText(true);
        Label empresa = new Label("Empresa: " + (persona.empresa() == null
                ? "Visitante independiente" : persona.empresa().nombre()));
        empresa.getStyleClass().add("help-copy");
        Label anfitrion = new Label("Anfitrión responsable: " + (visita.funcionarioAnfitrion() == null
                ? "Sin asignar" : visita.funcionarioAnfitrion().nombre()));
        anfitrion.getStyleClass().add("panel-subtitle");
        Label fecha = new Label("Fecha programada: " + visita.fechaVisitaProgramada().format(FECHA_HORA));
        fecha.getStyleClass().add("form-label");
        Label estado = new Label(visita.estado().nombreEnCatalogo());
        estado.getStyleClass().addAll("status-chip",
                visita.estado() == Visita.EstadoVisita.APROBADO ? "status-info"
                        : visita.estado() == Visita.EstadoVisita.DENTRO ? "status-success"
                        : visita.estado() == Visita.EstadoVisita.RECHAZADO ? "status-danger"
                        : "status-warning");
        estado.setMaxWidth(Region.USE_PREF_SIZE);

        VBox info = new VBox(5, nombre, empresa, anfitrion, fecha, estado);
        HBox.setHgrow(info, Priority.ALWAYS);

        Node bloqueQr;
        if (visita.estado() == Visita.EstadoVisita.APROBADO && qrService != null) {
            CredencialQrService.CredencialQr cred = qrService.generarParaVisita(visita);
            Canvas qr = GeneradorQrSica.renderizarEnCanvas(cred.token(), 146);
            StackPane marco = new StackPane(qr);
            marco.getStyleClass().add("qr-frame");
            Label vig = new Label("Válido hasta " + cred.expiraEn().format(FECHA_HORA));
            vig.getStyleClass().add("panel-subtitle");
            VBox box = new VBox(4, marco, vig);
            box.setAlignment(Pos.CENTER);
            bloqueQr = box;
        } else {
            Label sinQr = new Label("Código QR disponible únicamente cuando la visita está Aprobada.");
            sinQr.setWrapText(true);
            sinQr.setMaxWidth(150);
            sinQr.getStyleClass().add("empty-state");
            bloqueQr = sinQr;
        }

        HBox cuerpo = new HBox(16, foto, info, bloqueQr);
        cuerpo.setAlignment(Pos.CENTER_LEFT);
        cuerpo.getStyleClass().add("badge-card-body");

        Label instrucciones = new Label(
                "Instrucciones de llegada: Presenta tu documento de identidad y este pase en portería. "
                        + "El ingreso queda sujeto a verificación vigente en SICA.");
        instrucciones.setWrapText(true);
        instrucciones.getStyleClass().add("form-hint");

        VBox pase = new VBox(12, banda, cuerpo, new Separator(), instrucciones);
        pase.getStyleClass().add("pass-card");
        return pase;
    }
}
