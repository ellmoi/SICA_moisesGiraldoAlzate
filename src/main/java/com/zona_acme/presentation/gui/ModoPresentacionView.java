package com.zona_acme.presentation.gui;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Panel de Modo Presentación (exclusivo de entorno local de demostración).
 * Facilita el recorrido guiado durante una sustentación sin omitir jamás la autenticación BCrypt
 * ni los permisos efectivos en MySQL, e incluye controles preparados para un simulador controlado
 * en segundo plano cuando el backend lo exponga.
 */
final class ModoPresentacionView {

    /** Contrato opcional para conectar un simulador controlado de actividad sintética desde backend. */
    interface ControlSimuladorDemo {
        boolean disponible();

        boolean enEjecucion();

        String estadoDescripcion();

        void iniciar();

        void pausar();

        void detener();
    }

    record AccionesPresentacion(
            Runnable abrirMonitoreo,
            Runnable abrirEmergencias,
            Runnable abrirCalendario,
            Runnable abrirEdificios,
            Runnable alternarPantallaCompleta,
            Runnable cerrarSesion,
            Consumer<String> verificarDocumento) {}

    private record EscenarioDemo(String documento, String titulo, String detalle, String categoria) {}

    private static final List<EscenarioDemo> ESCENARIOS = List.of(
            new EscenarioDemo("ACM-VIS-002", "Visita aprobada con QR",
                    "Permite emitir código QR firmado, verificar acceso y consultar el Portal de Visitantes.", "status-info"),
            new EscenarioDemo("ACM-HIST-004", "Bloqueo por restricción",
                    "Persona con prohibición de ingreso: comprueba el rechazo automático en portería.", "status-danger"),
            new EscenarioDemo("ACM-6M-I032", "Expediente con historial e incidente",
                    "Invitado con 6 visitas históricas, retrato sintético e incidente registrado.", "status-warning"),
            new EscenarioDemo("ACM-6M-T101", "Trabajadora dentro con carné",
                    "Trabajadora activa con ingreso abierto y carné empresarial imprimible.", "status-success"),
            new EscenarioDemo("ACM-VIS-001", "Solicitud pendiente ordinaria",
                    "Invitado no anunciado esperando aprobación o rechazo en la bandeja del anfitrión.", "status-warning"),
            new EscenarioDemo("ACM-TRAB-002", "Pase temporal por olvido",
                    "Trabajadora pendiente de aprobación por olvido de carné empresarial.", "status-warning"));

    private ModoPresentacionView() {}

    static VBox construir(
            Set<String> permisos,
            AccionesPresentacion acciones,
            ControlSimuladorDemo simuladorOpcional) {
        // 1. Encabezado del modo presentación
        HBox hero = new HBox(14);
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.getStyleClass().add("expediente-header");

        Node icono = IconosSica.crearInsignia(
                IconosSica.Tipo.SEGURIDAD, 44, "rgba(217, 119, 6, 0.16)", "#D97706");
        Label titulo = new Label("Modo Presentación · Guía de Sustentación Local");
        titulo.getStyleClass().add("entity-hero-title");
        Label sub = new Label(
                "Accesos rápidos a los módulos ejecutivos y documentos ficticios de demostración. "
                        + "Todas las acciones respetan los permisos reales de la cuenta autenticada.");
        sub.getStyleClass().add("panel-subtitle");
        sub.setWrapText(true);
        VBox textosHero = new VBox(4, titulo, sub, AccesoRapidoDemo.crearBadgeModoDemo());
        HBox.setHgrow(textosHero, Priority.ALWAYS);

        Button btnFull = new Button("Pantalla completa (F11)");
        btnFull.getStyleClass().add("login-submit");
        btnFull.setStyle("-fx-font-size: 12px; -fx-padding: 8 14;");
        btnFull.setOnAction(e -> {
            if (acciones.alternarPantallaCompleta() != null) acciones.alternarPantallaCompleta().run();
        });

        Button btnSalir = new Button("Cerrar sesión");
        btnSalir.getStyleClass().addAll("quick-action-button", "action-reject");
        btnSalir.setOnAction(e -> {
            if (acciones.cerrarSesion() != null) acciones.cerrarSesion().run();
        });

        hero.getChildren().addAll(icono, textosHero, btnFull, btnSalir);

        // 2. Apertura rápida de paneles autorizados
        FlowPane paneles = new FlowPane(10, 10);
        if (permisos.contains("consultar_visita") && acciones.abrirMonitoreo() != null) {
            paneles.getChildren().add(crearBotonPanel(
                    "Centro de Monitoreo", IconosSica.Tipo.SEGURIDAD, acciones.abrirMonitoreo()));
        }
        if (permisos.contains("consultar_visita") && acciones.abrirEmergencias() != null) {
            paneles.getChildren().add(crearBotonPanel(
                    "Centro de Emergencias", IconosSica.Tipo.INCIDENTE, acciones.abrirEmergencias()));
        }
        if (permisos.contains("consultar_visita") && acciones.abrirCalendario() != null) {
            paneles.getChildren().add(crearBotonPanel(
                    "Calendario de Visitas", IconosSica.Tipo.RELOJ, acciones.abrirCalendario()));
        }
        if (permisos.contains("consultar_empresa") && acciones.abrirEdificios() != null) {
            paneles.getChildren().add(crearBotonPanel(
                    "Mapa de Edificios", IconosSica.Tipo.EMPRESA, acciones.abrirEdificios()));
        }
        VBox bloquePaneles = new VBox(10,
                tituloSeccion("Paneles ejecutivos autorizados"),
                paneles.getChildren().isEmpty()
                        ? nota("Tu cuenta actual no tiene paneles ejecutivos adicionales habilitados.")
                        : paneles);
        bloquePaneles.getStyleClass().add("entity-detail-card");

        // 3. Escenarios preparados y documentos ficticios
        Label feedbackCopia = new Label();
        feedbackCopia.getStyleClass().add("queue-feedback");
        VBox listaEscenarios = new VBox(8);
        for (EscenarioDemo esc : ESCENARIOS) {
            Label docChip = new Label(esc.documento());
            docChip.getStyleClass().addAll("status-chip", esc.categoria());
            docChip.setMinWidth(116);
            docChip.setAlignment(Pos.CENTER);

            Label t = new Label(esc.titulo());
            t.getStyleClass().add("table-person-name");
            Label d = new Label(esc.detalle());
            d.getStyleClass().add("table-person-sub");
            d.setWrapText(true);
            VBox info = new VBox(2, t, d);
            HBox.setHgrow(info, Priority.ALWAYS);

            Button btnCopiar = new Button("Copiar doc.");
            btnCopiar.getStyleClass().add("quick-action-button");
            btnCopiar.setOnAction(e -> {
                ClipboardContent cc = new ClipboardContent();
                cc.putString(esc.documento());
                Clipboard.getSystemClipboard().setContent(cc);
                feedbackCopia.setText("Documento " + esc.documento() + " copiado al portapapeles.");
            });

            HBox fila = new HBox(12, docChip, info, btnCopiar);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("timeline-item");

            if (permisos.contains("consultar_persona") && acciones.verificarDocumento() != null) {
                Button btnAbrir = new Button("Verificar");
                btnAbrir.getStyleClass().add("quick-action-button");
                btnAbrir.setOnAction(e -> acciones.verificarDocumento().accept(esc.documento()));
                fila.getChildren().add(btnAbrir);
            }
            listaEscenarios.getChildren().add(fila);
        }
        VBox bloqueEscenarios = new VBox(10,
                tituloSeccion("Escenarios y documentos ficticios listos para demostrar"),
                feedbackCopia,
                listaEscenarios);
        bloqueEscenarios.getStyleClass().add("entity-detail-card");

        // 4. Control de actividad sintética en vivo (honesto: solo activo si el backend expone simulador)
        VBox bloqueSimulador = construirPanelSimulador(simuladorOpcional);

        // 5. Guía de sesiones simultáneas
        VBox bloqueSesiones = AccesoRapidoDemo.crearTarjetaSesionesSimultaneas();

        VBox contenido = new VBox(14, hero, bloquePaneles, bloqueEscenarios, bloqueSimulador, bloqueSesiones);
        contenido.setPadding(new Insets(2, 2, 16, 2));

        ScrollPane scroll = new ScrollPane(contenido);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox raiz = new VBox(scroll);
        VBox.setVgrow(raiz, Priority.ALWAYS);
        return raiz;
    }

    private static VBox construirPanelSimulador(ControlSimuladorDemo sim) {
        boolean disponible = sim != null && sim.disponible();
        Label titulo = tituloSeccion("Actividad sintética en vivo (Demostración)");
        Label estado = new Label(disponible
                ? "Actividad sintética · " + sim.estadoDescripcion()
                : "Sin simulador automático activo en backend. Todas las métricas y eventos se consultan en vivo desde MySQL real.");
        estado.setWrapText(true);
        estado.getStyleClass().add("panel-subtitle");

        Button btnIniciar = new Button("Iniciar actividad sintética");
        Button btnPausar = new Button("Pausar");
        Button btnDetener = new Button("Detener");
        btnIniciar.getStyleClass().add("login-submit");
        btnIniciar.setStyle("-fx-font-size: 12px; -fx-padding: 7 14;");
        btnPausar.getStyleClass().add("quick-action-button");
        btnDetener.getStyleClass().addAll("quick-action-button", "action-reject");

        btnIniciar.setDisable(!disponible);
        btnPausar.setDisable(!disponible);
        btnDetener.setDisable(!disponible);

        if (disponible) {
            btnIniciar.setOnAction(e -> {
                sim.iniciar();
                estado.setText("Actividad sintética en ejecución · " + sim.estadoDescripcion());
            });
            btnPausar.setOnAction(e -> {
                sim.pausar();
                estado.setText("Actividad sintética pausada · " + sim.estadoDescripcion());
            });
            btnDetener.setOnAction(e -> {
                sim.detener();
                estado.setText("Actividad sintética detenida · " + sim.estadoDescripcion());
            });
        }

        HBox controles = new HBox(10, btnIniciar, btnPausar, btnDetener);
        controles.setAlignment(Pos.CENTER_LEFT);
        VBox box = new VBox(10, titulo, estado, controles);
        box.getStyleClass().add("entity-detail-card");
        return box;
    }

    private static Button crearBotonPanel(String texto, IconosSica.Tipo icono, Runnable accion) {
        Button b = new Button(texto);
        b.getStyleClass().add("quick-action-button");
        b.setGraphic(IconosSica.crear(icono, 15, "#2563EB"));
        b.setOnAction(e -> accion.run());
        return b;
    }

    private static Label tituloSeccion(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("section-title");
        return l;
    }

    private static Label nota(String texto) {
        Label l = new Label(texto);
        l.getStyleClass().add("panel-subtitle");
        l.setWrapText(true);
        return l;
    }
}
