package com.zona_acme.presentation.gui;

import com.zona_acme.application.ConsultaVisitanteService;
import com.zona_acme.application.ConsultaVisitanteService.Resultado;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Terminal de autoservicio en Modo Quiosco para visitantes.
 * Interfaz de alto contraste, tipografía amplia y botones táctiles/teclado, totalmente aislada
 * de paneles protegidos. Limpia documento, token y resultados automáticamente tras 60 s de
 * inactividad o al finalizar la consulta.
 */
final class ModoQuioscoVisitanteView {
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-quiosco-visitante");
        t.setDaemon(true);
        return t;
    });

    private final ConsultaVisitanteService servicio;
    private final Runnable onSalirQuiosco;
    private final StackPane contenedorPantallas = new StackPane();
    private final PauseTransition temporizadorPrivacidad = new PauseTransition(Duration.seconds(60));
    private final TextField campoDoc = new TextField();
    private final TextField campoQr = new TextField();
    private final StackPane slotResultado = new StackPane();
    private final Button btnConsultar = new Button("Consultar estado de visita");
    private final VBox pantallaBienvenida;
    private final VBox pantallaConsulta;
    private final VBox pantallaAyuda;
    private final VBox raiz;
    private long generacionConsulta;

    ModoQuioscoVisitanteView(ConsultaVisitanteService servicio, Runnable onSalirQuiosco) {
        this.servicio = Objects.requireNonNull(servicio);
        this.onSalirQuiosco = onSalirQuiosco == null ? () -> {} : onSalirQuiosco;

        this.temporizadorPrivacidad.setOnFinished(e -> limpiarYVolverBienvenida());
        this.pantallaBienvenida = construirBienvenida();
        this.pantallaConsulta = construirConsulta();
        this.pantallaAyuda = construirAyuda();
        this.raiz = construirShell();
        raiz.sceneProperty().addListener((obs, anterior, actual) -> {
            if (anterior != null && actual == null) {
                limpiarYVolverBienvenida();
            }
        });
        mostrarBienvenida();
    }

    Node nodo() {
        return raiz;
    }

    void limpiarYVolverBienvenida() {
        generacionConsulta++;
        temporizadorPrivacidad.stop();
        campoDoc.clear();
        campoQr.clear();
        slotResultado.getChildren().clear();
        btnConsultar.setDisable(false);
        btnConsultar.setText("Consultar estado de visita");
        mostrarBienvenida();
    }

    void mostrarPantallaConsulta(boolean enfocarQr) {
        contenedorPantallas.getChildren().setAll(pantallaConsulta);
        reiniciarTemporizador();
        Platform.runLater(() -> {
            if (enfocarQr) {
                campoQr.requestFocus();
            } else {
                campoDoc.requestFocus();
            }
        });
    }

    void mostrarResultadoDirecto(String doc, String token, Resultado resultado) {
        campoDoc.setText(doc == null ? "" : doc);
        campoQr.setText(token == null ? "" : token);
        mostrarPantallaConsulta(false);
        renderizarResultado(resultado);
    }

    private void mostrarBienvenida() {
        contenedorPantallas.getChildren().setAll(pantallaBienvenida);
    }

    private void reiniciarTemporizador() {
        temporizadorPrivacidad.playFromStart();
    }

    private VBox construirShell() {
        HBox barra = new HBox(12);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("topbar");

        Node escudo = IconosSica.crearInsignia(
                IconosSica.Tipo.SEGURIDAD, 40, "rgba(59, 130, 246, 0.25)", "#FFFFFF");
        Label marca = new Label("Zona Acme · Terminal de Visitantes");
        marca.getStyleClass().add("brand-name");
        Label sub = new Label("Autoservicio de consulta informativa · Privacidad protegida");
        sub.getStyleClass().add("brand-subtitle");
        VBox tx = new VBox(1, marca, sub);
        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);

        Button btnSalir = new Button("Salir del quiosco");
        btnSalir.getStyleClass().add("button-quiet");
        btnSalir.setOnAction(e -> {
            limpiarYVolverBienvenida();
            onSalirQuiosco.run();
        });
        barra.getChildren().addAll(escudo, tx, esp, btnSalir);

        VBox.setVgrow(contenedorPantallas, Priority.ALWAYS);
        contenedorPantallas.setPadding(new Insets(28, 36, 28, 36));
        VBox box = new VBox(barra, contenedorPantallas);
        box.getStyleClass().add("dashboard-root");
        box.setOnMousePressed(e -> {
            if (!contenedorPantallas.getChildren().contains(pantallaBienvenida)) {
                reiniciarTemporizador();
            }
        });
        return box;
    }

    private VBox construirBienvenida() {
        Node escudo = IconosSica.crearInsignia(
                IconosSica.Tipo.VISITANTE, 72, "rgba(37, 99, 235, 0.14)", "#2563EB");
        Label hola = new Label("Bienvenido a Zona Acme");
        hola.setStyle("-fx-font-size: 32px; -fx-font-weight: bold;");
        hola.getStyleClass().add("entity-hero-title");
        Label desc = new Label(
                "Consulta el estado de tu visita antes de acercarte a portería. "
                        + "Esta terminal no registra ingresos automáticamente ni muestra datos de otras personas.");
        desc.setStyle("-fx-font-size: 16px;");
        desc.getStyleClass().add("panel-subtitle");
        desc.setWrapText(true);
        desc.setMaxWidth(680);
        desc.setAlignment(Pos.CENTER);
        desc.setTextAlignment(javafx.scene.text.TextAlignment.CENTER);

        Button btnConsultarVisita = crearBotonQuiosco(
                "Consultar visita",
                "Revisa si tu visita ya fue aprobada",
                IconosSica.Tipo.EXPEDIENTE,
                true,
                () -> mostrarPantallaConsulta(false));
        Button btnEscanear = crearBotonQuiosco(
                "Escanear código",
                "Usa el lector QR de tu invitación",
                IconosSica.Tipo.QR,
                false,
                () -> mostrarPantallaConsulta(true));
        Button btnVerificar = crearBotonQuiosco(
                "Verificar identidad",
                "Documento físico y código de autorización",
                IconosSica.Tipo.SEGURIDAD,
                false,
                () -> mostrarPantallaConsulta(false));
        Button btnAyuda = crearBotonQuiosco(
                "Consultar instrucciones",
                "Qué necesitas antes de pasar a portería",
                IconosSica.Tipo.AYUDA,
                false,
                () -> {
                    contenedorPantallas.getChildren().setAll(pantallaAyuda);
                    reiniciarTemporizador();
                });

        javafx.scene.layout.FlowPane botones = new javafx.scene.layout.FlowPane(16, 16,
                btnConsultarVisita, btnEscanear, btnVerificar, btnAyuda);
        botones.setAlignment(Pos.CENTER);

        VBox box = new VBox(22, escudo, hola, desc, botones);
        box.setAlignment(Pos.CENTER);
        box.setMaxWidth(980);
        return box;
    }

    private Button crearBotonQuiosco(
            String titulo, String subtitulo, IconosSica.Tipo icono, boolean primario, Runnable accion) {
        Node ic = IconosSica.crear(icono, 26, primario ? "#FFFFFF" : "#2563EB");
        Label t = new Label(titulo);
        t.setStyle("-fx-font-size: 17px; -fx-font-weight: bold;" + (primario ? " -fx-text-fill: white;" : ""));
        Label s = new Label(subtitulo);
        s.setStyle("-fx-font-size: 13px;" + (primario ? " -fx-text-fill: #DBEAFE;" : ""));
        s.setWrapText(true);
        VBox contenido = new VBox(6, ic, t, s);
        contenido.setAlignment(Pos.CENTER);

        Button btn = new Button();
        btn.setGraphic(contenido);
        btn.setPrefSize(280, 145);
        btn.getStyleClass().add(primario ? "login-submit" : "entity-detail-card");
        btn.setOnAction(e -> accion.run());
        return btn;
    }

    private VBox construirConsulta() {
        Label titulo = new Label("Consulta tu autorización de visita");
        titulo.setStyle("-fx-font-size: 26px; -fx-font-weight: bold;");
        titulo.getStyleClass().add("entity-hero-title");
        Label sub = new Label(
                "Por privacidad, introduce tu número de documento y el código QR entregado por tu anfitrión.");
        sub.setStyle("-fx-font-size: 15px;");
        sub.getStyleClass().add("panel-subtitle");
        sub.setWrapText(true);

        Label lDoc = new Label("Número de documento / cédula");
        lDoc.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        campoDoc.getStyleClass().add("login-input");
        campoDoc.setPrefHeight(50);
        campoDoc.setStyle("-fx-font-size: 16px;");
        campoDoc.setPromptText("Ej. ACM-VIS-002");
        campoDoc.setOnAction(e -> ejecutarConsulta());

        Label lQr = new Label("Código QR de tu invitación");
        lQr.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");
        campoQr.getStyleClass().add("login-input");
        campoQr.setPrefHeight(50);
        campoQr.setStyle("-fx-font-size: 16px;");
        campoQr.setPromptText("Escanea el pase o pega el código enviado por tu anfitrión");
        campoQr.setOnAction(e -> ejecutarConsulta());

        btnConsultar.getStyleClass().add("login-submit");
        btnConsultar.setPrefHeight(52);
        btnConsultar.setStyle("-fx-font-size: 16px; -fx-padding: 0 26;");
        btnConsultar.setOnAction(e -> ejecutarConsulta());

        Button btnFinalizar = new Button("Finalizar y limpiar");
        btnFinalizar.getStyleClass().add("quick-action-button");
        btnFinalizar.setPrefHeight(52);
        btnFinalizar.setStyle("-fx-font-size: 15px; -fx-padding: 0 20;");
        btnFinalizar.setOnAction(e -> limpiarYVolverBienvenida());

        HBox acciones = new HBox(14, btnConsultar, btnFinalizar);
        acciones.setAlignment(Pos.CENTER_LEFT);

        VBox tarjeta = new VBox(14, titulo, sub, new VBox(5, lDoc, campoDoc), new VBox(5, lQr, campoQr), acciones);
        tarjeta.getStyleClass().add("entity-detail-card");
        tarjeta.setPadding(new Insets(24, 28, 24, 28));
        tarjeta.setMaxWidth(820);

        slotResultado.setMaxWidth(820);
        VBox box = new VBox(18, tarjeta, slotResultado);
        box.setAlignment(Pos.TOP_CENTER);
        return box;
    }

    private VBox construirAyuda() {
        Label titulo = new Label("Instrucciones para visitantes");
        titulo.setStyle("-fx-font-size: 26px; -fx-font-weight: bold;");
        titulo.getStyleClass().add("entity-hero-title");
        VBox pasos = new VBox(12,
                pasoQuiosco("1", "Ten listo tu documento de identidad original."),
                pasoQuiosco("2", "Presenta el código QR enviado por tu anfitrión al validar en esta terminal o en portería."),
                pasoQuiosco("3", "El ingreso oficial siempre lo verifica y registra el personal de portería."),
                pasoQuiosco("4", "Esta terminal borra automáticamente tu consulta tras 60 segundos de inactividad."));

        Button volver = new Button("← Volver a bienvenida");
        volver.getStyleClass().add("login-submit");
        volver.setPrefHeight(48);
        volver.setStyle("-fx-font-size: 15px; -fx-padding: 0 24;");
        volver.setOnAction(e -> limpiarYVolverBienvenida());

        VBox tarjeta = new VBox(18, titulo, pasos, volver);
        tarjeta.getStyleClass().add("entity-detail-card");
        tarjeta.setPadding(new Insets(26, 30, 26, 30));
        tarjeta.setMaxWidth(760);
        VBox cont = new VBox(tarjeta);
        cont.setAlignment(Pos.CENTER);
        return cont;
    }

    private HBox pasoQuiosco(String n, String texto) {
        Label num = new Label(n);
        num.getStyleClass().addAll("timeline-dot", "timeline-dot-exit");
        Label t = new Label(texto);
        t.setStyle("-fx-font-size: 15px;");
        t.setWrapText(true);
        HBox row = new HBox(12, num, t);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private void ejecutarConsulta() {
        if (btnConsultar.isDisabled()) {
            return;
        }
        long turno = ++generacionConsulta;
        reiniciarTemporizador();
        String doc = campoDoc.getText();
        String qr = campoQr.getText();
        btnConsultar.setDisable(true);
        btnConsultar.setText("Consultando…");

        CompletableFuture.supplyAsync(() -> servicio.consultar(doc, qr), EJECUTOR)
                .whenComplete((resultado, error) -> Platform.runLater(() -> {
                    if (turno != generacionConsulta) {
                        return;
                    }
                    btnConsultar.setDisable(false);
                    btnConsultar.setText("Consultar estado de visita");
                    renderizarResultado(error != null ? null : resultado);
                }));
    }

    private void renderizarResultado(Resultado resultado) {
        PortalVisitanteView.EstadoVisual visual = PortalVisitanteView.estadoVisualDe(resultado);
        Label tit = new Label(visual.titulo());
        tit.setStyle("-fx-font-size: 20px; -fx-font-weight: bold;");
        tit.getStyleClass().add("entity-hero-title");
        Label chip = new Label(visual.insignia());
        chip.getStyleClass().addAll("status-chip", visual.claseInsignia());
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        HBox top = new HBox(10, tit, sp, chip);
        top.setAlignment(Pos.CENTER_LEFT);

        Label msg = new Label(visual.mensajePorDefecto());
        msg.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
        msg.setWrapText(true);
        Label orient = new Label(visual.orientacion());
        orient.setStyle("-fx-font-size: 14px;");
        orient.getStyleClass().add("panel-subtitle");
        orient.setWrapText(true);

        VBox card = new VBox(10, top, msg, orient);
        card.getStyleClass().add("entity-detail-card");
        card.setPadding(new Insets(20, 24, 20, 24));
        slotResultado.getChildren().setAll(card);
    }
}
