package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.IdentificacionAccesoService;
import com.zona_acme.application.IdentificacionAccesoService.MetodoIdentificacion;
import com.zona_acme.application.IdentificacionAccesoService.ResultadoIdentificacion;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

/**
 * Centro unificado de identificacion de porteria (facial asistida 1:1, carne empresarial,
 * codigo QR firmado y busqueda manual por documento), ficha de persona identificada y
 * visualizadores de carne digital y credencial QR.
 */
final class CentroIdentificacionView {
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    interface AccionesCentro {
        void abrirHistorial(Persona persona);

        void solicitarInvitadoNoAnunciado();

        void solicitarPaseTemporal(Persona trabajador);

        void notificarInfo(String mensaje);

        void notificarCritica(String mensaje);

        void reportarActividad(String descripcion);
    }

    private CentroIdentificacionView() {}

    static ScrollPane construirCentro(
            Stage owner,
            Usuario actor,
            Set<String> permisos,
            ServiciosSica servicios,
            ServicioCamaraSica servicioCamara,
            Supplier<ConfiguracionVisual> configActual,
            AccionesCentro acciones) {
        ServicioCamaraSica.EstadoCamara estadoCamara = servicioCamara.diagnosticar();

        VBox contenedorPrincipal = new VBox(16);
        contenedorPrincipal.getStyleClass().add("module-overview");

        StackPane areaEntrada = new StackPane();
        areaEntrada.getStyleClass().add("id-method-panel");
        StackPane areaResultado = new StackPane();

        Label bannerError = new Label();
        bannerError.setWrapText(true);
        bannerError.getStyleClass().add("form-error-banner");
        bannerError.visibleProperty().bind(bannerError.textProperty().isNotEmpty());
        bannerError.managedProperty().bind(bannerError.visibleProperty());

        ProgressIndicator spinner = new ProgressIndicator();
        spinner.setMaxSize(22, 22);
        Label textoCarga = new Label("Validando identidad y autorización en MySQL…");
        textoCarga.getStyleClass().add("help-copy");
        HBox barraCarga = new HBox(10, spinner, textoCarga);
        barraCarga.setAlignment(Pos.CENTER_LEFT);
        barraCarga.setVisible(false);
        barraCarga.managedProperty().bind(barraCarga.visibleProperty());

        // Metodos seleccionables
        VBox tarjetaFacial = crearTarjetaMetodo(
                "◐", "Identificación facial (1:1)",
                "Verificación visual asistida con consentimiento explícito.",
                estadoCamara.camaraDisponible() ? "✓ Cámara lista" : "◐ Asistida · Sin cámara nativa",
                estadoCamara.camaraDisponible() ? "status-success" : "status-warning");
        VBox tarjetaCarne = crearTarjetaMetodo(
                "▣", "Escaneo de carné",
                "Lector de código de barras/QR tipo teclado o ingreso manual.",
                "✓ Disponible · Teclado / Manual",
                "status-info");
        VBox tarjetaQr = crearTarjetaMetodo(
                "⊞", "Escaneo de código QR",
                "Credencial QR firmada (HMAC-SHA256) de visita autorizada.",
                "✓ Disponible · Teclado / Manual",
                "status-info");
        VBox tarjetaDocumento = crearTarjetaMetodo(
                "⌕", "Búsqueda por documento",
                "Alternativa permanente mediante documento de identidad.",
                "✓ Disponible · Permanente",
                "status-success");

        List<VBox> tarjetas = List.of(tarjetaFacial, tarjetaCarne, tarjetaQr, tarjetaDocumento);
        HBox filaTarjetas = new HBox(12, tarjetaFacial, tarjetaCarne, tarjetaQr, tarjetaDocumento);
        for (VBox t : tarjetas) {
            HBox.setHgrow(t, Priority.ALWAYS);
            t.setPrefWidth(230);
        }

        Runnable limpiarErrorYResultado = () -> {
            bannerError.setText("");
            areaResultado.getChildren().clear();
        };

        Consumer<Supplier<ResultadoIdentificacion>> ejecutarIdentificacion = proveedor -> {
            bannerError.setText("");
            barraCarga.setVisible(true);
            acciones.reportarActividad("Verificando identidad y permisos…");
            Task<ResultadoIdentificacion> tarea = new Task<>() {
                @Override
                protected ResultadoIdentificacion call() {
                    return proveedor.get();
                }
            };
            tarea.setOnSucceeded(ev -> {
                barraCarga.setVisible(false);
                acciones.reportarActividad(null);
                ResultadoIdentificacion resultado = tarea.getValue();
                areaResultado.getChildren().setAll(construirFichaIdentificada(
                        owner, actor, permisos, servicios, configActual, resultado, acciones,
                        limpiarErrorYResultado,
                        nuevo -> areaResultado.getChildren().setAll(nuevo)));
                if (!resultado.autorizadaParaIngreso()
                        && resultado.persona().estadoAcceso() != Persona.EstadoAcceso.ACTIVO) {
                    acciones.notificarCritica("Acceso denegado para "
                            + resultado.persona().nombre() + " (ingreso prohibido).");
                }
            });
            tarea.setOnFailed(ev -> {
                barraCarga.setVisible(false);
                acciones.reportarActividad(null);
                Throwable causa = tarea.getException();
                String msg = (causa instanceof IllegalArgumentException
                        || causa instanceof IllegalStateException
                        || causa instanceof SecurityException
                        || causa instanceof PersistenciaException)
                        ? causa.getMessage()
                        : "Ocurrió un error inesperado al verificar la identidad.";
                bannerError.setText("⚠ " + msg);
                areaResultado.getChildren().clear();
            });
            Thread hilo = new Thread(tarea, "sica-identificacion");
            hilo.setDaemon(true);
            hilo.start();
        };

        Runnable activarDocumento = () -> {
            marcarTarjetaActiva(tarjetas, tarjetaDocumento);
            bannerError.setText("");
            areaEntrada.getChildren().setAll(crearPanelEntradaSimple(
                    "Búsqueda por documento de identidad",
                    "Alternativa permanente. Escribe el documento y presiona Enter.",
                    "Ej. ACM-VIS-002 o ACM-TRAB-001",
                    "Verificar acceso",
                    valor -> ejecutarIdentificacion.accept(() ->
                            servicios.identificacion().identificarPorDocumento(actor, valor))));
        };

        Runnable activarCarne = () -> {
            marcarTarjetaActiva(tarjetas, tarjetaCarne);
            bannerError.setText("");
            areaEntrada.getChildren().setAll(crearPanelEntradaSimple(
                    "Escaneo de carné empresarial",
                    "Enfoca el campo y escanea con lector tipo teclado (Enter automático) o escribe el código SICACARNE:V1:<doc>.",
                    "Ej. SICACARNE:V1:ACM-TRAB-001",
                    "Validar carné",
                    valor -> ejecutarIdentificacion.accept(() ->
                            servicios.identificacion().identificarPorCarne(actor, valor))));
        };

        Runnable activarQr = () -> {
            marcarTarjetaActiva(tarjetas, tarjetaQr);
            bannerError.setText("");
            areaEntrada.getChildren().setAll(crearPanelEntradaSimple(
                    "Escaneo de código QR de visita (Escenario A)",
                    "Escanea el código QR presentado por el visitante con lector tipo teclado o pega el token SICAQR1…",
                    "SICAQR1.…",
                    "Validar código QR",
                    valor -> ejecutarIdentificacion.accept(() ->
                            servicios.identificacion().identificarPorQr(actor, valor))));
        };

        Runnable activarFacial = () -> {
            marcarTarjetaActiva(tarjetas, tarjetaFacial);
            bannerError.setText("");
            areaEntrada.getChildren().setAll(crearPanelFacialAsistido(
                    actor, servicios, estadoCamara,
                    ejecutarIdentificacion, activarDocumento, bannerError::setText));
        };

        tarjetaDocumento.setOnMouseClicked(e -> activarDocumento.run());
        tarjetaCarne.setOnMouseClicked(e -> activarCarne.run());
        tarjetaQr.setOnMouseClicked(e -> activarQr.run());
        tarjetaFacial.setOnMouseClicked(e -> activarFacial.run());

        Label notaSeguridad = new Label(
                "Principio de seguridad: identificar a una persona (rostro, carné, QR o documento) "
                        + "NO autoriza el ingreso automáticamente. SICA siempre valida estado de acceso, "
                        + "restricciones, visita aprobada, permisos y auditoría en MySQL.");
        notaSeguridad.setWrapText(true);
        notaSeguridad.getStyleClass().add("form-hint");

        contenedorPrincipal.getChildren().addAll(
                notaSeguridad, filaTarjetas, areaEntrada, barraCarga, bannerError, areaResultado);

        activarDocumento.run();

        ScrollPane scroll = new ScrollPane(contenedorPrincipal);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("home-scroll");
        return scroll;
    }

    private static VBox crearTarjetaMetodo(
            String icono, String titulo, String descripcion, String badgeTexto, String badgeClase) {
        Label lblIcono = new Label(icono);
        lblIcono.getStyleClass().add("id-method-icon");
        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("section-title");
        lblTitulo.setWrapText(true);
        HBox cabecera = new HBox(10, lblIcono, lblTitulo);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        Label lblDesc = new Label(descripcion);
        lblDesc.getStyleClass().add("panel-subtitle");
        lblDesc.setWrapText(true);

        Label badge = new Label(badgeTexto);
        badge.getStyleClass().addAll("status-chip", badgeClase);
        badge.setWrapText(true);
        badge.setMaxWidth(Region.USE_PREF_SIZE);

        VBox tarjeta = new VBox(8, cabecera, lblDesc, badge);
        tarjeta.getStyleClass().add("id-method-card");
        tarjeta.setFocusTraversable(true);
        return tarjeta;
    }

    private static void marcarTarjetaActiva(List<VBox> todas, VBox activa) {
        for (VBox t : todas) {
            t.getStyleClass().remove("id-method-card-active");
        }
        activa.getStyleClass().add("id-method-card-active");
    }

    private static VBox crearPanelEntradaSimple(
            String titulo,
            String descripcion,
            String placeholder,
            String textoBoton,
            Consumer<String> alEnviar) {
        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("section-title");
        Label lblDesc = new Label(descripcion);
        lblDesc.setWrapText(true);
        lblDesc.getStyleClass().add("panel-subtitle");

        TextField campo = new TextField();
        campo.setPromptText(placeholder);
        campo.setPrefWidth(420);
        campo.setAccessibleText(titulo);

        Button boton = new Button(textoBoton);
        boton.getStyleClass().addAll("quick-action-button", "action-entry");
        boton.setOnAction(e -> alEnviar.accept(campo.getText()));
        campo.setOnAction(e -> boton.fire());

        Button limpiar = new Button("Limpiar");
        limpiar.getStyleClass().add("quick-action-button");
        limpiar.setOnAction(e -> {
            campo.clear();
            campo.requestFocus();
        });

        FlowPane fila = new FlowPane(8, 8, campo, boton, limpiar);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("visit-filters");

        VBox panel = new VBox(8, lblTitulo, lblDesc, fila);
        javafx.application.Platform.runLater(campo::requestFocus);
        return panel;
    }

    private static VBox crearPanelFacialAsistido(
            Usuario actor,
            ServiciosSica servicios,
            ServicioCamaraSica.EstadoCamara estadoCamara,
            Consumer<Supplier<ResultadoIdentificacion>> ejecutarIdentificacion,
            Runnable irAMetodoManual,
            Consumer<String> mostrarErrorInline) {
        Label titulo = new Label("Verificación facial asistida (1:1) · Privacidad biométrica");
        titulo.getStyleClass().add("section-title");

        Label estadoLbl = new Label("Estado de hardware: " + estadoCamara.resumenDisponibilidad());
        estadoLbl.getStyleClass().addAll("status-chip",
                estadoCamara.camaraDisponible() ? "status-success" : "status-warning");
        estadoLbl.setMaxWidth(Region.USE_PREF_SIZE);

        Label detalleHw = new Label(estadoCamara.detalleTecnico());
        detalleHw.setWrapText(true);
        detalleHw.getStyleClass().add("help-copy");

        Label avisoPrivacidad = new Label(
                "Aviso de datos sensibles (Ley 1581 de 2012 — Colombia): La verificación facial 1:1 "
                        + "es voluntaria, tiene finalidad exclusiva de apoyo visual en portería, no envía "
                        + "imágenes a servicios externos, no almacena fotografías ni plantillas biométricas "
                        + "y siempre cuenta con alternativa no biométrica mediante documento.");
        avisoPrivacidad.setWrapText(true);
        avisoPrivacidad.getStyleClass().add("person-history-summary");

        CheckBox consentimiento = new CheckBox(
                "Confirmo que el titular fue informado y otorga consentimiento explícito para verificación visual 1:1");
        consentimiento.setWrapText(true);

        // Etapas diferenciadas
        Label etapas = new Label(
                "Etapas: 1. Consentimiento  ›  2. Cámara ("
                        + (estadoCamara.camaraDisponible() ? "Disponible" : "No disponible sin SDK")
                        + ")  ›  3. Referencia 1:1  ›  4. Confirmación del operador  ›  5. Validación de autorización");
        etapas.setWrapText(true);
        etapas.getStyleClass().add("panel-subtitle");

        // Encuadre de vista previa + referencia autorizada lado a lado
        Canvas encuadre = crearGuiaEncuadre(210, 165, estadoCamara.camaraDisponible());
        Label tipsLuz = new Label(
                "Guía de iluminación:\n• Luz frontal uniforme\n• Evitar contraluz\n• Rostro descubierto");
        tipsLuz.getStyleClass().add("panel-subtitle");
        VBox cajaCamara = new VBox(6, new Label("Área de encuadre"), encuadre, tipsLuz);
        cajaCamara.getStyleClass().add("id-preview-box");

        StackPane contenedorFotoRef = new StackPane(crearAvatarMonograma("?", 76));
        contenedorFotoRef.setPrefSize(210, 165);
        Label notaFotoRef = new Label("Consulta un documento para cargar la referencia visual 1:1.");
        notaFotoRef.setWrapText(true);
        notaFotoRef.getStyleClass().add("panel-subtitle");
        VBox cajaReferencia = new VBox(6, new Label("Referencia registrada (1:1)"), contenedorFotoRef, notaFotoRef);
        cajaReferencia.getStyleClass().add("id-preview-box");
        HBox.setHgrow(cajaReferencia, Priority.ALWAYS);

        HBox comparacion = new HBox(14, cajaCamara, cajaReferencia);

        TextField doc1a1 = new TextField();
        doc1a1.setPromptText("Documento del titular para comparación 1:1");
        doc1a1.setPrefWidth(260);
        Persona[] personaCargada = {null};

        Button btnCargarRef = new Button("Cargar referencia 1:1");
        btnCargarRef.getStyleClass().add("quick-action-button");
        Button btnConfirmar = new Button("Confirmar identidad visual y evaluar acceso");
        btnConfirmar.getStyleClass().addAll("quick-action-button", "action-entry");
        btnConfirmar.setDisable(true);
        Button btnCancelar = new Button("Cancelar");
        btnCancelar.getStyleClass().add("quick-action-button");
        Button btnManual = new Button("Usar búsqueda manual (sin biometría)");
        btnManual.getStyleClass().add("quick-action-button");

        Runnable actualizarBotonConfirmar = () -> btnConfirmar.setDisable(
                personaCargada[0] == null || !consentimiento.isSelected());
        consentimiento.selectedProperty().addListener((obs, a, b) -> actualizarBotonConfirmar.run());

        btnCargarRef.setOnAction(e -> {
            mostrarErrorInline.accept("");
            String doc = doc1a1.getText().trim();
            if (doc.isBlank()) {
                mostrarErrorInline.accept("⚠ Ingresa el documento del titular para realizar la comparación 1:1.");
                return;
            }
            btnCargarRef.setDisable(true);
            Task<Persona> t = new Task<>() {
                @Override
                protected Persona call() {
                    return servicios.personas().buscarPorDocumentoIdentidad(actor, doc);
                }
            };
            t.setOnSucceeded(ev -> {
                btnCargarRef.setDisable(false);
                Persona p = t.getValue();
                personaCargada[0] = p;
                contenedorFotoRef.getChildren().setAll(crearVistaFotoSegura(p, 110));
                notaFotoRef.setText(p.nombre() + " · " + p.documentoIdentidad() + "\n"
                        + (p.urlFoto() == null
                                ? "Sin URL de foto registrada. Verifica documento físico."
                                : "Referencia URL informativa (no constituye plantilla biométrica certificada)."));
                actualizarBotonConfirmar.run();
            });
            t.setOnFailed(ev -> {
                btnCargarRef.setDisable(false);
                personaCargada[0] = null;
                actualizarBotonConfirmar.run();
                Throwable c = t.getException();
                mostrarErrorInline.accept("⚠ " + (c != null ? c.getMessage() : "No se encontró la persona."));
            });
            Thread h = new Thread(t, "sica-facial-ref");
            h.setDaemon(true);
            h.start();
        });
        doc1a1.setOnAction(e -> btnCargarRef.fire());

        btnConfirmar.setOnAction(e -> {
            if (personaCargada[0] == null) {
                return;
            }
            String doc = personaCargada[0].documentoIdentidad();
            boolean cons = consentimiento.isSelected();
            ejecutarIdentificacion.accept(() -> servicios.identificacion()
                    .confirmarVerificacionFacialAsistida(actor, doc, cons, true));
        });

        btnCancelar.setOnAction(e -> {
            personaCargada[0] = null;
            doc1a1.clear();
            consentimiento.setSelected(false);
            contenedorFotoRef.getChildren().setAll(crearAvatarMonograma("?", 76));
            notaFotoRef.setText("Verificación cancelada. No se almacenó ninguna imagen.");
            mostrarErrorInline.accept("");
            actualizarBotonConfirmar.run();
        });
        btnManual.setOnAction(e -> irAMetodoManual.run());

        FlowPane controles = new FlowPane(8, 8, doc1a1, btnCargarRef, btnConfirmar, btnCancelar, btnManual);
        controles.setAlignment(Pos.CENTER_LEFT);
        controles.getStyleClass().add("visit-filters");

        VBox panel = new VBox(10, titulo, estadoLbl, detalleHw, avisoPrivacidad, consentimiento,
                etapas, comparacion, controles);
        return panel;
    }

    private static Canvas crearGuiaEncuadre(double w, double h, boolean camaraActiva) {
        Canvas canvas = new Canvas(w, h);
        GraphicsContext gc = canvas.getGraphicsContext2D();
        gc.setFill(Color.web("#162641"));
        gc.fillRoundRect(0, 0, w, h, 10, 10);
        gc.setStroke(Color.web("#6ca4e8"));
        gc.setLineWidth(2.0);
        gc.setLineDashes(6, 5);
        gc.strokeOval(w * 0.27, h * 0.12, w * 0.46, h * 0.62);
        gc.setLineDashes(null);
        gc.setFill(Color.web("#dce5f0"));
        gc.fillText(camaraActiva ? "Cámara activa" : "Sin señal de cámara nativa", 22, h - 14);
        return canvas;
    }

    private static VBox construirFichaIdentificada(
            Stage owner,
            Usuario actor,
            Set<String> permisos,
            ServiciosSica servicios,
            Supplier<ConfiguracionVisual> configActual,
            ResultadoIdentificacion resultado,
            AccionesCentro acciones,
            Runnable alCancelar,
            Consumer<Node> alReemplazarFicha) {
        Persona persona = resultado.persona();
        boolean activa = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;

        Node foto = crearVistaFotoSegura(persona, 92);

        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("page-title");
        nombre.setStyle("-fx-font-size: 20px;");

        Label chipAcceso = new Label(activa ? "✓ Activo" : "⊘ Ingreso prohibido");
        chipAcceso.getStyleClass().addAll("status-chip", activa ? "status-success" : "status-danger");
        chipAcceso.setMaxWidth(Region.USE_PREF_SIZE);

        Label chipPresencia = new Label(resultado.visitaAbierta() != null
                ? "● Dentro del complejo" : "○ Fuera del complejo");
        chipPresencia.getStyleClass().addAll("status-chip",
                resultado.visitaAbierta() != null ? "status-info" : "status-neutral");
        chipPresencia.setMaxWidth(Region.USE_PREF_SIZE);

        Label chipMetodo = new Label("Método: " + resultado.metodo().etiqueta());
        chipMetodo.getStyleClass().addAll("status-chip", "status-info");
        chipMetodo.setMaxWidth(Region.USE_PREF_SIZE);

        FlowPane insignias = new FlowPane(8, 6, chipAcceso, chipPresencia, chipMetodo);
        VBox cabeceraTexto = new VBox(6, nombre, insignias);
        HBox.setHgrow(cabeceraTexto, Priority.ALWAYS);

        HBox cabecera = new HBox(16, foto, cabeceraTexto);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        // Banner explicito de estado (nunca solo color)
        Label estadoBanner = new Label((activa && resultado.autorizadaParaIngreso() ? "✓ " : "⚠ ")
                + resultado.mensajeEstado());
        estadoBanner.setWrapText(true);
        estadoBanner.getStyleClass().add(activa
                ? (resultado.autorizadaParaIngreso() ? "person-history-summary" : "empty-state")
                : "form-error-banner");
        estadoBanner.setMaxWidth(Double.MAX_VALUE);

        // Selector de visita aprobada si hay varias
        ComboBox<Visita> selectorVisitas = new ComboBox<>();
        selectorVisitas.setMaxWidth(Double.MAX_VALUE);
        selectorVisitas.getItems().setAll(resultado.visitasAprobadas());
        selectorVisitas.setCellFactory(list -> celdaVisita());
        selectorVisitas.setButtonCell(celdaVisita());
        if (resultado.visitaObjetivo() != null) {
            selectorVisitas.setValue(resultado.visitaObjetivo());
        } else if (!resultado.visitasAprobadas().isEmpty()) {
            selectorVisitas.setValue(resultado.visitasAprobadas().getFirst());
        }

        Visita visitaReferencia = selectorVisitas.getValue() != null
                ? selectorVisitas.getValue() : resultado.visitaAbierta();

        GridPane datos = new GridPane();
        datos.setHgap(18);
        datos.setVgap(8);
        agregarDato(datos, 0, 0, "Documento", persona.documentoIdentidad());
        agregarDato(datos, 1, 0, "Empresa", persona.empresa() == null ? "Sin empresa" : persona.empresa().nombre());
        agregarDato(datos, 0, 1, "Tipo de persona",
                persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado");
        agregarDato(datos, 1, 1, "Credencial", resultado.resumenCredencial());
        agregarDato(datos, 0, 2, "Estado de visita",
                visitaReferencia == null ? "Sin visita aprobada ni abierta"
                        : "#" + visitaReferencia.id() + " · " + visitaReferencia.estado().nombreEnCatalogo());
        agregarDato(datos, 1, 2, "Anfitrión",
                visitaReferencia == null || visitaReferencia.funcionarioAnfitrion() == null
                        ? "Sin asignar" : visitaReferencia.funcionarioAnfitrion().nombre());
        agregarDato(datos, 0, 3, "Último movimiento",
                resultado.ultimoMovimiento() == null ? resultado.descripcionUltimoMovimiento()
                        : resultado.descripcionUltimoMovimiento() + " · "
                                + resultado.ultimoMovimiento().format(FECHA_HORA));

        VBox bloqueSeleccionVisita = new VBox(6);
        if (resultado.visitasAprobadas().size() > 1 && resultado.metodo() != MetodoIdentificacion.ESCANEO_QR) {
            Label lbl = new Label("Visitas aprobadas disponibles (elige la correspondiente antes de confirmar):");
            lbl.getStyleClass().add("form-label");
            bloqueSeleccionVisita.getChildren().addAll(lbl, selectorVisitas);
        }

        // Acciones estrictamente autorizadas
        FlowPane barraAcciones = new FlowPane(10, 8);
        barraAcciones.setAlignment(Pos.CENTER_LEFT);

        if (permisos.contains("check_in") && resultado.autorizadaParaIngreso() && selectorVisitas.getValue() != null) {
            Button btnEntrada = new Button("✓ Registrar entrada");
            btnEntrada.getStyleClass().addAll("quick-action-button", "action-entry");
            btnEntrada.setOnAction(e -> {
                Visita objetivo = selectorVisitas.getValue();
                if (objetivo == null) {
                    return;
                }
                String avisoExtra = resultado.visitaAbierta() != null
                        ? "\n\nNota: La visita anterior #" + resultado.visitaAbierta().id()
                                + " (Dentro) se cerrará automáticamente por salida olvidada."
                        : "";
                if (!confirmar(owner, configActual.get(),
                        "¿Confirmar registro de entrada para " + persona.nombre()
                                + " (Visita #" + objetivo.id() + ")?" + avisoExtra)) {
                    return;
                }
                btnEntrada.setDisable(true);
                ejecutarAccionAcceso(
                        () -> servicios.identificacion().registrarEntradaCentralizada(actor, objetivo.id()),
                        ingresada -> {
                            acciones.notificarInfo("Entrada registrada para " + persona.nombre()
                                    + " (Visita #" + ingresada.id() + ").");
                            alReemplazarFicha.accept(construirConfirmacionOperacion(
                                    "Entrada registrada correctamente",
                                    "Visita #" + ingresada.id() + " · " + persona.nombre()
                                            + " (" + persona.documentoIdentidad() + ")\nEstado: "
                                            + ingresada.estado().nombreEnCatalogo()
                                            + "\nHora de entrada: " + ingresada.fechaEntrada().format(FECHA_HORA),
                                    alCancelar));
                        },
                        err -> {
                            btnEntrada.setDisable(false);
                            mostrarErrorDialogo(owner, configActual.get(), err);
                        },
                        acciones);
            });
            barraAcciones.getChildren().add(btnEntrada);
        }

        if (permisos.contains("check_out") && resultado.visitaAbierta() != null) {
            Visita abierta = resultado.visitaAbierta();
            Button btnSalida = new Button("↪ Registrar salida (Visita #" + abierta.id() + ")");
            btnSalida.getStyleClass().addAll("quick-action-button", "action-exit");
            btnSalida.setOnAction(e -> {
                if (!confirmar(owner, configActual.get(),
                        "¿Confirmar registro de salida para " + persona.nombre()
                                + " (Visita #" + abierta.id() + ")?")) {
                    return;
                }
                btnSalida.setDisable(true);
                ejecutarAccionAcceso(
                        () -> servicios.identificacion().registrarSalidaCentralizada(actor, abierta.id()),
                        salida -> {
                            acciones.notificarInfo("Salida registrada para " + persona.nombre()
                                    + " (Visita #" + salida.id() + ").");
                            alReemplazarFicha.accept(construirConfirmacionOperacion(
                                    "Salida registrada correctamente",
                                    "Visita #" + salida.id() + " · " + persona.nombre()
                                            + "\nEstado: " + salida.estado().nombreEnCatalogo()
                                            + "\nHora de salida: " + salida.fechaSalida().format(FECHA_HORA),
                                    alCancelar));
                        },
                        err -> {
                            btnSalida.setDisable(false);
                            mostrarErrorDialogo(owner, configActual.get(), err);
                        },
                        acciones);
            });
            barraAcciones.getChildren().add(btnSalida);
        }

        if (permisos.contains("consultar_visita")) {
            Button btnHistorial = new Button("Ver historial");
            btnHistorial.getStyleClass().add("quick-action-button");
            btnHistorial.setOnAction(e -> acciones.abrirHistorial(persona));
            barraAcciones.getChildren().add(btnHistorial);
        }

        Button btnCarne = new Button("Ver carné digital");
        btnCarne.getStyleClass().add("quick-action-button");
        btnCarne.setOnAction(e -> mostrarCarneDigital(owner, configActual.get(), persona));
        barraAcciones.getChildren().add(btnCarne);

        if (selectorVisitas.getValue() != null) {
            Button btnQr = new Button("Ver credencial QR");
            btnQr.getStyleClass().add("quick-action-button");
            btnQr.setOnAction(e -> mostrarCredencialQrVisita(
                    owner, configActual.get(), selectorVisitas.getValue(), servicios.credencialesQr()));
            barraAcciones.getChildren().add(btnQr);
        }

        if (activa && !resultado.autorizadaParaIngreso()) {
            if (persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR && permisos.contains("check_in")) {
                Button btnPase = new Button("Solicitar pase temporal");
                btnPase.getStyleClass().addAll("quick-action-button", "action-visitor");
                btnPase.setOnAction(e -> acciones.solicitarPaseTemporal(persona));
                barraAcciones.getChildren().add(btnPase);
            } else if (permisos.contains("registrar_visita") && permisos.contains("crear_persona")) {
                Button btnSolicitar = new Button("Solicitar autorización");
                btnSolicitar.getStyleClass().addAll("quick-action-button", "action-visitor");
                btnSolicitar.setOnAction(e -> acciones.solicitarInvitadoNoAnunciado());
                barraAcciones.getChildren().add(btnSolicitar);
            }
        }

        Button btnCancelar = new Button("Cancelar / Nueva consulta");
        btnCancelar.getStyleClass().add("button-quiet-light");
        btnCancelar.setOnAction(e -> alCancelar.run());
        barraAcciones.getChildren().add(btnCancelar);

        VBox ficha = new VBox(12, cabecera, estadoBanner, new Separator(), datos);
        if (!bloqueSeleccionVisita.getChildren().isEmpty()) {
            ficha.getChildren().add(bloqueSeleccionVisita);
        }
        ficha.getChildren().addAll(new Separator(), barraAcciones);
        ficha.getStyleClass().add("id-person-card");
        return ficha;
    }

    private static VBox construirConfirmacionOperacion(String titulo, String detalle, Runnable nueva) {
        Label lblTitulo = new Label("✓ " + titulo);
        lblTitulo.getStyleClass().add("section-title");
        Label lblDetalle = new Label(detalle);
        lblDetalle.setWrapText(true);
        lblDetalle.getStyleClass().add("person-history-summary");
        lblDetalle.setMaxWidth(Double.MAX_VALUE);
        Button btnNueva = new Button("Realizar otra identificación");
        btnNueva.getStyleClass().add("quick-action-button");
        btnNueva.setOnAction(e -> nueva.run());
        VBox caja = new VBox(10, lblTitulo, lblDetalle, btnNueva);
        caja.getStyleClass().add("id-person-card");
        return caja;
    }

    private static void ejecutarAccionAcceso(
            Supplier<Visita> tareaBg,
            Consumer<Visita> alExito,
            Consumer<String> alError,
            AccionesCentro acciones) {
        acciones.reportarActividad("Registrando movimiento y auditoría en MySQL…");
        Task<Visita> task = new Task<>() {
            @Override
            protected Visita call() {
                return tareaBg.get();
            }
        };
        task.setOnSucceeded(ev -> {
            acciones.reportarActividad(null);
            alExito.accept(task.getValue());
        });
        task.setOnFailed(ev -> {
            acciones.reportarActividad(null);
            Throwable c = task.getException();
            alError.accept(c != null && c.getMessage() != null
                    ? c.getMessage() : "No se pudo completar el registro.");
        });
        Thread h = new Thread(task, "sica-acceso-registro");
        h.setDaemon(true);
        h.start();
    }

    // =========================================================================
    // REPRESENTACIÓN VISUAL DE CARNÉ EMPRESARIAL Y CREDENCIAL QR DE VISITA
    // =========================================================================

    static void mostrarCarneDigital(Stage owner, ConfiguracionVisual config, Persona persona) {
        Objects.requireNonNull(persona);
        String codigoCarne = IdentificacionAccesoService.generarCodigoCarne(persona);
        boolean activo = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;

        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Carné empresarial digital");
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Label banda = new Label("ZONA ACME  ·  CREDENCIAL DE IDENTIFICACIÓN");
        banda.getStyleClass().add("badge-card-header");
        banda.setMaxWidth(Double.MAX_VALUE);

        Node foto = crearVistaFotoSegura(persona, 84);
        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("section-title");
        nombre.setWrapText(true);
        Label empresa = new Label(persona.empresa() == null ? "Visitante externo" : persona.empresa().nombre());
        empresa.getStyleClass().add("help-copy");
        Label tipo = new Label("Tipo: " + (persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR
                ? "Trabajador" : "Invitado"));
        tipo.getStyleClass().add("panel-subtitle");
        Label doc = new Label("Credencial: " + codigoCarne);
        doc.getStyleClass().add("form-label");
        Label estado = new Label(activo ? "✓ Estado vigente: Activo" : "⊘ Estado vigente: Ingreso prohibido");
        estado.getStyleClass().addAll("status-chip", activo ? "status-success" : "status-danger");
        estado.setMaxWidth(Region.USE_PREF_SIZE);

        VBox info = new VBox(5, nombre, empresa, tipo, doc, estado);
        HBox.setHgrow(info, Priority.ALWAYS);

        Canvas qrCanvas = GeneradorQrSica.renderizarEnCanvas(codigoCarne, 136);
        VBox cajaQr = new VBox(4, qrCanvas, new Label("Código QR de carné"));
        cajaQr.setAlignment(Pos.CENTER);

        HBox cuerpo = new HBox(16, foto, info, cajaQr);
        cuerpo.setAlignment(Pos.CENTER_LEFT);
        cuerpo.getStyleClass().add("badge-card-body");

        Label nota = new Label(
                "Vigencia: sujeta al estado de acceso vigente en SICA (el modelo actual no almacena fecha de "
                        + "vencimiento independiente). Este carné identifica al titular pero no sustituye la autorización de ingreso.");
        nota.setWrapText(true);
        nota.getStyleClass().add("form-hint");

        Button copiar = new Button("Copiar código de carné");
        copiar.getStyleClass().add("quick-action-button");
        copiar.setOnAction(e -> {
            copiarPortapapeles(codigoCarne);
            copiar.setText("✓ Código copiado");
        });

        VBox tarjeta = new VBox(12, banda, cuerpo, nota, copiar);
        tarjeta.getStyleClass().add("badge-card");
        tarjeta.setPrefWidth(560);
        dialogo.getDialogPane().setContent(tarjeta);
        dialogo.showAndWait();
    }

    static void mostrarCredencialQrVisita(
            Stage owner,
            ConfiguracionVisual config,
            Visita visita,
            CredencialQrService qrService) {
        Objects.requireNonNull(visita);
        CredencialQrService.CredencialQr credencial;
        try {
            credencial = qrService.generarParaVisita(visita);
        } catch (IllegalArgumentException | IllegalStateException exception) {
            mostrarErrorDialogo(owner, config, exception.getMessage());
            return;
        }

        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Credencial QR de visita #" + visita.id());
        dialogo.setHeaderText("Credencial QR firmada · Visita #" + visita.id());
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        Canvas qrCanvas = GeneradorQrSica.renderizarEnCanvas(credencial.token(), 220);
        StackPane marcoQr = new StackPane(qrCanvas);
        marcoQr.getStyleClass().add("qr-frame");

        Label titular = new Label(visita.persona().nombre());
        titular.getStyleClass().add("section-title");
        Label meta = new Label(
                "Visita #" + visita.id() + " · Estado actual: " + visita.estado().nombreEnCatalogo()
                        + "\nProgramada: " + visita.fechaVisitaProgramada().format(FECHA_HORA)
                        + "\nAnfitrión: " + (visita.funcionarioAnfitrion() == null
                                ? "Sin asignar" : visita.funcionarioAnfitrion().nombre())
                        + "\nVálido hasta: " + credencial.expiraEn().format(FECHA_HORA));
        meta.setWrapText(true);
        meta.getStyleClass().add("help-copy");

        Label seguridad = new Label(
                "Token opaco firmado con HMAC-SHA256: no incluye datos personales sensibles dentro del QR. "
                        + "Al escanearlo en portería, SICA verifica firma, vigencia, restricciones y estado real en MySQL."
                        + (qrService.clavePersistenteConfigurada()
                                ? ""
                                : "\nNota técnica: SICA_QR_SECRET no está definido; este QR usa clave efímera válida durante esta sesión."));
        seguridad.setWrapText(true);
        seguridad.getStyleClass().add("form-hint");

        TextField campoToken = new TextField(credencial.token());
        campoToken.setEditable(false);
        Button copiar = new Button("Copiar token QR");
        copiar.getStyleClass().add("quick-action-button");
        copiar.setOnAction(e -> {
            copiarPortapapeles(credencial.token());
            copiar.setText("✓ Token copiado");
        });
        HBox filaToken = new HBox(8, campoToken, copiar);
        HBox.setHgrow(campoToken, Priority.ALWAYS);

        VBox derecha = new VBox(10, titular, meta, seguridad, filaToken);
        HBox.setHgrow(derecha, Priority.ALWAYS);

        HBox contenido = new HBox(18, marcoQr, derecha);
        contenido.setAlignment(Pos.CENTER_LEFT);
        contenido.setPrefWidth(620);
        contenido.getStyleClass().add("dialog-fields");
        dialogo.getDialogPane().setContent(contenido);
        dialogo.showAndWait();
    }

    private static Node crearVistaFotoSegura(Persona persona, double tamano) {
        StackPane marco = new StackPane(crearAvatarMonograma(iniciales(persona.nombre()), tamano));
        marco.setMinSize(tamano, tamano);
        marco.setPrefSize(tamano, tamano);
        marco.setMaxSize(tamano, tamano);
        String url = persona.urlFoto();
        if (url != null && (url.startsWith("http://") || url.startsWith("https://"))) {
            Image img = new Image(url, tamano, tamano, true, true, true);
            img.progressProperty().addListener((obs, ant, prog) -> {
                if (prog.doubleValue() >= 1.0 && !img.isError()) {
                    ImageView iv = new ImageView(img);
                    iv.setFitWidth(tamano);
                    iv.setFitHeight(tamano);
                    iv.setPreserveRatio(true);
                    marco.getChildren().setAll(iv);
                }
            });
        }
        return marco;
    }

    private static StackPane crearAvatarMonograma(String texto, double tamano) {
        Label lbl = new Label(texto);
        lbl.getStyleClass().add("id-avatar-text");
        StackPane avatar = new StackPane(lbl);
        avatar.getStyleClass().add("id-avatar");
        avatar.setMinSize(tamano, tamano);
        avatar.setPrefSize(tamano, tamano);
        avatar.setMaxSize(tamano, tamano);
        return avatar;
    }

    private static String iniciales(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "?";
        }
        String[] partes = nombre.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0].substring(0, Math.min(2, partes[0].length())).toUpperCase(Locale.ROOT);
        }
        return (partes[0].substring(0, 1) + partes[partes.length - 1].substring(0, 1)).toUpperCase(Locale.ROOT);
    }

    private static void agregarDato(GridPane grid, int col, int fila, String etiqueta, String valor) {
        Label k = new Label(etiqueta);
        k.getStyleClass().add("panel-subtitle");
        Label v = new Label(valor == null || valor.isBlank() ? "—" : valor);
        v.getStyleClass().add("record-name");
        v.setWrapText(true);
        VBox par = new VBox(2, k, v);
        GridPane.setHgrow(par, Priority.ALWAYS);
        grid.add(par, col, fila);
    }

    private static javafx.scene.control.ListCell<Visita> celdaVisita() {
        return new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Visita v, boolean vacia) {
                super.updateItem(v, vacia);
                if (vacia || v == null) {
                    setText(null);
                } else {
                    setText("Visita #" + v.id() + " · " + v.fechaVisitaProgramada().format(FECHA_HORA)
                            + " · Anfitrión: " + (v.funcionarioAnfitrion() == null
                                    ? "Sin asignar" : v.funcionarioAnfitrion().nombre()));
                }
            }
        };
    }

    private static void copiarPortapapeles(String texto) {
        ClipboardContent contenido = new ClipboardContent();
        contenido.putString(texto);
        Clipboard.getSystemClipboard().setContent(contenido);
    }

    private static boolean confirmar(Stage owner, ConfiguracionVisual config, String pregunta) {
        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, pregunta, ButtonType.OK, ButtonType.CANCEL);
        alerta.initOwner(owner);
        TemaSica.aplicar(alerta.getDialogPane(), config);
        alerta.getDialogPane().getStyleClass().addAll("sica-dialog", "dialog-confirm");
        alerta.setTitle("Confirmar registro");
        alerta.setHeaderText("Confirmar operación de acceso");
        alerta.setGraphic(null);
        return alerta.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private static void mostrarErrorDialogo(Stage owner, ConfiguracionVisual config, String mensaje) {
        Alert alerta = new Alert(Alert.AlertType.ERROR);
        alerta.initOwner(owner);
        TemaSica.aplicar(alerta.getDialogPane(), config);
        alerta.getDialogPane().getStyleClass().addAll("sica-dialog", "dialog-error");
        alerta.setTitle("Operación no completada");
        alerta.setHeaderText("No se pudo completar la operación");
        alerta.setGraphic(null);
        alerta.setContentText(mensaje);
        alerta.showAndWait();
    }
}
