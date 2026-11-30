package com.zona_acme.presentation.gui;

import com.zona_acme.application.ConsultaVisitanteService;
import com.zona_acme.application.ConsultaVisitanteService.Resultado;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.TitledPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;

/**
 * Portal interactivo de consulta para visitantes.
 * Delega toda validación y consulta a {@link ConsultaVisitanteService} fuera del hilo JavaFX,
 * nunca consulta MySQL directamente ni expone datos de terceros no verificados, y limpia
 * los campos y resultados al regresar a la selección principal.
 */
final class PortalVisitanteView {
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-portal-visitante");
        t.setDaemon(true);
        return t;
    });

    private final ConsultaVisitanteService servicio;
    private final Runnable onRegresar;
    private final Runnable onAbrirQuiosco;
    private final VBox raiz;
    private final TextField campoDocumento;
    private final TextField campoQr;
    private final VBox contenedorQr;
    private final Button botonConsultar;
    private final Button botonToggleQr;
    private final StackPane contenedorResultado;

    PortalVisitanteView(ConsultaVisitanteService servicio, Runnable onRegresar) {
        this(servicio, onRegresar, null);
    }

    PortalVisitanteView(ConsultaVisitanteService servicio, Runnable onRegresar, Runnable onAbrirQuiosco) {
        this.servicio = Objects.requireNonNull(servicio, "ConsultaVisitanteService es obligatorio.");
        this.onRegresar = onRegresar == null ? () -> {} : onRegresar;
        this.onAbrirQuiosco = onAbrirQuiosco;

        this.campoDocumento = new TextField();
        this.campoQr = new TextField();
        this.contenedorQr = new VBox(6);
        this.botonConsultar = new Button("Consultar visita");
        this.botonToggleQr = new Button("Ocultar campo QR");
        this.contenedorResultado = new StackPane();

        this.raiz = construirVista();
    }

    Node nodo() {
        return raiz;
    }

    /** Limpia documento, token QR y resultado visible (obligatorio al abandonar la pantalla). */
    void limpiar() {
        campoDocumento.clear();
        campoQr.clear();
        contenedorResultado.getChildren().setAll(construirEstadoInicial());
        botonConsultar.setDisable(false);
        botonConsultar.setText("Consultar visita");
    }

    /** Ejecuta la consulta fuera del hilo JavaFX usando la instancia persistente del servicio. */
    void ejecutarConsulta() {
        String documento = campoDocumento.getText();
        String tokenQr = campoQr.getText();

        botonConsultar.setDisable(true);
        botonConsultar.setText("Consultando...");
        contenedorResultado.getChildren().setAll(construirTarjetaCarga());

        CompletableFuture.supplyAsync(() -> servicio.consultar(documento, tokenQr), EJECUTOR)
                .whenComplete((resultado, error) -> Platform.runLater(() -> {
                    botonConsultar.setDisable(false);
                    botonConsultar.setText("Consultar visita");
                    if (error != null) {
                        mostrarResultado(null, null);
                    } else {
                        mostrarResultado(resultado, resultado.mensaje());
                    }
                }));
    }

    void mostrarResultado(Resultado resultado, String mensajeServicio) {
        EstadoVisual visual = estadoVisualDe(resultado);
        String textoMensaje = (mensajeServicio == null || mensajeServicio.isBlank())
                ? visual.mensajePorDefecto()
                : mensajeServicio;
        Node tarjeta = construirTarjetaResultado(visual, textoMensaje);
        contenedorResultado.getChildren().setAll(tarjeta);
        AnimacionesSica.aparecerPanel(tarjeta, true);
    }

    TextField campoDocumento() {
        return campoDocumento;
    }

    TextField campoQr() {
        return campoQr;
    }

    private VBox construirVista() {
        VBox pagina = new VBox(18);
        pagina.getStyleClass().addAll("dashboard-root", "envoy-root");
        pagina.setPadding(new Insets(24, 30, 28, 30));
        pagina.setAlignment(Pos.TOP_CENTER);

        // Encabezado minimalista Envoy
        HBox barraSuperior = new HBox(12);
        barraSuperior.setAlignment(Pos.CENTER_LEFT);
        barraSuperior.setMaxWidth(1040);

        Button btnRegresar = new Button("← Regresar");
        btnRegresar.getStyleClass().add("top-ghost-btn");
        btnRegresar.setOnAction(e -> {
            limpiar();
            onRegresar.run();
        });

        Region separador = new Region();
        HBox.setHgrow(separador, Priority.ALWAYS);

        Label insigniaAcceso = new Label("● Consulta pública · Privacidad protegida");
        insigniaAcceso.getStyleClass().addAll("dot-pill", "dot-pill-info");

        barraSuperior.getChildren().addAll(btnRegresar, separador, insigniaAcceso);
        if (onAbrirQuiosco != null) {
            Button btnQuiosco = new Button("Modo Quiosco");
            btnQuiosco.getStyleClass().add("top-ghost-btn");
            btnQuiosco.setOnAction(e -> {
                limpiar();
                onAbrirQuiosco.run();
            });
            barraSuperior.getChildren().add(btnQuiosco);
        }

        // Bienvenida minimalista de autoservicio
        HBox hero = new HBox(18);
        hero.getStyleClass().add("envoy-card");
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.setMaxWidth(1040);

        StackPane escudo = crearEscudoInstitucional();
        VBox textosHero = new VBox(6);
        Label pasosVis = new Label("1. Bienvenida   ·   2. Consulta   ·   3. Verificación   ·   4. Instrucciones");
        pasosVis.getStyleClass().add("role-hero-eyebrow");
        Label titulo = new Label("Bienvenido al Portal de Visitantes");
        titulo.getStyleClass().add("page-header-title");
        Label subtitulo = new Label(
                "Verifica el estado de tu autorización antes de presentarte en portería. "
                        + "Esta consulta es informativa y no registra ingresos automáticamente.");
        subtitulo.getStyleClass().add("page-header-sub");
        subtitulo.setWrapText(true);
        textosHero.getChildren().addAll(pasosVis, titulo, subtitulo);
        HBox.setHgrow(textosHero, Priority.ALWAYS);
        hero.getChildren().addAll(escudo, textosHero);

        // Cuerpo en dos columnas responsivas
        HBox cuerpo = new HBox(18);
        cuerpo.setMaxWidth(1040);
        cuerpo.setAlignment(Pos.TOP_LEFT);

        VBox columnaConsulta = construirColumnaConsulta();
        VBox columnaGuia = construirColumnaGuia();
        HBox.setHgrow(columnaConsulta, Priority.ALWAYS);
        columnaConsulta.setPrefWidth(620);
        columnaGuia.setPrefWidth(380);
        columnaGuia.setMinWidth(320);

        cuerpo.getChildren().addAll(columnaConsulta, columnaGuia);

        VBox contenidoCentrado = new VBox(16, barraSuperior, hero, cuerpo);
        contenidoCentrado.setAlignment(Pos.TOP_CENTER);
        contenidoCentrado.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(contenidoCentrado);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        pagina.getChildren().add(scroll);
        return pagina;
    }

    private VBox construirColumnaConsulta() {
        VBox col = new VBox(16);

        VBox tarjetaFormulario = new VBox(14);
        tarjetaFormulario.getStyleClass().add("data-panel");

        Label lblSeccion = new Label("Verificar estado de visita");
        lblSeccion.getStyleClass().add("section-title");
        Label lblDesc = new Label(
                "Ingresa tu documento de identidad y el código QR entregado por tu anfitrión.");
        lblDesc.getStyleClass().add("panel-subtitle");
        lblDesc.setWrapText(true);

        VBox bloqueDoc = new VBox(6);
        Label lblDoc = new Label("Número de documento / cédula");
        lblDoc.getStyleClass().add("form-label");
        campoDocumento.getStyleClass().add("login-input");
        campoDocumento.setMinHeight(38);
        campoDocumento.setPromptText("Ej. ACM-VIS-002 o 1098401234");
        campoDocumento.setOnAction(e -> ejecutarConsulta());
        bloqueDoc.getChildren().addAll(lblDoc, campoDocumento);

        Label lblQr = new Label("Código QR de la visita (escáner o texto firmado)");
        lblQr.getStyleClass().add("form-label");
        campoQr.getStyleClass().add("login-input");
        campoQr.setMinHeight(38);
        campoQr.setPromptText("Escanea el código QR o pega el token SICA1...");
        campoQr.setOnAction(e -> ejecutarConsulta());
        Label ayudaQr = new Label(
                "Si usas lector físico de códigos QR, enfoca este campo y escanea el pase.");
        ayudaQr.getStyleClass().add("form-hint");
        ayudaQr.setWrapText(true);
        contenedorQr.getChildren().setAll(lblQr, campoQr, ayudaQr);

        botonConsultar.getStyleClass().add("login-submit");
        botonConsultar.setStyle("-fx-font-size: 13px; -fx-padding: 8 18;");
        botonConsultar.setOnAction(e -> ejecutarConsulta());

        botonToggleQr.getStyleClass().add("quick-action-button");
        botonToggleQr.setOnAction(e -> {
            boolean visible = !contenedorQr.isVisible();
            contenedorQr.setVisible(visible);
            contenedorQr.setManaged(visible);
            botonToggleQr.setText(visible ? "Ocultar campo QR" : "Escanear / ingresar QR");
            if (visible) {
                campoQr.requestFocus();
            }
        });

        Button botonLimpiar = new Button("Limpiar");
        botonLimpiar.getStyleClass().add("quick-action-button");
        botonLimpiar.setOnAction(e -> {
            limpiar();
            campoDocumento.requestFocus();
        });

        HBox acciones = new HBox(10, botonConsultar, botonToggleQr, botonLimpiar);
        acciones.setAlignment(Pos.CENTER_LEFT);

        tarjetaFormulario.getChildren().addAll(lblSeccion, lblDesc, bloqueDoc, contenedorQr, acciones);

        contenedorResultado.getChildren().setAll(construirEstadoInicial());
        col.getChildren().addAll(tarjetaFormulario, contenedorResultado);
        return col;
    }

    private VBox construirColumnaGuia() {
        VBox col = new VBox(14);

        VBox tarjetaInstrucciones = new VBox(12);
        tarjetaInstrucciones.getStyleClass().add("data-panel");
        Label tituloGuia = new Label("Instrucciones de llegada");
        tituloGuia.getStyleClass().add("section-title");

        tarjetaInstrucciones.getChildren().addAll(
                tituloGuia,
                crearPaso("1", "Documento físico vigente",
                        "Preséntate en portería con el mismo documento registrado en tu solicitud."),
                crearPaso("2", "Código QR de autorización",
                        "Si tu visita fue aprobada, presenta el código QR enviado por tu anfitrión."),
                crearPaso("3", "Validación por portería",
                        "El guarda verificará tu identidad y registrará tu entrada y salida oficial."));

        VBox contenidoAyuda = new VBox(10);
        contenidoAyuda.setPadding(new Insets(10, 8, 8, 8));
        contenidoAyuda.getChildren().addAll(
                crearPregunta("¿Por qué necesito presentar el código QR?",
                        "Para proteger tu privacidad y evitar que terceros consulten visitas solo con un número de documento."),
                crearPregunta("¿Qué hago si no tengo código QR?",
                        "Acércate directamente a portería con tu documento físico o solicita a tu empresa anfitriona el envío de la autorización."),
                crearPregunta("¿Esta pantalla registra mi entrada?",
                        "No. Solo informa el estado de la visita. El registro de ingreso corresponde exclusivamente a portería."));

        TitledPane panelAyuda = new TitledPane("Ayuda para visitantes", contenidoAyuda);
        panelAyuda.setExpanded(true);

        col.getChildren().addAll(tarjetaInstrucciones, panelAyuda);
        return col;
    }

    private HBox crearPaso(String numero, String titulo, String detalle) {
        Label num = new Label(numero);
        num.getStyleClass().addAll("timeline-dot", "timeline-dot-exit");

        VBox texto = new VBox(2);
        Label t = new Label(titulo);
        t.getStyleClass().add("form-label");
        Label d = new Label(detalle);
        d.getStyleClass().add("panel-subtitle");
        d.setWrapText(true);
        texto.getChildren().addAll(t, d);
        HBox.setHgrow(texto, Priority.ALWAYS);

        HBox fila = new HBox(10, num, texto);
        fila.setAlignment(Pos.TOP_LEFT);
        return fila;
    }

    private VBox crearPregunta(String pregunta, String respuesta) {
        Label p = new Label(pregunta);
        p.getStyleClass().add("form-label");
        p.setWrapText(true);
        Label r = new Label(respuesta);
        r.getStyleClass().add("panel-subtitle");
        r.setWrapText(true);
        return new VBox(3, p, r);
    }

    private VBox construirEstadoInicial() {
        VBox box = new VBox(6);
        box.getStyleClass().add("data-panel");
        Label titulo = new Label("Listo para consultar");
        titulo.getStyleClass().add("section-title");
        Label detalle = new Label(
                "Introduce tu documento y código QR para conocer si tu visita está aprobada, "
                        + "programada, pendiente, finalizada o requiere atención en portería.");
        detalle.getStyleClass().add("panel-subtitle");
        detalle.setWrapText(true);
        box.getChildren().addAll(titulo, detalle);
        return box;
    }

    private VBox construirTarjetaCarga() {
        VBox box = new VBox(6);
        box.getStyleClass().add("data-panel");
        Label titulo = new Label("Verificando autorización...");
        titulo.getStyleClass().add("section-title");
        Label detalle = new Label("Validando firma del código QR y consultando el estado vigente.");
        detalle.getStyleClass().add("panel-subtitle");
        box.getChildren().addAll(titulo, detalle);
        return box;
    }

    private VBox construirTarjetaResultado(EstadoVisual visual, String mensajeServicio) {
        VBox tarjeta = new VBox(10);
        tarjeta.getStyleClass().add("data-panel");

        HBox cabecera = new HBox(10);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        Label icono = new Label(visual.icono());
        icono.getStyleClass().addAll("timeline-dot", dotClass(visual.claseInsignia()));

        Label titulo = new Label(visual.titulo());
        titulo.getStyleClass().add("section-title");

        Region esp = new Region();
        HBox.setHgrow(esp, Priority.ALWAYS);

        Label insignia = new Label(visual.insignia());
        insignia.getStyleClass().addAll("status-chip", visual.claseInsignia());

        cabecera.getChildren().addAll(icono, titulo, esp, insignia);

        Label mensaje = new Label(mensajeServicio);
        mensaje.setWrapText(true);
        mensaje.getStyleClass().add("help-copy");
        mensaje.setStyle("-fx-font-size: 14px; -fx-font-weight: bold;");

        Label orientacion = new Label(visual.orientacion());
        orientacion.getStyleClass().add("panel-subtitle");
        orientacion.setWrapText(true);

        tarjeta.getChildren().addAll(cabecera, mensaje, orientacion);
        return tarjeta;
    }

    private static String dotClass(String claseInsignia) {
        return switch (claseInsignia) {
            case "status-success" -> "timeline-dot-entry";
            case "status-danger" -> "timeline-dot-incident";
            case "status-warning" -> "timeline-dot-auto";
            default -> "timeline-dot-exit";
        };
    }

    private static StackPane crearEscudoInstitucional() {
        SVGPath escudo = new SVGPath();
        escudo.setContent("M12 2L4 5v6c0 5.55 3.84 10.74 8 12 4.16-1.26 8-6.45 8-12V5l-8-3z");
        escudo.setStyle("-fx-fill: #2563EB; -fx-scale-x: 1.45; -fx-scale-y: 1.45;");
        StackPane contenedor = new StackPane(escudo);
        contenedor.setMinSize(48, 48);
        contenedor.setPrefSize(48, 48);
        contenedor.setMaxSize(48, 48);
        contenedor.setStyle("-fx-background-color: rgba(37, 99, 235, 0.14); -fx-background-radius: 12;");
        return contenedor;
    }

    /**
     * Mapeo puro y verificable de cada {@link Resultado} (o {@code null} ante error de conexión)
     * a su presentación accesible (icono + título + insignia + orientación).
     */
    static EstadoVisual estadoVisualDe(Resultado resultado) {
        if (resultado == null) {
            return new EstadoVisual(
                    "Servicio temporalmente no disponible",
                    "Sin conexión",
                    "!",
                    "status-danger",
                    "No fue posible consultar el estado en este momento. Preséntate en portería con tu documento.",
                    "El sistema de verificación no respondió. El personal de portería te asistirá.");
        }
        return switch (resultado) {
            case APROBADA -> new EstadoVisual(
                    "Visita aprobada",
                    "Aprobada",
                    "✓",
                    "status-success",
                    resultado.mensaje(),
                    "Presenta tu documento físico y el código QR en portería para registrar tu entrada.");
            case PROGRAMADA -> new EstadoVisual(
                    "Visita programada",
                    "Programada",
                    "◷",
                    "status-info",
                    resultado.mensaje(),
                    "Preséntate en el horario acordado con tu anfitrión para la verificación en portería.");
            case PENDIENTE -> new EstadoVisual(
                    "Solicitud pendiente de aprobación",
                    "Pendiente",
                    "…",
                    "status-warning",
                    resultado.mensaje(),
                    "Tu anfitrión debe aprobar la solicitud antes de habilitar el ingreso.");
            case INGRESO_REGISTRADO -> new EstadoVisual(
                    "Ingreso ya registrado",
                    "Dentro",
                    "●",
                    "status-info",
                    resultado.mensaje(),
                    "Al finalizar tu visita, recuerda registrar la salida en portería.");
            case FINALIZADA -> new EstadoVisual(
                    "Visita finalizada",
                    "Finalizada",
                    "■",
                    "status-neutral",
                    resultado.mensaje(),
                    "Si requieres un nuevo ingreso, solicita una nueva autorización a tu anfitrión.");
            case RECHAZADA -> new EstadoVisual(
                    "Solicitud rechazada",
                    "Rechazada",
                    "✕",
                    "status-danger",
                    resultado.mensaje(),
                    "Comunícate con tu empresa anfitriona para confirmar los detalles.");
            case ACCESO_RESTRINGIDO -> new EstadoVisual(
                    "Acceso restringido",
                    "Restringido",
                    "⊘",
                    "status-danger",
                    resultado.mensaje(),
                    "Acércate a portería para recibir orientación del personal de seguridad.");
            case FUERA_DE_VIGENCIA -> new EstadoVisual(
                    "Autorización fuera de vigencia",
                    "Expirada",
                    "⌛",
                    "status-warning",
                    resultado.mensaje(),
                    "Solicita a tu anfitrión una nueva autorización vigente.");
            case VERIFICACION_REQUERIDA -> new EstadoVisual(
                    "Verificación adicional requerida",
                    "Requiere QR",
                    "◈",
                    "status-info",
                    resultado.mensaje(),
                    "Por seguridad y privacidad, introduce el código QR entregado por tu anfitrión.");
            case DOCUMENTO_INVALIDO -> new EstadoVisual(
                    "Documento no válido",
                    "Revisar dato",
                    "!",
                    "status-warning",
                    resultado.mensaje(),
                    "Ingresa únicamente letras, números o guiones (entre 1 y 20 caracteres).");
            case INTENTOS_AGOTADOS -> new EstadoVisual(
                    "Límite temporal de consultas",
                    "Espera 1 min",
                    "◷",
                    "status-warning",
                    resultado.mensaje(),
                    "Esta medida protege el servicio contra consultas masivas.");
            case NO_DISPONIBLE -> new EstadoVisual(
                    "No se pudo verificar la visita",
                    "No verificable",
                    "?",
                    "status-neutral",
                    resultado.mensaje(),
                    "Revisa el documento y el código QR, o acércate a portería con tu documento físico.");
        };
    }

    record EstadoVisual(
            String titulo,
            String insignia,
            String icono,
            String claseInsignia,
            String mensajePorDefecto,
            String orientacion) {}
}
