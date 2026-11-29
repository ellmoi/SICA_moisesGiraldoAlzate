package com.zona_acme.presentation.gui;

import com.zona_acme.application.ExpedienteDigitalService.ExpedientePersona;
import com.zona_acme.application.ExportacionSicaService;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.io.File;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Stage;

/**
 * Diálogo documental de exportación e impresión de expedientes y ocupación.
 * Utiliza {@link ExportacionSicaService} para exportación CSV real y auditada de ingresos abiertos,
 * y {@link PrinterJob} de JavaFX para impresión en composición documental clara.
 * Nunca expone contraseñas, tokens secretos ni formatos no implementados.
 */
final class ExportacionDocumentalDialog {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-exportacion-doc");
        t.setDaemon(true);
        return t;
    });

    private ExportacionDocumentalDialog() {}

    /** Muestra vista previa documental imprimible para un ExpedientePersona autorizado. */
    static void mostrarVistaImpresionExpediente(
            Stage owner,
            Usuario operador,
            ExpedientePersona expediente,
            ConfiguracionVisual config) {
        Objects.requireNonNull(expediente);
        Persona p = expediente.persona();
        List<Visita> visitas = expediente.visitas().orElse(List.of());
        List<Incidente> incidentes = expediente.incidentes().orElse(List.of());

        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Vista previa documental · Expediente de " + p.nombre());
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        CheckBox chkFoto = new CheckBox("Incluir fotografía de perfil");
        chkFoto.setSelected(true);
        CheckBox chkHistorial = new CheckBox("Incluir historial de visitas (" + visitas.size() + ")");
        chkHistorial.setSelected(!visitas.isEmpty());
        chkHistorial.setDisable(visitas.isEmpty());
        CheckBox chkInc = new CheckBox("Incluir incidentes (" + incidentes.size() + ")");
        chkInc.setSelected(!incidentes.isEmpty());
        chkInc.setDisable(incidentes.isEmpty());

        VBox hoja = new VBox(12);
        hoja.setPadding(new Insets(24, 28, 24, 28));
        // Hoja documental siempre clara para evitar fondos oscuros al imprimir
        hoja.setStyle("-fx-background-color: #FFFFFF; -fx-border-color: #CBD5E1; -fx-border-radius: 10; -fx-background-radius: 10;");

        Runnable renderizarHoja = () -> {
            hoja.getChildren().clear();
            Label enc = new Label("SICA · ZONA ACME — EXPEDIENTE INDIVIDUAL");
            enc.setStyle("-fx-font-size: 11px; -fx-font-weight: bold; -fx-text-fill: #64748B;");
            Label tit = new Label(p.nombre());
            tit.setStyle("-fx-font-size: 20px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");
            Label meta = new Label("Documento: " + p.documentoIdentidad()
                    + "  ·  Empresa: " + (p.empresa() == null ? "Sin empresa" : p.empresa().nombre())
                    + "  ·  Tipo: " + p.tipoPersona().name()
                    + "  ·  Estado: " + (p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO ? "Activo" : "Con prohibición de ingreso"));
            meta.setWrapText(true);
            meta.setStyle("-fx-font-size: 12.5px; -fx-text-fill: #334155;");

            HBox top = new HBox(14);
            top.setAlignment(Pos.CENTER_LEFT);
            if (chkFoto.isSelected()) {
                top.getChildren().add(AvataresSica.crearAvatar(p, 82));
            }
            top.getChildren().add(new VBox(3, enc, tit, meta));
            hoja.getChildren().addAll(top, new Separator());

            if (chkHistorial.isSelected() && !visitas.isEmpty()) {
                Label sh = new Label("Historial reciente de visitas (máx. 15 en vista previa)");
                sh.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");
                hoja.getChildren().add(sh);
                visitas.stream().limit(15).forEach(v -> {
                    Label row = new Label(String.format("• Visita #%d | %s | Prog: %s | Ent: %s | Sal: %s",
                            v.id(),
                            v.estado().nombreEnCatalogo(),
                            v.fechaVisitaProgramada().format(FECHA_HORA),
                            v.fechaEntrada() == null ? "—" : v.fechaEntrada().format(FECHA_HORA),
                            v.fechaSalida() == null ? "—" : v.fechaSalida().format(FECHA_HORA)));
                    row.setWrapText(true);
                    row.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #1E293B;");
                    hoja.getChildren().add(row);
                });
            }
            if (chkInc.isSelected() && !incidentes.isEmpty()) {
                Label si = new Label("Incidentes autorizados");
                si.setStyle("-fx-font-size: 13px; -fx-font-weight: bold; -fx-text-fill: #0F172A;");
                hoja.getChildren().addAll(new Separator(), si);
                incidentes.stream().limit(10).forEach(i -> {
                    Label row = new Label("• Incidente #" + i.id() + " (" + i.fecha().format(FECHA_HORA)
                            + "): " + i.descripcion());
                    row.setWrapText(true);
                    row.setStyle("-fx-font-size: 11.5px; -fx-text-fill: #1E293B;");
                    hoja.getChildren().add(row);
                });
            }
            Label pie = new Label("Generado el " + LocalDateTime.now().format(FECHA_HORA)
                    + " por " + (operador == null ? "Operador" : operador.nombre())
                    + " · Documento informativo sin contraseñas ni tokens secretos.");
            pie.setStyle("-fx-font-size: 10.5px; -fx-text-fill: #64748B;");
            hoja.getChildren().addAll(new Separator(), pie);
        };
        chkFoto.selectedProperty().addListener((o, a, b) -> renderizarHoja.run());
        chkHistorial.selectedProperty().addListener((o, a, b) -> renderizarHoja.run());
        chkInc.selectedProperty().addListener((o, a, b) -> renderizarHoja.run());
        renderizarHoja.run();

        ScrollPane scroll = new ScrollPane(hoja);
        scroll.setFitToWidth(true);
        scroll.setPrefSize(680, 420);

        Label estado = new Label("Formato disponible: Impresión directa del sistema (PDF nativo pendiente de librería).");
        estado.getStyleClass().add("panel-subtitle");
        Button btnImprimir = new Button("Imprimir documento");
        btnImprimir.getStyleClass().add("login-submit");
        btnImprimir.setStyle("-fx-font-size: 12px; -fx-padding: 8 16;");
        btnImprimir.setGraphic(IconosSica.crear(IconosSica.Tipo.IMPRIMIR, 14, "#FFFFFF"));
        btnImprimir.setOnAction(e -> {
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) {
                estado.setText("No se detectó una impresora instalada en este equipo.");
                return;
            }
            if (job.showPrintDialog(owner) && job.printPage(hoja)) {
                job.endJob();
                estado.setText("Documento enviado correctamente a la cola de impresión.");
            } else {
                estado.setText("Impresión cancelada por el usuario.");
            }
        });

        HBox controles = new HBox(12, chkFoto, chkHistorial, chkInc);
        controles.setAlignment(Pos.CENTER_LEFT);
        HBox acciones = new HBox(12, btnImprimir, estado);
        acciones.setAlignment(Pos.CENTER_LEFT);
        dialogo.getDialogPane().setContent(new VBox(12, controles, scroll, acciones));
        dialogo.showAndWait();
    }

    /** Diálogo real de exportación CSV auditada de ingresos abiertos mediante ExportacionSicaService. */
    static void mostrarExportacionCsvOcupacion(
            Stage owner,
            Usuario actor,
            ExportacionSicaService exportacionService,
            ConfiguracionVisual config) {
        Objects.requireNonNull(exportacionService);
        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Exportar ocupación registrada (CSV auditado)");
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Label titulo = new Label("Exportación CSV de ingresos abiertos");
        titulo.getStyleClass().add("section-title");
        Label desc = new Label(
                "Genera un archivo CSV UTF-8 con protección contra inyección de fórmulas y registra "
                        + "el evento correspondiente en la bitácora inmutable de auditoría.");
        desc.setWrapText(true);
        desc.getStyleClass().add("panel-subtitle");

        ComboBox<String> filtroTipo = new ComboBox<>();
        filtroTipo.getItems().addAll("Todos (Trabajadores e Invitados)", "Solo Trabajadores", "Solo Invitados");
        filtroTipo.setValue("Todos (Trabajadores e Invitados)");

        Label estado = new Label("Selecciona el alcance y pulsa Exportar CSV.");
        estado.setWrapText(true);
        estado.getStyleClass().add("panel-subtitle");

        Button btnExportar = new Button("Exportar CSV…");
        btnExportar.getStyleClass().add("login-submit");
        btnExportar.setStyle("-fx-font-size: 12.5px; -fx-padding: 8 16;");
        btnExportar.setOnAction(e -> {
            FileChooser chooser = new FileChooser();
            chooser.setTitle("Guardar exportación CSV de ingresos abiertos");
            chooser.setInitialFileName("sica-ingresos-abiertos.csv");
            chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Archivo CSV (*.csv)", "*.csv"));
            File destino = chooser.showSaveDialog(owner);
            if (destino == null) {
                return;
            }
            Persona.TipoPersona tipo = "Solo Trabajadores".equals(filtroTipo.getValue())
                    ? Persona.TipoPersona.TRABAJADOR
                    : "Solo Invitados".equals(filtroTipo.getValue()) ? Persona.TipoPersona.INVITADO : null;

            btnExportar.setDisable(true);
            estado.setText("Exportando y registrando auditoría…");
            CompletableFuture.supplyAsync(() -> {
                try {
                    return exportacionService.exportarIngresosAbiertos(actor, tipo, destino.toPath());
                } catch (Exception ex) {
                    throw new RuntimeException(ex);
                }
            }, EJECUTOR).whenComplete((filas, error) -> Platform.runLater(() -> {
                btnExportar.setDisable(false);
                if (error != null) {
                    Throwable causa = error.getCause() != null ? error.getCause() : error;
                    estado.setText("Error al exportar: " + causa.getMessage());
                } else {
                    estado.setText("Exportación completada: " + filas + " fila(s) guardadas en "
                            + destino.getAbsolutePath());
                }
            }));
        });

        VBox cuerpo = new VBox(12, titulo, desc, filtroTipo, btnExportar, estado);
        cuerpo.setPrefWidth(520);
        cuerpo.setPadding(new Insets(8));
        dialogo.getDialogPane().setContent(cuerpo);
        dialogo.showAndWait();
    }
}
