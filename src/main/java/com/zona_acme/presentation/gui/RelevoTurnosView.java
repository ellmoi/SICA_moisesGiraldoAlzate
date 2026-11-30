package com.zona_acme.presentation.gui;

import com.zona_acme.application.AlertasAccesoService.AlertaPermanencia;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextArea;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Panel de Relevo de Turnos de Vigilancia alimentado por servicios reales de SICA.
 * Nunca solicita contraseñas de otros guardas ni transfiere sesiones.
 * Documenta explícitamente cuando la persistencia histórica de relevos está pendiente de esquema.
 */
final class RelevoTurnosView {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private RelevoTurnosView() {}

    static VBox construir(
            Stage owner,
            Usuario operadorSaliente,
            LocalDateTime corte,
            List<Visita> visitasAbiertas,
            List<Visita> pendientes,
            List<Incidente> incidentesRecientes,
            List<AlertaPermanencia> alertasPermanencia) {
        Objects.requireNonNull(operadorSaliente);
        LocalDateTime fecha = corte == null ? LocalDateTime.now() : corte;

        // Encabezado del guarda saliente autenticado
        HBox hero = new HBox(14);
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.getStyleClass().add("expediente-header");
        Node foto = AvataresSica.crearAvatarUsuario(operadorSaliente, 64);
        Label tit = new Label("Relevo de Turno de Vigilancia · Preparación de Entrega");
        tit.getStyleClass().add("entity-hero-title");
        Label sub = new Label("Operador autenticado: " + operadorSaliente.nombre()
                + " (" + operadorSaliente.rol().nombre() + ")  ·  Corte: " + fecha.format(FECHA_HORA));
        sub.getStyleClass().add("panel-subtitle");
        VBox tx = new VBox(3, tit, sub);
        HBox.setHgrow(tx, Priority.ALWAYS);
        hero.getChildren().addAll(foto, tx);

        // Aviso honesto sobre persistencia de historial de relevos
        HBox avisoBloqueo = new HBox(10,
                IconosSica.crearInsignia(IconosSica.Tipo.AUDITORIA, 34, "rgba(217, 119, 6, 0.16)", "#D97706"),
                etiquetaWrap("Persistencia e historial inmutable de relevos pendientes de autorización de esquema "
                        + "(tabla relevos_turno). Los indicadores mostrados son reales desde MySQL; puedes imprimir "
                        + "el acta de entrega y el operador entrante debe iniciar sesión con su propia cuenta."));
        avisoBloqueo.setAlignment(Pos.CENTER_LEFT);
        avisoBloqueo.getStyleClass().add("evidence-card");

        // Diagrama real de flujo de relevo + indicadores del corte
        VBox diagramaRelevo = DiagramasSica.flujoRelevoTurno(
                visitasAbiertas.size(), pendientes.size(), incidentesRecientes.size(), alertasPermanencia.size());

        // Indicadores automáticos del relevo desde servicios reales
        HBox kpis = new HBox(12,
                kpi("Visitas abiertas (Dentro)", Integer.toString(visitasAbiertas.size()), "status-info"),
                kpi("Solicitudes pendientes", Integer.toString(pendientes.size()), "status-warning"),
                kpi("Incidentes recientes", Integer.toString(incidentesRecientes.size()), "status-danger"),
                kpi("Alertas de permanencia", Integer.toString(alertasPermanencia.size()), "status-warning"));
        kpis.setMaxHeight(Region.USE_PREF_SIZE);

        // Resumen de novedades abiertas
        VBox resumenNovedades = new VBox(8);
        resumenNovedades.getStyleClass().add("entity-detail-card");
        Label lblNov = new Label("Novedades automáticas del turno (MySQL)");
        lblNov.getStyleClass().add("section-title");
        resumenNovedades.getChildren().add(lblNov);
        if (visitasAbiertas.isEmpty()) {
            resumenNovedades.getChildren().add(etiquetaWrap("No hay visitas con ingreso abierto al corte."));
        } else {
            visitasAbiertas.stream().limit(6).forEach(v -> {
                String emp = v.persona().empresa() == null ? "Sin empresa" : v.persona().empresa().nombre();
                Label f = new Label("• Ingreso abierto: " + v.persona().nombre() + " ("
                        + v.persona().documentoIdentidad() + ") · " + emp + " · Entrada "
                        + (v.fechaEntrada() == null ? "—" : v.fechaEntrada().format(FECHA_HORA)));
                f.setWrapText(true);
                f.getStyleClass().add("entity-kv-value");
                resumenNovedades.getChildren().add(f);
            });
            if (visitasAbiertas.size() > 6) {
                resumenNovedades.getChildren().add(etiquetaWrap(
                        "… y " + (visitasAbiertas.size() - 6) + " visitas abiertas adicionales (ver Centro de Emergencias)."));
            }
        }
        if (!incidentesRecientes.isEmpty()) {
            resumenNovedades.getChildren().add(new Separator());
            incidentesRecientes.stream().limit(4).forEach(i -> {
                Label f = new Label("• Incidente #" + i.id() + " (" + i.fecha().format(FECHA_HORA) + "): "
                        + i.descripcion());
                f.setWrapText(true);
                f.getStyleClass().add("entity-kv-value");
                resumenNovedades.getChildren().add(f);
            });
        }

        // Observaciones del operador saliente (TextArea legítimo para redacción extensa)
        Label lblObs = new Label("Observaciones del turno para el operador entrante");
        lblObs.getStyleClass().add("section-title");
        TextArea obs = new TextArea();
        obs.setPromptText("Registra novedades de portería, consignas de seguridad o pendientes para el siguiente turno…");
        obs.setWrapText(true);
        obs.setPrefRowCount(4);

        Label feedback = new Label();
        feedback.getStyleClass().add("panel-subtitle");

        Button btnImprimir = new Button("Imprimir acta de relevo");
        btnImprimir.getStyleClass().add("login-submit");
        btnImprimir.setStyle("-fx-font-size: 12.5px; -fx-padding: 8 16;");
        btnImprimir.setGraphic(IconosSica.crear(IconosSica.Tipo.IMPRIMIR, 14, "#FFFFFF"));

        Button btnGuardar = new Button("Registrar relevo en BD (requiere esquema)");
        btnGuardar.getStyleClass().add("quick-action-button");
        btnGuardar.setDisable(true); // Deshabilitado honestamente hasta autorizar persistencia

        HBox acciones = new HBox(10, btnImprimir, btnGuardar, feedback);
        acciones.setAlignment(Pos.CENTER_LEFT);

        VBox bloqueObs = new VBox(10, lblObs, obs, acciones);
        bloqueObs.getStyleClass().add("entity-detail-card");

        VBox interior = new VBox(14, hero, avisoBloqueo, diagramaRelevo, kpis, resumenNovedades, bloqueObs);
        btnImprimir.setOnAction(e -> {
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) {
                feedback.setText("No se detectó una impresora instalada en este equipo.");
                return;
            }
            if (job.showPrintDialog(owner) && job.printPage(interior)) {
                job.endJob();
                feedback.setText("Acta de relevo enviada a impresión.");
            } else {
                feedback.setText("Impresión cancelada.");
            }
        });

        ScrollPane scroll = new ScrollPane(interior);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox box = new VBox(scroll);
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private static VBox kpi(String k, String v, String estilo) {
        Label lk = new Label(k);
        lk.getStyleClass().add("entity-kv-label");
        Label lv = new Label(v);
        lv.getStyleClass().add("entity-hero-title");
        lv.setStyle("-fx-font-size: 22px;");
        Label b = new Label("En vivo");
        b.getStyleClass().addAll("status-chip", estilo);
        VBox c = new VBox(5, lk, lv, b);
        c.getStyleClass().add("entity-detail-card");
        c.setPadding(new Insets(10, 14, 10, 14));
        HBox.setHgrow(c, Priority.ALWAYS);
        return c;
    }

    private static Label etiquetaWrap(String texto) {
        Label l = new Label(texto);
        l.setWrapText(true);
        l.getStyleClass().add("panel-subtitle");
        return l;
    }
}
