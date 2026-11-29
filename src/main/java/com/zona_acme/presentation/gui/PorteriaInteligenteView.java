package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.IdentificacionAccesoService;
import com.zona_acme.application.IdentificacionAccesoService.ResultadoIdentificacion;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

/**
 * Pantalla operativa de Portería Inteligente para vigilancia.
 * Permite identificación rápida por teclado (documento, carné o código QR firmado),
 * muestra una ficha fotográfica estructurada (sin TextArea), acciones estrictamente
 * habilitadas por los permisos efectivos y movimientos recientes con actualización incremental.
 */
final class PorteriaInteligenteView {
    private static final DateTimeFormatter RELOJ_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy · HH:mm:ss");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String[] EDIFICIOS_REF = {"Edificio A", "Edificio B", "Edificio C", "Edificio D"};
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-porteria-inteligente");
        t.setDaemon(true);
        return t;
    });

    interface AccionesPorteria {
        void registrarEntrada(Persona persona, Visita visitaAprobada, String tokenQr);

        void registrarSalida(Visita visitaDentro);

        void solicitarInvitadoNoAnunciado();

        default void solicitarInvitadoNoAnunciado(String documentoInicial) {
            solicitarInvitadoNoAnunciado();
        }

        void solicitarPaseTemporal(Persona persona);

        default void registrarIncidente(Visita visita) {}

        void abrirExpediente(Persona persona);

        void abrirCarne(Persona persona);

        void abrirRelevoTurno();

        void abrirCentroIdentificacionCompleto();
    }

    enum ModoLectura {
        DOCUMENTO("Documento", "Ingresa cédula o documento y pulsa Enter…"),
        CARNE("Carné", "Escanea o pega código SICACARNE:V1:…"),
        QR("Código QR", "Escanea o pega token firmado SICAQR1.…");

        final String etiqueta;
        final String prompt;

        ModoLectura(String etiqueta, String prompt) {
            this.etiqueta = etiqueta;
            this.prompt = prompt;
        }
    }

    private final Usuario actor;
    private final Set<String> permisos;
    private final IdentificacionAccesoService identificacion;
    private final CredencialQrService qrService;
    private final AccionesPorteria acciones;

    private final TextField campoLectura = new TextField();
    private final Button btnIdentificar = new Button("Identificar");
    private final ToggleGroup grupoModo = new ToggleGroup();
    private final Label lblReloj = new Label();
    private final StackPane contenedorFicha = new StackPane();
    private final VBox listaMovimientos = new VBox(8);
    private final AtomicLong generacionConsulta = new AtomicLong();
    private final Timeline reloj;
    private final VBox raiz;
    private ModoLectura modoActual = ModoLectura.DOCUMENTO;

    PorteriaInteligenteView(
            Usuario actor,
            Set<String> permisos,
            IdentificacionAccesoService identificacion,
            CredencialQrService qrService,
            List<Visita> movimientosIniciales,
            AccionesPorteria acciones) {
        this.actor = Objects.requireNonNull(actor);
        this.permisos = Objects.requireNonNull(permisos);
        this.identificacion = Objects.requireNonNull(identificacion);
        this.qrService = qrService;
        this.acciones = acciones;

        this.reloj = new Timeline(new KeyFrame(Duration.seconds(1), e -> actualizarReloj()));
        this.reloj.setCycleCount(Timeline.INDEFINITE);
        actualizarReloj();

        this.raiz = construirVista();
        actualizarMovimientos(movimientosIniciales);
        mostrarEstadoInicial();
    }

    Node nodo() {
        return raiz;
    }

    void iniciarReloj() {
        reloj.play();
        Platform.runLater(campoLectura::requestFocus);
    }

    void detener() {
        reloj.stop();
    }

    /** Permite pre-cargar y consultar un documento, carné o QR desde accesos rápidos o verificación externa. */
    void consultarDocumento(String documento) {
        if (documento == null || documento.isBlank()) {
            return;
        }
        String entrada = documento.trim();
        modoActual = detectarModo(entrada, ModoLectura.DOCUMENTO);
        campoLectura.setText(entrada);
        campoLectura.setPromptText(modoActual.prompt);
        ejecutarIdentificacion();
    }

    /**
     * Completa una operación de portería sin expulsar al guarda a Inicio:
     * conserva la actividad reciente, confirma el movimiento y prepara el lector para la siguiente persona.
     */
    void completarOperacionYPrepararSiguiente(
            String tituloConfirmacion,
            String detalleConfirmacion,
            Persona personaAtendida,
            List<Visita> movimientosActualizados) {
        if (movimientosActualizados != null) {
            actualizarMovimientos(movimientosActualizados);
        }
        modoActual = ModoLectura.DOCUMENTO;
        campoLectura.clear();
        campoLectura.setPromptText(modoActual.prompt);
        if (!grupoModo.getToggles().isEmpty()) {
            grupoModo.selectToggle(grupoModo.getToggles().getFirst());
        }

        VBox confirmacion = new VBox(10);
        confirmacion.getStyleClass().add("entity-detail-card");
        confirmacion.setPadding(new Insets(18));
        HBox cabecera = new HBox(12,
                IconosSica.crearInsignia(IconosSica.Tipo.EXITO, 42, "rgba(21,128,61,0.12)", "#15803D"),
                new VBox(3,
                        etiquetaBold(tituloConfirmacion),
                        etiquetaSub(detalleConfirmacion
                                + "\nLista para atender a la siguiente persona: escribe o escanea la siguiente credencial.")));
        cabecera.setAlignment(Pos.CENTER_LEFT);
        confirmacion.getChildren().add(cabecera);

        if (personaAtendida != null && acciones != null) {
            Button verExp = new Button("Ver expediente de " + personaAtendida.nombre());
            verExp.getStyleClass().add("quick-action-button");
            verExp.setOnAction(e -> acciones.abrirExpediente(personaAtendida));
            Button reConsultar = new Button("Consultar nuevamente");
            reConsultar.getStyleClass().add("quick-action-button");
            reConsultar.setOnAction(e -> consultarDocumento(personaAtendida.documentoIdentidad()));
            FlowPane extras = new FlowPane(8, 6, verExp, reConsultar);
            confirmacion.getChildren().add(extras);
        }

        contenedorFicha.getChildren().setAll(confirmacion);
        AnimacionesSica.aparecerPanel(confirmacion, true);
        Platform.runLater(campoLectura::requestFocus);
    }

    /** Actualiza únicamente la lista compacta de movimientos sin reconstruir la pantalla completa. */
    void actualizarMovimientos(List<Visita> visitas) {
        listaMovimientos.getChildren().clear();
        if (visitas == null || visitas.isEmpty()) {
            Label vacio = new Label("Sin movimientos recientes registrados.");
            vacio.getStyleClass().add("empty-state");
            listaMovimientos.getChildren().add(vacio);
            return;
        }
        visitas.stream()
                .filter(v -> v.fechaEntrada() != null || v.fechaSalida() != null)
                .sorted(Comparator.comparing((Visita v) ->
                        v.fechaSalida() != null ? v.fechaSalida() : v.fechaEntrada()).reversed())
                .limit(6)
                .forEach(v -> {
                    Node mini = AvataresSica.crearMiniaturaTabla(v.persona());
                    Label nom = new Label(v.persona().nombre());
                    nom.getStyleClass().add("table-person-name");
                    LocalDateTime ts = v.fechaSalida() != null ? v.fechaSalida() : v.fechaEntrada();
                    Label det = new Label(v.persona().documentoIdentidad() + " · " + ts.format(FECHA_HORA));
                    det.getStyleClass().add("table-person-sub");
                    VBox tx = new VBox(2, nom, det);
                    HBox.setHgrow(tx, Priority.ALWAYS);

                    Label st = new Label("● " + v.estado().nombreEnCatalogo());
                    st.getStyleClass().addAll("dot-pill",
                            v.estado() == Visita.EstadoVisita.DENTRO ? "dot-pill-success"
                                    : v.estado() == Visita.EstadoVisita.FUERA ? "dot-pill-neutral" : "dot-pill-warning");

                    HBox fila = new HBox(10, mini, tx, st);
                    fila.setAlignment(Pos.CENTER_LEFT);
                    fila.getStyleClass().add("clean-list-row");
                    fila.setStyle("-fx-cursor: hand;");
                    fila.setOnMouseClicked(e -> consultarDocumento(v.persona().documentoIdentidad()));
                    listaMovimientos.getChildren().add(fila);
                });
    }

    void mostrarFichaDirecta(ResultadoIdentificacion ficha) {
        mostrarFichaDirecta(ficha, null);
    }

    private void mostrarFichaDirecta(ResultadoIdentificacion ficha, String tokenQr) {
        Node vista = construirFichaIdentificada(ficha, tokenQr);
        contenedorFicha.getChildren().setAll(vista);
        AnimacionesSica.aparecerPanel(vista, true);
    }

    private void actualizarReloj() {
        lblReloj.setText(LocalDateTime.now().format(RELOJ_FMT));
    }

    private VBox construirVista() {
        // 1. Encabezado operativo minimalista (estilo Verkada Command)
        HBox cabecera = new HBox(12);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().add("surface-card");

        Node fotoGuarda = AvataresSica.crearAvatarUsuario(actor, 40);
        Label titulo = new Label("Portería Inteligente · Punto de Control");
        titulo.getStyleClass().add("card-title-clean");
        Label metaGuarda = new Label("Operador: " + actor.nombre() + " · " + actor.rol().nombre());
        metaGuarda.getStyleClass().add("card-subtitle-clean");
        VBox infoCab = new VBox(2, titulo, metaGuarda);
        HBox.setHgrow(infoCab, Priority.ALWAYS);

        Label chipConn = new Label("● MySQL activo");
        chipConn.getStyleClass().addAll("dot-pill", "dot-pill-success");
        lblReloj.getStyleClass().add("entity-kv-value");

        cabecera.getChildren().addAll(fotoGuarda, infoCab, chipConn, lblReloj);
        if (acciones != null) {
            Button btnRelevo = new Button("Relevo de turno");
            btnRelevo.getStyleClass().add("top-ghost-btn");
            btnRelevo.setOnAction(e -> acciones.abrirRelevoTurno());
            cabecera.getChildren().add(btnRelevo);
        }

        // 2. Zona principal de lectura rápida (estilo Verkada pill)
        VBox zonaLectura = new VBox(10);
        zonaLectura.getStyleClass().add("surface-card");

        HBox selectorModos = new HBox(8);
        selectorModos.setAlignment(Pos.CENTER_LEFT);
        for (ModoLectura m : ModoLectura.values()) {
            ToggleButton tb = new ToggleButton(m.etiqueta);
            tb.setToggleGroup(grupoModo);
            tb.getStyleClass().add("entry-option");
            tb.setStyle("-fx-padding: 6 14; -fx-font-size: 12px;");
            tb.setSelected(m == ModoLectura.DOCUMENTO);
            tb.setOnAction(e -> {
                modoActual = m;
                campoLectura.setPromptText(m.prompt);
                campoLectura.requestFocus();
                campoLectura.selectAll();
            });
            selectorModos.getChildren().add(tb);
        }
        if (acciones != null) {
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            Button btnCamara = new Button("Verificación facial 1:1 (voluntaria)");
            btnCamara.getStyleClass().add("quick-action-button");
            btnCamara.setGraphic(IconosSica.crear(IconosSica.Tipo.CAMARA, 14, "#2563EB"));
            btnCamara.setOnAction(e -> acciones.abrirCentroIdentificacionCompleto());
            selectorModos.getChildren().addAll(sp, btnCamara);
        }

        campoLectura.getStyleClass().add("login-input");
        campoLectura.setPrefHeight(46);
        campoLectura.setStyle("-fx-font-size: 15px;");
        campoLectura.setPromptText(modoActual.prompt);
        campoLectura.setOnAction(e -> ejecutarIdentificacion());
        HBox.setHgrow(campoLectura, Priority.ALWAYS);

        btnIdentificar.getStyleClass().add("login-submit");
        btnIdentificar.setPrefHeight(46);
        btnIdentificar.setStyle("-fx-font-size: 14px; -fx-padding: 0 22;");
        btnIdentificar.setOnAction(e -> ejecutarIdentificacion());

        Button btnLimpiar = new Button("Limpiar");
        btnLimpiar.getStyleClass().add("quick-action-button");
        btnLimpiar.setPrefHeight(46);
        btnLimpiar.setOnAction(e -> {
            campoLectura.clear();
            mostrarEstadoInicial();
            campoLectura.requestFocus();
        });

        HBox barraInput = new HBox(10, campoLectura, btnIdentificar, btnLimpiar);
        barraInput.setAlignment(Pos.CENTER_LEFT);

        zonaLectura.getChildren().addAll(selectorModos, barraInput);

        // 3. Cuerpo dividido: izquierda Ficha de Identificación + Decisión; derecha Actividad Reciente
        VBox colIzq = new VBox(14, zonaLectura, contenedorFicha);
        HBox.setHgrow(colIzq, Priority.ALWAYS);

        Label tMov = new Label("Movimientos recientes");
        tMov.getStyleClass().add("section-title");
        Label sMov = new Label("Haz clic en un registro para inspeccionarlo en portería.");
        sMov.getStyleClass().add("panel-subtitle");
        sMov.setWrapText(true);
        VBox colDer = new VBox(10, new VBox(2, tMov, sMov), listaMovimientos);
        colDer.getStyleClass().add("entity-detail-card");
        colDer.setPrefWidth(340);
        colDer.setMinWidth(300);

        HBox cuerpo = new HBox(16, colIzq, colDer);
        VBox.setVgrow(cuerpo, Priority.ALWAYS);

        VBox interior = new VBox(14, cabecera, cuerpo);
        ScrollPane scroll = new ScrollPane(interior);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        VBox box = new VBox(scroll);
        VBox.setVgrow(box, Priority.ALWAYS);
        return box;
    }

    private void ejecutarIdentificacion() {
        String entrada = campoLectura.getText() == null ? "" : campoLectura.getText().trim();
        if (entrada.isEmpty()) {
            mostrarMensajeEstado(IconosSica.Tipo.INCIDENTE, "Ingresa un documento, carné o código QR",
                    "Escribe o escanea una credencial para consultar el estado real en SICA.", "status-warning");
            return;
        }
        long ticket = generacionConsulta.incrementAndGet();
        btnIdentificar.setDisable(true);
        mostrarMensajeEstado(IconosSica.Tipo.RELOJ, "Consultando servicios de acceso…",
                "Verificando identidad, restricciones, presencia y autorizaciones vigentes en MySQL.", "status-info");

        ModoLectura modo = detectarModo(entrada, modoActual);
        CompletableFuture.supplyAsync(() -> switch (modo) {
            case QR -> identificacion.identificarPorQr(actor, entrada);
            case CARNE -> identificacion.identificarPorCarne(actor, entrada);
            case DOCUMENTO -> identificacion.identificarPorDocumento(actor, entrada);
        }, EJECUTOR).whenComplete((ficha, error) -> Platform.runLater(() -> {
            if (ticket != generacionConsulta.get()) {
                return; // Descarta respuestas tardías de consultas anteriores
            }
            btnIdentificar.setDisable(false);
            if (error != null) {
                Throwable causa = error.getCause() != null ? error.getCause() : error;
                MensajesSica.MensajeClaro claro = MensajesSica.clasificar(causa, "identificación en portería");
                boolean noEncontrado = claro.categoria() == MensajesSica.Categoria.NO_ENCONTRADO;
                Button accionNoEncontrado = null;
                if (noEncontrado && modo == ModoLectura.DOCUMENTO && acciones != null
                        && permisos.contains("registrar_visita") && permisos.contains("crear_persona")) {
                    accionNoEncontrado = new Button("Registrar invitado no anunciado (" + entrada + ")");
                    accionNoEncontrado.getStyleClass().add("btn-primary-cta");
                    accionNoEncontrado.setOnAction(e -> acciones.solicitarInvitadoNoAnunciado(entrada));
                }
                mostrarMensajeEstadoConAccion(
                        IconosSica.Tipo.ERROR,
                        claro.titulo(),
                        claro.textoCompleto(),
                        noEncontrado ? "status-warning" : "status-danger",
                        accionNoEncontrado);
            } else {
                mostrarFichaDirecta(ficha, ficha.metodo() ==
                        IdentificacionAccesoService.MetodoIdentificacion.ESCANEO_QR ? entrada : null);
            }
        }));
    }

    private static ModoLectura detectarModo(String entrada, ModoLectura porDefecto) {
        if (entrada.startsWith("SICAQR1.")) {
            return ModoLectura.QR;
        }
        if (entrada.startsWith("SICACARNE:")) {
            return ModoLectura.CARNE;
        }
        return porDefecto;
    }

    private VBox construirFichaIdentificada(ResultadoIdentificacion ficha, String tokenQr) {
        Persona p = ficha.persona();
        boolean activo = p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;
        Visita visitaAbierta = ficha.visitaAbierta();
        boolean dentro = visitaAbierta != null;
        Visita visitaAprobada = ficha.visitaParaIngreso();
        boolean tieneAprobada = visitaAprobada != null;

        // Banner semántico basado estrictamente en la respuesta real del servicio
        String tituloDecision;
        String detalleDecision = ficha.mensajeEstado();
        String estiloDecision;
        IconosSica.Tipo iconoDecision;
        if (!activo) {
            tituloDecision = "ACCESO RESTRINGIDO · Ingreso prohibido";
            estiloDecision = "status-danger";
            iconoDecision = IconosSica.Tipo.ERROR;
        } else if (dentro) {
            tituloDecision = "PRESENCIA REGISTRADA DENTRO";
            estiloDecision = "status-info";
            iconoDecision = IconosSica.Tipo.SALIDA;
        } else if (ficha.autorizadaParaIngreso() && tieneAprobada) {
            tituloDecision = "ACCESO HABILITADO · Visita aprobada vigente";
            estiloDecision = "status-success";
            iconoDecision = IconosSica.Tipo.EXITO;
        } else {
            tituloDecision = "SIN AUTORIZACIÓN INMEDIATA DE INGRESO";
            estiloDecision = "status-warning";
            iconoDecision = IconosSica.Tipo.INCIDENTE;
        }

        HBox bannerDecision = new HBox(12,
                IconosSica.crearInsignia(iconoDecision, 38, "rgba(37,99,235,0.10)",
                        "status-success".equals(estiloDecision) ? "#15803D"
                                : "status-danger".equals(estiloDecision) ? "#DC2626"
                                : "status-warning".equals(estiloDecision) ? "#D97706" : "#2563EB"),
                new VBox(2, etiquetaBold(tituloDecision), etiquetaSub(detalleDecision)));
        bannerDecision.setAlignment(Pos.CENTER_LEFT);
        bannerDecision.getStyleClass().add("evidence-card");

        // Encabezado fotográfico grande (124px)
        Node foto = AvataresSica.crearAvatar(p, 124);
        Label nombre = new Label(p.nombre());
        nombre.getStyleClass().add("entity-hero-title");
        nombre.setStyle("-fx-font-size: 22px;");
        String empNombre = p.empresa() == null ? "Visitante independiente" : p.empresa().nombre();
        String edRef = p.empresa() != null && p.empresa().id() != null
                ? EDIFICIOS_REF[(p.empresa().id() - 1) % 4] + " (agrupación demo)" : "Sin edificio";

        FlowPane chips = new FlowPane(8, 6,
                chip(p.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado", "status-info"),
                chip(activo ? "Activo" : "Prohibición de ingreso", activo ? "status-success" : "status-danger"),
                chip(dentro ? "Dentro del complejo" : "Fuera del complejo", dentro ? "status-success" : "status-neutral"),
                chip(ficha.metodo().etiqueta(), "status-neutral"));
        VBox cabeceraInfo = new VBox(6, nombre, etiquetaSub("Doc. " + p.documentoIdentidad() + " · " + empNombre), chips);
        HBox.setHgrow(cabeceraInfo, Priority.ALWAYS);
        HBox cabeceraPersona = new HBox(18, foto, cabeceraInfo);
        cabeceraPersona.setAlignment(Pos.CENTER_LEFT);

        // Cuadrícula de datos estructurados
        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(10);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(c1, c2);
        dato(grid, 0, 0, "Empresa", empNombre);
        dato(grid, 1, 0, "Edificio asociado", edRef);
        dato(grid, 0, 1, "Último movimiento",
                ficha.ultimoMovimiento() == null ? "Sin registro" : ficha.ultimoMovimiento().format(FECHA_HORA));
        dato(grid, 1, 1, "Detalle último movimiento",
                ficha.descripcionUltimoMovimiento() == null ? "—" : ficha.descripcionUltimoMovimiento());
        dato(grid, 0, 2, "Credencial",
                ficha.resumenCredencial() == null ? IdentificacionAccesoService.generarCodigoCarne(p) : ficha.resumenCredencial());
        dato(grid, 1, 2, "Visita activa / aprobada",
                dentro ? "Visita #" + visitaAbierta.id() + " (Dentro)"
                        : tieneAprobada ? "Visita #" + visitaAprobada.id() + " (Aprobada)" : "Ninguna");

        // Acciones estrictamente autorizadas
        FlowPane barraAcciones = new FlowPane(10, 8);
        if (acciones != null) {
            if (activo && tieneAprobada && permisos.contains("check_in")
                    && (ficha.metodo() != IdentificacionAccesoService.MetodoIdentificacion.ESCANEO_QR
                        || tokenQr != null)) {
                boolean salidaPrincipal = dentro && permisos.contains("check_out");
                Button btnIn = new Button(salidaPrincipal ? "Registrar nuevo ingreso" : "Registrar entrada");
                btnIn.getStyleClass().add(salidaPrincipal ? "quick-action-button" : "login-submit");
                btnIn.setStyle("-fx-font-size: 13px; -fx-padding: 8 16;");
                btnIn.setGraphic(IconosSica.crear(
                        IconosSica.Tipo.ENTRADA, 14, salidaPrincipal ? "#2563EB" : "#FFFFFF"));
                btnIn.setOnAction(e -> acciones.registrarEntrada(p, visitaAprobada, tokenQr));
                barraAcciones.getChildren().add(btnIn);
            }
            if (dentro && permisos.contains("check_out")) {
                Button btnOut = new Button("Registrar salida");
                btnOut.getStyleClass().add("login-submit");
                btnOut.setStyle("-fx-font-size: 13px; -fx-padding: 8 16;");
                btnOut.setGraphic(IconosSica.crear(IconosSica.Tipo.SALIDA, 14, "#FFFFFF"));
                btnOut.setOnAction(e -> acciones.registrarSalida(visitaAbierta));
                barraAcciones.getChildren().add(btnOut);
            }
            if (activo && !dentro && !tieneAprobada && p.tipoPersona() == Persona.TipoPersona.TRABAJADOR
                    && permisos.contains("check_in")) {
                Button btnPase = new Button("Solicitar pase temporal");
                btnPase.getStyleClass().add("btn-primary-cta");
                btnPase.setOnAction(e -> acciones.solicitarPaseTemporal(p));
                barraAcciones.getChildren().add(btnPase);
            }
            if (activo && !dentro && !tieneAprobada && p.tipoPersona() == Persona.TipoPersona.INVITADO
                    && permisos.contains("registrar_visita")) {
                Button btnSol = new Button("Solicitar ingreso no anunciado");
                btnSol.getStyleClass().add("btn-primary-cta");
                btnSol.setOnAction(e -> acciones.solicitarInvitadoNoAnunciado(p.documentoIdentidad()));
                barraAcciones.getChildren().add(btnSol);
            }
            Button btnExp = new Button("Ver expediente");
            btnExp.getStyleClass().add("quick-action-button");
            btnExp.setGraphic(IconosSica.crear(IconosSica.Tipo.EXPEDIENTE, 14, "#2563EB"));
            btnExp.setOnAction(e -> acciones.abrirExpediente(p));
            barraAcciones.getChildren().add(btnExp);

            javafx.scene.control.MenuButton mas = new javafx.scene.control.MenuButton("Más acciones");
            mas.getStyleClass().add("btn-more-menu");
            javafx.scene.control.MenuItem itemCarne = new javafx.scene.control.MenuItem("Ver carné digital");
            itemCarne.setOnAction(e -> acciones.abrirCarne(p));
            mas.getItems().add(itemCarne);
            Visita visitaIncidente = dentro ? visitaAbierta : visitaAprobada;
            if (visitaIncidente != null && permisos.contains("registrar_incidente")) {
                javafx.scene.control.MenuItem itemInc = new javafx.scene.control.MenuItem(
                        "Reportar incidente (Visita #" + visitaIncidente.id() + ")");
                itemInc.setOnAction(e -> acciones.registrarIncidente(visitaIncidente));
                mas.getItems().add(itemInc);
            }
            if (permisos.contains("registrar_visita")) {
                javafx.scene.control.MenuItem itemOtroInv = new javafx.scene.control.MenuItem(
                        "Registrar otro invitado no anunciado");
                itemOtroInv.setOnAction(e -> acciones.solicitarInvitadoNoAnunciado());
                mas.getItems().add(itemOtroInv);
            }
            barraAcciones.getChildren().add(mas);
        }

        VBox tarjeta = new VBox(14, bannerDecision, cabeceraPersona, new Separator(), grid, barraAcciones);
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    private void mostrarEstadoInicial() {
        mostrarMensajeEstado(IconosSica.Tipo.SEGURIDAD, "Listo para identificar en portería",
                "Escanea un código QR, lee un carné empresarial o escribe un número de documento y presiona Enter.",
                "status-info");
    }

    private void mostrarMensajeEstado(IconosSica.Tipo icono, String titulo, String detalle, String estilo) {
        mostrarMensajeEstadoConAccion(icono, titulo, detalle, estilo, null);
    }

    private void mostrarMensajeEstadoConAccion(
            IconosSica.Tipo icono, String titulo, String detalle, String estilo, Button accion) {
        String color = "status-danger".equals(estilo) ? "#DC2626"
                : "status-warning".equals(estilo) ? "#D97706" : "#2563EB";
        VBox box = new VBox(10,
                new HBox(10, IconosSica.crearInsignia(icono, 42, "rgba(37,99,235,0.10)", color),
                        new VBox(3, etiquetaBold(titulo), etiquetaSub(detalle))));
        if (accion != null) {
            box.getChildren().add(accion);
        }
        box.getStyleClass().add("entity-detail-card");
        box.setPadding(new Insets(20));
        contenedorFicha.getChildren().setAll(box);
    }

    private static Label etiquetaBold(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("section-title");
        l.setWrapText(true);
        return l;
    }

    private static Label etiquetaSub(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("panel-subtitle");
        l.setWrapText(true);
        return l;
    }

    private static Label chip(String texto, String estilo) {
        Label l = new Label(texto);
        l.getStyleClass().addAll("status-chip", estilo);
        return l;
    }

    private static void dato(GridPane g, int col, int row, String k, String v) {
        Label lk = new Label(k);
        lk.getStyleClass().add("entity-kv-label");
        Label lv = new Label(v == null || v.isBlank() ? "—" : v);
        lv.getStyleClass().add("entity-kv-value");
        lv.setWrapText(true);
        g.add(new VBox(2, lk, lv), col, row);
    }
}
