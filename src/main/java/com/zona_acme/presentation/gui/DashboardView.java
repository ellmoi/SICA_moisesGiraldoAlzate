package com.zona_acme.presentation.gui;

import com.zona_acme.application.ReporteService.ReporteOperativo;
import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import com.zona_acme.presentation.console.ConsolaSica;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.GrupoAcciones;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.Modulo;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.Operacion;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.TipoAccion;
import com.zona_acme.presentation.gui.ComponentesSica.FormularioDialogo;
import com.zona_acme.presentation.gui.ComponentesSica.ResultadoValidacion;
import com.zona_acme.presentation.gui.ComponentesSica.SelectorBuscable;
import com.zona_acme.presentation.gui.ComponentesSica.SelectorFechaHora;
import com.zona_acme.presentation.gui.ComponentesSica.TablaPaginada;
import com.zona_acme.presentation.gui.DialogosSica.PasoTutorial;
import com.zona_acme.presentation.gui.DialogosSica.RangoFechas;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.beans.binding.Bindings;
import javafx.concurrent.Task;
import javafx.geometry.HPos;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.CategoryAxis;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ChoiceDialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.CustomMenuItem;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.PasswordField;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyCodeCombination;
import javafx.scene.input.KeyCombination;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/** Organiza las pantallas y acciones del usuario autenticado. Los servicios validan los permisos de cada operación. */
final class DashboardView extends BorderPane {
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final DateTimeFormatter HORA_EXACTA =
            DateTimeFormatter.ofPattern("HH:mm:ss");
    private static final String TODAS_VISITAS = "Todos los estados";
    private static final String VISITAS_PENDIENTES = "Todas las pendientes";
    private static final String ENTRADAS_HOY = "Entradas de hoy";
    private static final String SALIDAS_HOY = "Salidas de hoy";
    private static final KeyCodeCombination ATAJO_BUSQUEDA =
            new KeyCodeCombination(KeyCode.K, KeyCombination.CONTROL_DOWN);
    private static final KeyCodeCombination ATAJO_PANTALLA_COMPLETA =
            new KeyCodeCombination(KeyCode.F11);

    private enum SeveridadNotificacion {
        EDUCATIVA("AYUDA", "notification-education"),
        INFORMATIVA("INFO", "notification-info"),
        OPERATIVA("OPERATIVA", ""),
        CRITICA("CRÍTICA", "notification-error");

        final String etiqueta;
        final String claseCss;

        SeveridadNotificacion(String etiqueta, String claseCss) {
            this.etiqueta = etiqueta;
            this.claseCss = claseCss;
        }
    }

    private record EntradaHistorial(String ruta, Runnable restaurar) {}

    private record DatosInicio(
            List<Persona> personas,
            List<Visita> visitas,
            List<Incidente> incidentes,
            List<Visita> misPendientes,
            Integer numeroEmpresas,
            List<Usuario> usuarios) {}

    private record FiltroPersonasEstado(String texto, String tipo, String acceso, Object claveSeleccion, int pagina) {}

    private final Stage stage;
    private final Usuario actor;
    private final EspacioTrabajo espacioTrabajo;
    private String avisoEspacio;
    private final ServiciosSica servicios;
    private final Runnable cerrarSesion;
    private final Set<String> permisos;

    private final TextArea resultados = new TextArea();
    private final VBox tarjetaResultado = new VBox(10);
    private final HBox accionesResultado = new HBox(8);
    private final StackPane contenido = new StackPane();
    private final Label tituloVista = new Label("Panel de control");
    private final Label subtituloVista = new Label();

    private final HBox barraRuta = new HBox(10);
    private final Button botonVolver = new Button("← Volver");
    private final Label etiquetaRuta = new Label("Inicio");

    private final HBox cajaNotificacion = new HBox(10);
    private final Label etiquetaTipoNotificacion = new Label();
    private final Label textoNotificacion = new Label();
    private final Button botonAccionNotificacion = new Button();
    private final Button botonCerrarNotificacion = new Button("×");
    private SeveridadNotificacion severidadVisible;

    private final MenuButton avisos = new MenuButton("Avisos");
    private final Button botonBuscar = new Button("Buscar");
    private final Button botonPreferencias = new Button("Preferencias");
    private final Button botonAyuda = new Button("Ayuda");
    private final Button botonPantallaCompleta = new Button("⛶");
    private int avisosSinLeer = 0;

    private final Region puntoEstado = new Region();
    private final Label estadoConexionLabel = new Label("MySQL conectado");
    private final Label ultimaActualizacionLabel = new Label("Sin consultas aún");
    private final ProgressIndicator indicadorActividad = new ProgressIndicator();
    private final Label textoActividad = new Label();

    private final NotificadorGui notificador;
    private final Map<Integer, String> opcionesMenu = new LinkedHashMap<>();
    private final Map<Modulo, MenuButton> menusModulo = new EnumMap<>(Modulo.class);
    private final HBox barraModulos = new HBox(8);
    private final Deque<EntradaHistorial> historialNavegacion = new ArrayDeque<>();
    private final AtomicLong generacionVista = new AtomicLong(0);

    private MenuButton moduloActivo;
    private int opcionEnCurso;
    private boolean sesionActiva = true;
    private Integer solicitudMostrada;
    private PreferenciasAprendizaje preferenciasAprendizaje;
    private ConfiguracionVisual configuracionVisual = ConfiguracionVisual.POR_DEFECTO;
    private PauseTransition pausaNotificacion;
    private Scene escenaAtajos;
    private EntradaHistorial vistaActualHistorial;
    private FiltroPersonasEstado ultimoFiltroPersonas;

    DashboardView(
            Stage stage, Usuario actor, ServiciosSica servicios, Runnable cerrarSesion) {
        this.stage = Objects.requireNonNull(stage);
        this.actor = Objects.requireNonNull(actor);
        espacioTrabajo = EspacioTrabajo.deRol(actor.rol().nombre());
        this.servicios = Objects.requireNonNull(servicios);
        this.cerrarSesion = Objects.requireNonNull(cerrarSesion);
        permisos = Set.copyOf(servicios.autorizacion().permisosDe(actor));
        cargarConfiguracionVisualInicial();
        notificador = new NotificadorGui(
                servicios.visitas(),
                actor,
                this::mostrarNotificacionOperativa,
                this::mostrarErrorNotificaciones,
                this::actualizarComprobanteSolicitud,
                () -> Platform.runLater(() -> actualizarSaludConexion(true, null)));
        construirVista();
        ejecutar(0);
        stage.setOnCloseRequest(event -> finalizarSesion());
        notificador.iniciar();
        Platform.runLater(this::registrarAtajosTeclado);
        Platform.runLater(this::mostrarTutorialAutomatico);
    }

    private void cargarConfiguracionVisualInicial() {
        try {
            configuracionVisual = preferenciasAprendizaje().configuracionVisual(actor.id());
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            configuracionVisual = ConfiguracionVisual.POR_DEFECTO;
        }
    }

    private void construirVista() {
        TemaSica.aplicar(this, configuracionVisual);
        getStyleClass().addAll("dashboard-root", espacioTrabajo.estilo);
        crearBarraModulos();
        setTop(new VBox(crearEncabezado(), barraModulos));
        setCenter(crearPanelPrincipal());
        setBottom(crearBarraEstadoSistema());
    }

    private HBox crearEncabezado() {
        Label marca = new Label("S");
        marca.getStyleClass().add("brand-mark");
        Label nombreProducto = new Label("SICA");
        nombreProducto.getStyleClass().add("brand-name");
        Label zona = new Label(espacioTrabajo == EspacioTrabajo.SUPERVISION ? "Supervisión" : espacioTrabajo.titulo);
        zona.getStyleClass().add("brand-subtitle");
        zona.setTooltip(new Tooltip(espacioTrabajo.titulo));
        VBox titulo = new VBox(2, nombreProducto, zona);
        HBox marcaCompleta = new HBox(12, marca, titulo);
        marcaCompleta.setAlignment(Pos.CENTER_LEFT);

        Label usuario = new Label(actor.nombre());
        usuario.getStyleClass().add("user-label");
        usuario.setMinWidth(0);
        usuario.setTooltip(new Tooltip(actor.nombre() + " · " + actor.rol().nombre()));
        Label rolVisible = new Label(actor.rol().nombre());
        rolVisible.getStyleClass().add("brand-subtitle");
        rolVisible.setMinWidth(0);
        VBox identidad = new VBox(2, usuario, rolVisible);

        Button inicio = new Button("Inicio");
        inicio.getStyleClass().addAll("button-quiet", "top-home");
        inicio.setMinWidth(Region.USE_PREF_SIZE);
        inicio.setOnAction(event -> {
            historialNavegacion.clear();
            navegar(0);
        });

        botonBuscar.getStyleClass().add("button-quiet");
        botonBuscar.setMinWidth(Region.USE_PREF_SIZE);
        botonBuscar.setTooltip(new Tooltip("Buscar funciones autorizadas (Ctrl+K)"));
        botonBuscar.setAccessibleText("Buscar operaciones disponibles. Atajo Control más K.");
        botonBuscar.setOnAction(event -> mostrarDialogoAccesos());

        botonPreferencias.getStyleClass().add("button-quiet");
        botonPreferencias.setMinWidth(Region.USE_PREF_SIZE);
        botonPreferencias.setTooltip(new Tooltip("Tema, densidad y tamaño de texto"));
        botonPreferencias.setAccessibleText("Abrir preferencias visuales");
        botonPreferencias.setOnAction(event -> mostrarDialogoPreferencias());

        botonAyuda.getStyleClass().add("button-quiet");
        botonAyuda.setMinWidth(Region.USE_PREF_SIZE);
        botonAyuda.setTooltip(new Tooltip("Centro de ayuda y tutorial interactivo"));
        botonAyuda.setAccessibleText("Abrir centro de ayuda");
        botonAyuda.setOnAction(event -> mostrarCentroAyuda());

        botonPantallaCompleta.getStyleClass().add("button-quiet");
        botonPantallaCompleta.setMinWidth(Region.USE_PREF_SIZE);
        botonPantallaCompleta.setTooltip(new Tooltip("Alternar pantalla completa (F11)"));
        botonPantallaCompleta.setAccessibleText("Alternar pantalla completa");
        botonPantallaCompleta.setOnAction(event -> alternarPantallaCompleta());

        Button salir = new Button("Cerrar sesión");
        salir.getStyleClass().add("button-quiet");
        salir.setMinWidth(Region.USE_PREF_SIZE);
        salir.setOnAction(event -> salirDeSesion());

        avisos.getStyleClass().add("session-notices");
        avisos.setMinWidth(Region.USE_PREF_SIZE);
        avisos.setTooltip(new Tooltip("Avisos operativos y alertas de la sesión"));
        reiniciarMenuAvisos();

        Region espacio = new Region();
        espacio.setMinWidth(6);
        HBox encabezado = new HBox(
                8,
                marcaCompleta,
                inicio,
                espacio,
                avisos,
                botonBuscar,
                botonPreferencias,
                botonAyuda,
                botonPantallaCompleta,
                identidad,
                salir);
        encabezado.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(espacio, Priority.ALWAYS);
        encabezado.getStyleClass().add("topbar");
        return encabezado;
    }

    private HBox crearBarraEstadoSistema() {
        puntoEstado.getStyleClass().add("status-dot");
        estadoConexionLabel.getStyleClass().add("statusbar-strong");
        ultimaActualizacionLabel.getStyleClass().add("statusbar-text");

        indicadorActividad.setMaxSize(14, 14);
        indicadorActividad.setVisible(false);
        indicadorActividad.managedProperty().bind(indicadorActividad.visibleProperty());
        textoActividad.getStyleClass().add("statusbar-text");
        textoActividad.setVisible(false);
        textoActividad.managedProperty().bind(textoActividad.visibleProperty());

        Label atajos = new Label("Ctrl+K Buscar  ·  F11 Pantalla completa");
        atajos.getStyleClass().add("statusbar-text");

        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox barra = new HBox(
                10,
                puntoEstado,
                estadoConexionLabel,
                new Label("·"),
                ultimaActualizacionLabel,
                indicadorActividad,
                textoActividad,
                espacio,
                atajos);
        barra.getStyleClass().add("system-statusbar");
        return barra;
    }

    private void registrarAtajosTeclado() {
        if (!sesionActiva || getScene() == null) {
            return;
        }
        escenaAtajos = getScene();
        escenaAtajos.getAccelerators().put(ATAJO_BUSQUEDA, this::mostrarDialogoAccesos);
        escenaAtajos.getAccelerators().put(ATAJO_PANTALLA_COMPLETA, this::alternarPantallaCompleta);
    }

    private void alternarPantallaCompleta() {
        stage.setFullScreen(!stage.isFullScreen());
    }

    private void crearBarraModulos() {
        barraModulos.getStyleClass().add("module-navigation");
        barraModulos.managedProperty().bind(barraModulos.visibleProperty());
        barraModulos.setVisible(false);
        List<String> opcionesPermitidas =
                ConsolaSica.opcionesDisponibles(permisos, actor.rol().nombre());
        for (String opcion : opcionesPermitidas) {
            int separador = opcion.indexOf('.');
            int numero = Integer.parseInt(opcion.substring(0, separador));
            String descripcion = opcion.substring(separador + 1).trim();
            opcionesMenu.put(numero, descripcion);
            MenuButton menu = menusModulo.computeIfAbsent(Modulo.deOpcion(numero), modulo -> {
                MenuButton control = new MenuButton(modulo.titulo);
                control.getStyleClass().add("module-menu");
                MenuItem resumen = new MenuItem("Abrir " + modulo.titulo.toLowerCase(Locale.ROOT));
                resumen.setOnAction(event -> abrirModulo(modulo));
                control.getItems().add(resumen);
                barraModulos.getChildren().add(control);
                return control;
            });
            MenuItem item = new MenuItem(descripcion);
            item.setOnAction(event -> navegar(numero));
            menu.getItems().add(item);
        }
        MenuButton menuAcceso = menusModulo.get(Modulo.ACCESO);
        if (menuAcceso != null && puedeUsarCentroIdentificacion()) {
            MenuItem centro = new MenuItem("Centro de identificación (Facial / Carné / QR / Documento)");
            centro.setOnAction(event -> mostrarCentroIdentificacion());
            menuAcceso.getItems().add(1, centro);
        }
    }

    private boolean puedeUsarCentroIdentificacion() {
        return permisos.contains("consultar_persona") && permisos.contains("consultar_visita");
    }

    private void mostrarCentroIdentificacion() {
        if (!puedeUsarCentroIdentificacion()) {
            mostrarError("Tu cuenta no tiene permisos para consultar personas y visitas en el centro de identificación.");
            return;
        }
        opcionEnCurso = 7;
        mostrarEntornoOperativo(Modulo.ACCESO);
        tituloVista.setText("Centro unificado de identificación");
        subtituloVista.setText("Identificación facial asistida (1:1), escaneo de carné, código QR firmado y búsqueda por documento.");
        registrarVistaNavegable("Inicio  ›  Control de acceso  ›  Centro de identificación",
                this::mostrarCentroIdentificacion);

        ScrollPane centro = CentroIdentificacionView.construirCentro(
                stage,
                actor,
                permisos,
                servicios,
                ServicioCamaraSica.porDefecto(),
                () -> configuracionVisual,
                new CentroIdentificacionView.AccionesCentro() {
                    @Override
                    public void abrirHistorial(Persona persona) {
                        mostrarHistorialPersonaAsync(persona);
                    }

                    @Override
                    public void solicitarInvitadoNoAnunciado() {
                        registrarInvitadoNoAnunciadoAsync();
                    }

                    @Override
                    public void solicitarPaseTemporal(Persona trabajador) {
                        registrarPaseTemporalAsync(trabajador);
                    }

                    @Override
                    public void notificarInfo(String mensaje) {
                        mostrarNotificacionInformativa(mensaje);
                    }

                    @Override
                    public void notificarCritica(String mensaje) {
                        mostrarNotificacionCritica(mensaje, null);
                    }

                    @Override
                    public void reportarActividad(String descripcion) {
                        actualizarActividad(descripcion);
                    }
                });
        contenido.getChildren().setAll(centro);
        mostrarNotaEducativaUnica(
                "CENTRO_IDENTIFICACION",
                "Centro de identificación: elige facial 1:1, carné, QR o documento; "
                        + "todos validan acceso vigente y auditoría en MySQL.");
    }

    private void mostrarNotaEducativaUnica(String clave, String texto) {
        try {
            PreferenciasAprendizaje prefs = preferenciasAprendizaje();
            if (prefs.moduloVisitado(actor.id(), clave)) {
                return;
            }
            if (cajaNotificacion.isVisible() && (severidadVisible == SeveridadNotificacion.OPERATIVA
                    || severidadVisible == SeveridadNotificacion.CRITICA)) {
                return;
            }
            prefs.registrarModuloVisitado(actor.id(), clave);
            mostrarBanner(SeveridadNotificacion.EDUCATIVA, texto, null, null, 7);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ignored) {
            // La nota educativa local nunca interrumpe operaciones de acceso.
        }
    }

    private VBox crearPanelPrincipal() {
        VBox panel = new VBox(12);
        panel.getStyleClass().add("workspace");

        botonVolver.getStyleClass().add("breadcrumb-back");
        botonVolver.setOnAction(event -> regresarVistaAnterior());
        etiquetaRuta.getStyleClass().add("breadcrumb-path");
        barraRuta.getStyleClass().add("breadcrumb-bar");
        barraRuta.getChildren().addAll(botonVolver, etiquetaRuta);
        barraRuta.setVisible(false);
        barraRuta.managedProperty().bind(barraRuta.visibleProperty());

        tituloVista.getStyleClass().add("page-title");
        subtituloVista.getStyleClass().add("page-subtitle");
        subtituloVista.setWrapText(true);

        etiquetaTipoNotificacion.getStyleClass().add("notification-tag");
        textoNotificacion.getStyleClass().add("notification-text");
        textoNotificacion.setWrapText(true);
        HBox.setHgrow(textoNotificacion, Priority.ALWAYS);
        botonAccionNotificacion.getStyleClass().add("quick-action-button");
        botonAccionNotificacion.setVisible(false);
        botonAccionNotificacion.managedProperty().bind(botonAccionNotificacion.visibleProperty());
        botonCerrarNotificacion.getStyleClass().add("notification-dismiss");
        botonCerrarNotificacion.setAccessibleText("Ocultar aviso");
        botonCerrarNotificacion.setOnAction(event -> ocultarBannerNotificacion());
        cajaNotificacion.getStyleClass().add("notification-bar-box");
        cajaNotificacion.getChildren().addAll(
                etiquetaTipoNotificacion,
                textoNotificacion,
                botonAccionNotificacion,
                botonCerrarNotificacion);
        cajaNotificacion.setVisible(false);
        cajaNotificacion.managedProperty().bind(cajaNotificacion.visibleProperty());

        resultados.setEditable(false);
        resultados.setWrapText(true);
        resultados.setPromptText("Los resultados de la operación aparecerán aquí.");
        resultados.getStyleClass().add("results-text");
        resultados.setPrefRowCount(8);
        Label detalleResultado = new Label("Detalle de la operación");
        detalleResultado.getStyleClass().add("section-title");
        tarjetaResultado.getStyleClass().add("operation-card");
        tarjetaResultado.getChildren().addAll(detalleResultado, resultados, accionesResultado);
        accionesResultado.visibleProperty().bind(Bindings.isNotEmpty(accionesResultado.getChildren()));
        accionesResultado.managedProperty().bind(accionesResultado.visibleProperty());

        contenido.getStyleClass().add("content-surface");
        contenido.getChildren().add(tarjetaResultado);
        VBox.setVgrow(contenido, Priority.ALWAYS);

        panel.getChildren().addAll(
                barraRuta, tituloVista, subtituloVista, cajaNotificacion, contenido);
        tituloVista.managedProperty().bind(tituloVista.visibleProperty());
        subtituloVista.managedProperty().bind(subtituloVista.visibleProperty());
        return panel;
    }

    private void registrarVistaNavegable(String ruta, Runnable restaurar) {
        if (vistaActualHistorial != null && !Objects.equals(vistaActualHistorial.ruta(), ruta)) {
            historialNavegacion.push(vistaActualHistorial);
            while (historialNavegacion.size() > 15) {
                historialNavegacion.removeLast();
            }
        }
        vistaActualHistorial = new EntradaHistorial(ruta, restaurar);
        etiquetaRuta.setText(ruta);
        boolean mostrarRuta = !"Inicio".equals(ruta);
        barraRuta.setVisible(mostrarRuta);
        botonVolver.setDisable(historialNavegacion.isEmpty() && !mostrarRuta);
    }

    private void regresarVistaAnterior() {
        if (historialNavegacion.isEmpty()) {
            vistaActualHistorial = null;
            ejecutar(0);
            return;
        }
        EntradaHistorial anterior = historialNavegacion.pop();
        vistaActualHistorial = null;
        anterior.restaurar().run();
    }

    private void navegar(int opcion) {
        if (opcion == 0 || opcionesMenu.containsKey(opcion)) {
            if (opcion > 0) {
                try {
                    preferenciasAprendizaje().registrarAccesoReciente(actor.id(), opcion);
                } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
                    System.getLogger(DashboardView.class.getName()).log(
                            System.Logger.Level.WARNING, "No se pudo guardar el acceso reciente", exception);
                }
            }
            ejecutar(opcion);
        }
    }

    private void ejecutar(int opcion) {
        opcionEnCurso = opcion;
        try {
            switch (opcion) {
                case 0 -> mostrarInicioAsync();
                case 1 -> cargarPersonasAsync(null);
                case 2 -> cargarVisitasAsync("Visitas", 2, TODAS_VISITAS, null);
                case 3 -> preRegistrarInvitado();
                case 4 -> cargarVisitasAsync("Solicitudes pendientes", 4, TODAS_VISITAS, null);
                case 5 -> decidirSolicitudAsync(true, null);
                case 6 -> decidirSolicitudAsync(false, null);
                case 7 -> registrarEntrada();
                case 8 -> registrarSalidaAsync(null);
                case 9 -> registrarPaseTemporalAsync(null);
                case 10 -> registrarInvitadoNoAnunciadoAsync();
                case 11 -> registrarIncidenteAsync(null);
                case 12 -> cargarIncidentesAsync(null);
                case 13 -> generarReporteOperativo();
                case 14 -> generarReporteAuditoria();
                case 15 -> cargarEmpresasAsync(null);
                case 16 -> crearEmpresa();
                case 17 -> actualizarEmpresaAsync(null);
                case 18 -> eliminarEmpresaAsync(null);
                case 19 -> cargarUsuariosAsync(null);
                case 20 -> crearUsuarioAsync();
                case 21 -> actualizarUsuarioAsync(null);
                case 22 -> eliminarUsuarioAsync(null);
                case 23 -> crearPersonaAsync();
                case 24 -> actualizarPersonaAsync(null);
                case 25 -> eliminarPersonaAsync(null);
                case 26 -> cambiarEstadoAccesoAsync(null);
                default -> throw new IllegalArgumentException("La opción no existe.");
            }
        } catch (IllegalArgumentException
                | IllegalStateException
                | SecurityException
                | PersistenciaException exception) {
            mostrarError(exception.getMessage());
        }
    }

    private <T> void cargarVistaAsincrona(
            String descripcion,
            Supplier<T> consulta,
            Consumer<T> alCompletar,
            Runnable reintentar) {
        long token = generacionVista.incrementAndGet();
        mostrarEstadoCargando(descripcion);
        actualizarActividad(descripcion);

        Task<T> tarea = new Task<>() {
            @Override
            protected T call() {
                return consulta.get();
            }
        };
        tarea.setOnSucceeded(event -> {
            if (!sesionActiva || generacionVista.get() != token) {
                return;
            }
            actualizarActividad(null);
            actualizarSaludConexion(true, null);
            alCompletar.accept(tarea.getValue());
        });
        tarea.setOnFailed(event -> {
            if (!sesionActiva || generacionVista.get() != token) {
                return;
            }
            actualizarActividad(null);
            Throwable error = tarea.getException();
            if (error instanceof PersistenciaException) {
                actualizarSaludConexion(false, "Sin conexión o error de consulta en MySQL");
                mostrarErrorEnContenido(
                        "No se pudo consultar la base de datos",
                        error.getMessage() + "\nVerifica que MySQL esté disponible e inténtalo nuevamente.",
                        reintentar);
            } else if (error instanceof SecurityException) {
                mostrarErrorEnContenido(
                        "Acceso restringido",
                        error.getMessage(),
                        () -> ejecutar(0));
            } else if (error instanceof IllegalArgumentException || error instanceof IllegalStateException) {
                mostrarErrorEnContenido("Operación no disponible", error.getMessage(), reintentar);
            } else {
                System.getLogger(DashboardView.class.getName()).log(
                        System.Logger.Level.ERROR, "Error inesperado en consulta de vista", error);
                mostrarErrorEnContenido(
                        "Error inesperado",
                        "Ocurrió un problema al cargar la información solicitada.",
                        reintentar);
            }
        });
        Thread hilo = new Thread(tarea, "sica-carga-vista");
        hilo.setDaemon(true);
        hilo.start();
    }

    private <T> void cargarDatosParaDialogo(
            String descripcion, Supplier<T> consulta, Consumer<T> alCompletar) {
        actualizarActividad(descripcion);
        Task<T> tarea = new Task<>() {
            @Override
            protected T call() {
                return consulta.get();
            }
        };
        tarea.setOnSucceeded(event -> {
            if (!sesionActiva) {
                return;
            }
            actualizarActividad(null);
            actualizarSaludConexion(true, null);
            alCompletar.accept(tarea.getValue());
        });
        tarea.setOnFailed(event -> {
            if (!sesionActiva) {
                return;
            }
            actualizarActividad(null);
            Throwable error = tarea.getException();
            if (error instanceof PersistenciaException) {
                actualizarSaludConexion(false, "Error de conexión a MySQL");
            }
            mostrarError(error != null && error.getMessage() != null
                    ? error.getMessage()
                    : "No se pudieron cargar los datos necesarios para el formulario.");
        });
        Thread hilo = new Thread(tarea, "sica-carga-dialogo");
        hilo.setDaemon(true);
        hilo.start();
    }

    private void mostrarEstadoCargando(String mensaje) {
        ProgressIndicator indicador = new ProgressIndicator();
        indicador.setMaxSize(30, 30);
        Label etiqueta = new Label(mensaje);
        etiqueta.getStyleClass().add("help-copy");
        VBox carga = new VBox(10, indicador, etiqueta);
        carga.setAlignment(Pos.CENTER);
        carga.getStyleClass().add("loading-state");
        contenido.getChildren().setAll(carga);
    }

    private void mostrarErrorEnContenido(String titulo, String detalle, Runnable reintentar) {
        VBox tarjeta = ComponentesSica.crearEstadoError(titulo, detalle, reintentar);
        StackPane contenedor = new StackPane(tarjeta);
        contenedor.setAlignment(Pos.CENTER);
        contenido.getChildren().setAll(contenedor);
    }

    private void actualizarActividad(String descripcion) {
        boolean ocupado = descripcion != null && !descripcion.isBlank();
        indicadorActividad.setVisible(ocupado);
        textoActividad.setText(ocupado ? descripcion : "");
        textoActividad.setVisible(ocupado);
    }

    private void actualizarSaludConexion(boolean conectado, String detalleError) {
        puntoEstado.getStyleClass().removeAll("status-dot-warn", "status-dot-error");
        if (conectado) {
            estadoConexionLabel.setText("MySQL conectado");
            ultimaActualizacionLabel.setText("Actualizado " + LocalTime.now().format(HORA_EXACTA));
        } else {
            puntoEstado.getStyleClass().add("status-dot-error");
            estadoConexionLabel.setText(detalleError == null ? "Sin conexión a MySQL" : detalleError);
        }
    }

    // =========================================================================
    // FORMULARIOS DE ALTA CALIDAD (OPCIONES 3, 5-11, 16-18, 20-26)
    // =========================================================================

    private void preRegistrarInvitado() {
        TextField nombre = new TextField();
        nombre.setPromptText("Nombre completo del invitado");
        TextField documento = new TextField();
        documento.setPromptText("Número de documento de identidad");
        TextField foto = new TextField();
        foto.setPromptText("https://… (opcional)");
        SelectorFechaHora fechaHora = new SelectorFechaHora(
                LocalDateTime.now().plusDays(1).withHour(9).withMinute(0).withSecond(0).withNano(0),
                "Fecha y hora programada");
        TextField placa = new TextField();
        placa.setPromptText("Ej. ABC123 (opcional)");

        new FormularioDialogo<Visita>(
                stage, configuracionVisual, "Prerregistrar invitado",
                "La visita quedará aprobada automáticamente bajo tu cuenta anfitriona", "Guardar prerregistro")
                .agregarCampo("Nombre", true, nombre)
                .agregarCampo("Documento", true, documento)
                .agregarCampo("Fecha y hora programada", true, fechaHora)
                .agregarCampo("Placa de vehículo", false, placa)
                .agregarCampo("URL de foto", false, foto)
                .mostrarYEjecutar(
                        () -> {
                            if (nombre.getText().isBlank()) {
                                return ResultadoValidacion.error("El nombre del invitado es obligatorio.", nombre);
                            }
                            if (documento.getText().isBlank()) {
                                return ResultadoValidacion.error("El documento de identidad es obligatorio.", documento);
                            }
                            if (fechaHora.valor() == null) {
                                return ResultadoValidacion.error("Selecciona una fecha y hora válidas.", fechaHora.campoFecha());
                            }
                            return ResultadoValidacion.ok();
                        },
                        () -> {
                            Persona invitado = servicios.personas().crear(
                                    actor,
                                    nuevaPersona(
                                            nombre.getText().trim(),
                                            documento.getText().trim(),
                                            null,
                                            Persona.TipoPersona.INVITADO,
                                            foto.getText()));
                            return servicios.visitas().preRegistrarInvitado(
                                    actor, invitado, fechaHora.valor(), opcional(placa.getText()));
                        },
                        visita -> {
                            mostrarObjeto("Visita prerregistrada y aprobada", visita);
                            mostrarNotificacionInformativa("Visita #" + visita.id() + " prerregistrada para "
                                    + visita.persona().nombre() + ".");
                        },
                        this::actualizarActividad);
    }

    private void decidirSolicitudAsync(boolean aprobar, Visita preseleccionada) {
        if (preseleccionada != null) {
            confirmarYDecidirSolicitud(preseleccionada, aprobar, null);
            return;
        }
        cargarDatosParaDialogo("Cargando solicitudes pendientes…",
                () -> servicios.visitas().buscarPendientesDeAprobacion(actor),
                pendientes -> {
                    if (pendientes.isEmpty()) {
                        mostrarNotificacionInformativa(
                                "No tienes solicitudes pendientes asignadas para decidir.");
                        return;
                    }
                    SelectorBuscable<Visita> selector = new SelectorBuscable<>(
                            pendientes,
                            v -> "#" + v.id() + " · " + v.persona().nombre() + " ("
                                    + v.persona().documentoIdentidad() + ") · "
                                    + v.estado().nombreEnCatalogo(),
                            "Buscar por nombre, documento o ID…",
                            "Selecciona una solicitud pendiente");
                    new FormularioDialogo<Visita>(
                            stage, configuracionVisual,
                            aprobar ? "Aprobar solicitud" : "Rechazar solicitud",
                            "Selecciona explícitamente la solicitud que deseas "
                                    + (aprobar ? "aprobar" : "rechazar"),
                            aprobar ? "Aprobar solicitud" : "Rechazar solicitud")
                            .agregarCampo("Solicitud pendiente", true, selector)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (selector.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error(
                                                    "Debes seleccionar una solicitud pendiente.", selector.combo());
                                        }
                                        Visita elegida = selector.valorSeleccionado();
                                        if (!confirmar((aprobar ? "¿Confirmas aprobar" : "¿Confirmas rechazar")
                                                + " la solicitud #" + elegida.id() + " de "
                                                + elegida.persona().nombre() + "?")) {
                                            return ResultadoValidacion.error("Operación cancelada por el usuario.", selector.combo());
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> procesarSolicitud(selector.valorSeleccionado().id(), aprobar),
                                    visita -> {
                                        mostrarObjeto(aprobar ? "Solicitud aprobada" : "Solicitud rechazada", visita);
                                        mostrarNotificacionInformativa("Solicitud #" + visita.id()
                                                + (aprobar ? " aprobada." : " rechazada."));
                                    },
                                    this::actualizarActividad);
                });
    }

    private void confirmarYDecidirSolicitud(Visita visita, boolean aprobar, Runnable alFinalizar) {
        if (!confirmar((aprobar ? "¿Aprobar" : "¿Rechazar")
                + " la solicitud #" + visita.id() + " de " + visita.persona().nombre() + "?")) {
            return;
        }
        cargarDatosParaDialogo(aprobar ? "Aprobando solicitud…" : "Rechazando solicitud…",
                () -> procesarSolicitud(visita.id(), aprobar),
                decidida -> {
                    mostrarNotificacionInformativa("Solicitud #" + decidida.id()
                            + (aprobar ? " aprobada." : " rechazada."));
                    if (alFinalizar != null) {
                        alFinalizar.run();
                    } else {
                        mostrarObjeto(aprobar ? "Solicitud aprobada" : "Solicitud rechazada", decidida);
                    }
                });
    }

    private Visita procesarSolicitud(int id, boolean aprobar) {
        return aprobar ? servicios.visitas().aprobar(actor, id) : servicios.visitas().rechazar(actor, id);
    }

    private void registrarEntrada() {
        TextField documento = new TextField();
        documento.setPromptText("Ej. ACM-VIS-002");
        Dialog<String> dialogo = new Dialog<>();
        decorarDialogo(dialogo);
        dialogo.setTitle("Verificar acceso por documento");
        dialogo.setHeaderText("Verificar acceso y registrar entrada");
        Label etiqueta = new Label("Documento de identidad *");
        etiqueta.getStyleClass().add("form-label");
        etiqueta.setLabelFor(documento);
        VBox caja = new VBox(8, etiqueta, documento);
        caja.getStyleClass().add("dialog-fields");
        dialogo.getDialogPane().setContent(caja);
        ButtonType buscar = new ButtonType("Verificar acceso", javafx.scene.control.ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(buscar, ButtonType.CANCEL);
        dialogo.setResultConverter(btn -> btn == buscar ? documento.getText().trim() : null);
        dialogo.setOnShown(event -> documento.requestFocus());
        dialogo.showAndWait()
                .filter(doc -> !doc.isBlank())
                .ifPresent(this::verificarEntradaAsync);
    }

    private void verificarEntradaAsync(String documento) {
        if (documento == null || documento.isBlank()) {
            mostrarError("El documento de identidad es obligatorio.");
            return;
        }
        opcionEnCurso = 7;
        record ResultadoVerificacion(Persona persona, List<Visita> aprobadas) {}
        cargarDatosParaDialogo("Verificando acceso de " + documento + "…",
                () -> {
                    Persona persona = servicios.personas().buscarPorDocumentoIdentidad(actor, documento);
                    List<Visita> aprobadas = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO
                            ? servicios.visitas().buscarPorPersona(actor, persona.id()).stream()
                                    .filter(v -> v.estado() == Visita.EstadoVisita.APROBADO)
                                    .sorted(Comparator.comparing(Visita::fechaVisitaProgramada))
                                    .toList()
                            : List.of();
                    return new ResultadoVerificacion(persona, aprobadas);
                },
                res -> procesarResultadoVerificacion(res.persona(), res.aprobadas()));
    }

    private void procesarResultadoVerificacion(Persona persona, List<Visita> aprobadas) {
        String datosPersona = "Persona: " + persona.nombre()
                + "\nDocumento: " + persona.documentoIdentidad()
                + "\nEmpresa: " + nombreEmpresa(persona.empresa())
                + "\nFoto (URL): " + (persona.urlFoto() == null ? "No registrada" : persona.urlFoto())
                + "\nEstado de acceso: " + estadoAcceso(persona);
        if (persona.estadoAcceso() != Persona.EstadoAcceso.ACTIVO) {
            mostrarTexto("Acceso denegado", datosPersona + "\nLa persona tiene prohibido el ingreso.");
            mostrarNotificacionCritica("Acceso denegado para " + persona.nombre()
                    + " (ingreso prohibido).", null);
            return;
        }
        if (aprobadas.isEmpty()) {
            mostrarTexto("Sin visita aprobada",
                    datosPersona + "\nNo hay una visita aprobada vigente para esta persona.");
            return;
        }

        Visita visita;
        if (aprobadas.size() == 1) {
            visita = aprobadas.getFirst();
        } else {
            List<String> opciones = aprobadas.stream()
                    .map(v -> "#" + v.id() + " · " + formatearFechaVisita(v.fechaVisitaProgramada())
                            + " · Anfitrión: " + nombreUsuarioVisita(v.funcionarioAnfitrion()))
                    .toList();
            ChoiceDialog<String> selector = new ChoiceDialog<>(opciones.getFirst(), opciones);
            decorarDialogo(selector);
            selector.setTitle("Seleccionar visita aprobada");
            selector.setHeaderText("Existen varias visitas aprobadas para " + persona.nombre());
            selector.setGraphic(null);
            selector.setContentText("Visita a ingresar:");
            String elegida = selector.showAndWait().orElse(null);
            if (elegida == null) {
                return;
            }
            int idx = opciones.indexOf(elegida);
            visita = aprobadas.get(idx);
        }

        String anfitrion = visita.funcionarioAnfitrion() == null
                ? "No asignado" : visita.funcionarioAnfitrion().nombre();
        mostrarTexto(
                "Verificar acceso",
                datosPersona
                        + "\nAnfitrión: " + anfitrion
                        + "\nFecha programada: " + formatearFechaVisita(visita.fechaVisitaProgramada())
                        + "\nEstado de visita: " + visita.estado().nombreEnCatalogo()
                        + "\nAcceso autorizado.");
        if (confirmar("¿Registrar la entrada de " + persona.nombre() + " (Visita #" + visita.id() + ")?")) {
            Visita objetivo = visita;
            cargarDatosParaDialogo("Registrando entrada…",
                    () -> servicios.visitas().registrarEntrada(actor, objetivo.id()),
                    ingresada -> {
                        mostrarObjeto("Entrada registrada", ingresada);
                        mostrarNotificacionInformativa("Entrada registrada para " + persona.nombre() + ".");
                    });
        }
    }

    private void registrarSalidaAsync(Visita preseleccionada) {
        if (preseleccionada != null) {
            if (!confirmar("¿Registrar la salida de " + preseleccionada.persona().nombre()
                    + " (Visita #" + preseleccionada.id() + ")?")) {
                return;
            }
            cargarDatosParaDialogo("Registrando salida…",
                    () -> servicios.visitas().registrarSalida(actor, preseleccionada.id()),
                    salida -> {
                        mostrarObjeto("Salida registrada", salida);
                        mostrarNotificacionInformativa("Salida registrada para "
                                + salida.persona().nombre() + ".");
                    });
            return;
        }
        if (permisos.contains("consultar_visita")) {
            cargarDatosParaDialogo("Cargando visitas activas…",
                    () -> servicios.visitas().buscarDentro(actor),
                    dentro -> {
                        if (dentro.isEmpty()) {
                            mostrarNotificacionInformativa("No hay personas con ingreso abierto actualmente.");
                            return;
                        }
                        SelectorBuscable<Visita> selector = new SelectorBuscable<>(
                                dentro,
                                v -> "#" + v.id() + " · " + v.persona().nombre() + " ("
                                        + v.persona().documentoIdentidad() + ") · Entrada: "
                                        + formatearFechaVisita(v.fechaEntrada()),
                                "Buscar persona, documento o ID…",
                                "Selecciona una visita dentro del complejo");
                        new FormularioDialogo<Visita>(
                                stage, configuracionVisual, "Registrar salida",
                                "Selecciona el ingreso abierto para registrar la salida", "Registrar salida")
                                .agregarCampo("Visita activa", true, selector)
                                .mostrarYEjecutar(
                                        () -> selector.valorSeleccionado() == null
                                                ? ResultadoValidacion.error("Selecciona una visita activa.", selector.combo())
                                                : ResultadoValidacion.ok(),
                                        () -> servicios.visitas().registrarSalida(actor, selector.valorSeleccionado().id()),
                                        salida -> {
                                            mostrarObjeto("Salida registrada", salida);
                                            mostrarNotificacionInformativa("Salida registrada para "
                                                    + salida.persona().nombre() + ".");
                                        },
                                        this::actualizarActividad);
                    });
        } else {
            TextField idCampo = new TextField();
            idCampo.setPromptText("ID numérico de visita dentro");
            new FormularioDialogo<Visita>(
                    stage, configuracionVisual, "Registrar salida",
                    "Indica el identificador de la visita en estado Dentro", "Registrar salida")
                    .agregarCampo("ID de visita", true, idCampo)
                    .mostrarYEjecutar(
                            () -> validarEnteroPositivo(idCampo, "El ID de visita debe ser un número entero positivo."),
                            () -> servicios.visitas().registrarSalida(actor, Integer.parseInt(idCampo.getText().trim())),
                            salida -> {
                                mostrarObjeto("Salida registrada", salida);
                                mostrarNotificacionInformativa("Salida registrada para visita #" + salida.id() + ".");
                            },
                            this::actualizarActividad);
        }
    }

    private void registrarPaseTemporalAsync(Persona trabajadorPreseleccionado) {
        record DatosPase(List<Persona> trabajadores, List<UsuarioReferencia> anfitriones) {}
        cargarDatosParaDialogo("Cargando trabajadores y funcionarios anfitriones…",
                () -> {
                    List<Persona> trabajadores = permisos.contains("consultar_persona")
                            ? servicios.personas().buscarTodas(actor).stream()
                                    .filter(p -> p.tipoPersona() == Persona.TipoPersona.TRABAJADOR
                                            && p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO)
                                    .sorted(Comparator.comparing(Persona::nombre))
                                    .toList()
                            : List.of();
                    List<UsuarioReferencia> anfitriones = cargarFuncionariosActivos();
                    return new DatosPase(trabajadores, anfitriones);
                },
                datos -> {
                    SelectorBuscable<Persona> selTrabajador = new SelectorBuscable<>(
                            datos.trabajadores(),
                            p -> p.nombre() + " · " + p.documentoIdentidad() + " (" + nombreEmpresa(p.empresa()) + ")",
                            "Buscar trabajador por nombre o documento…",
                            "Selecciona un trabajador activo");
                    if (trabajadorPreseleccionado != null) {
                        datos.trabajadores().stream()
                                .filter(p -> p.id().equals(trabajadorPreseleccionado.id()))
                                .findFirst()
                                .ifPresent(selTrabajador::seleccionar);
                    }
                    SelectorBuscable<UsuarioReferencia> selAnfitrion = new SelectorBuscable<>(
                            datos.anfitriones(),
                            u -> u.nombre() + " (" + u.email() + ")",
                            "Buscar funcionario anfitrión…",
                            "Selecciona el funcionario anfitrión");

                    new FormularioDialogo<Visita>(
                            stage, configuracionVisual, "Pase temporal por olvido de carné",
                            "La solicitud quedará pendiente y solo podrá aprobarse el día de hoy",
                            "Enviar solicitud")
                            .agregarCampo("Trabajador", true, selTrabajador)
                            .agregarCampo("Funcionario anfitrión", true, selAnfitrion)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (selTrabajador.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error(
                                                    "Selecciona un trabajador activo.", selTrabajador.combo());
                                        }
                                        if (selAnfitrion.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error(
                                                    "Selecciona un funcionario anfitrión activo.", selAnfitrion.combo());
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> servicios.visitas().registrarPaseTemporal(
                                            actor, selTrabajador.valorSeleccionado(), selAnfitrion.valorSeleccionado()),
                                    solicitud -> {
                                        notificador.vigilarSolicitud(solicitud.id());
                                        mostrarObjeto("Solicitud de pase temporal", solicitud);
                                        solicitudMostrada = solicitud.id();
                                        mostrarNotificacionInformativa(
                                                "Solicitud de pase temporal #" + solicitud.id() + " enviada al anfitrión.");
                                    },
                                    this::actualizarActividad);
                });
    }

    private void registrarInvitadoNoAnunciadoAsync() {
        cargarDatosParaDialogo("Cargando funcionarios anfitriones…",
                this::cargarFuncionariosActivos,
                anfitriones -> {
                    SelectorBuscable<UsuarioReferencia> selAnfitrion = new SelectorBuscable<>(
                            anfitriones,
                            u -> u.nombre() + " (" + u.email() + ")",
                            "Buscar funcionario anfitrión…",
                            "Selecciona el funcionario anfitrión");
                    TextField nombre = new TextField();
                    nombre.setPromptText("Nombre completo del visitante");
                    TextField documento = new TextField();
                    documento.setPromptText("Documento de identidad");
                    TextField foto = new TextField();
                    foto.setPromptText("URL de foto (opcional)");
                    TextField placa = new TextField();
                    placa.setPromptText("Placa de vehículo (opcional)");

                    new FormularioDialogo<Visita>(
                            stage, configuracionVisual, "Invitado no anunciado",
                            "Se enviará una solicitud pendiente al funcionario anfitrión", "Enviar solicitud")
                            .agregarCampo("Funcionario anfitrión", true, selAnfitrion)
                            .agregarCampo("Nombre del invitado", true, nombre)
                            .agregarCampo("Documento", true, documento)
                            .agregarCampo("Placa de vehículo", false, placa)
                            .agregarCampo("URL de foto", false, foto)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (selAnfitrion.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error(
                                                    "Selecciona el funcionario anfitrión.", selAnfitrion.combo());
                                        }
                                        if (nombre.getText().isBlank()) {
                                            return ResultadoValidacion.error(
                                                    "El nombre del invitado es obligatorio.", nombre);
                                        }
                                        if (documento.getText().isBlank()) {
                                            return ResultadoValidacion.error(
                                                    "El documento de identidad es obligatorio.", documento);
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        Persona invitado = servicios.personas().crear(
                                                actor,
                                                nuevaPersona(
                                                        nombre.getText().trim(),
                                                        documento.getText().trim(),
                                                        null,
                                                        Persona.TipoPersona.INVITADO,
                                                        foto.getText()));
                                        return servicios.visitas().registrarSolicitudNoAnunciada(
                                                actor, invitado, selAnfitrion.valorSeleccionado(),
                                                opcional(placa.getText()));
                                    },
                                    solicitud -> {
                                        notificador.vigilarSolicitud(solicitud.id());
                                        mostrarObjeto("Solicitud enviada", solicitud);
                                        solicitudMostrada = solicitud.id();
                                        mostrarNotificacionInformativa(
                                                "Solicitud #" + solicitud.id() + " enviada a "
                                                        + nombreUsuarioVisita(solicitud.funcionarioAnfitrion()) + ".");
                                    },
                                    this::actualizarActividad);
                });
    }

    private void registrarIncidenteAsync(Visita visitaPreseleccionada) {
        Supplier<List<Visita>> cargarVisitas = () -> permisos.contains("consultar_visita")
                ? servicios.visitas().buscarTodas(actor) : List.of();
        cargarDatosParaDialogo("Preparando formulario de incidente…", cargarVisitas, visitas -> {
            SelectorBuscable<Visita> selVisita = !visitas.isEmpty()
                    ? new SelectorBuscable<>(
                            visitas,
                            v -> "#" + v.id() + " · " + v.persona().nombre() + " ("
                                    + v.persona().documentoIdentidad() + ") · " + v.estado().nombreEnCatalogo(),
                            "Buscar visita por persona, documento o ID…",
                            "Selecciona la visita asociada")
                    : null;
            if (selVisita != null && visitaPreseleccionada != null) {
                visitas.stream().filter(v -> v.id().equals(visitaPreseleccionada.id()))
                        .findFirst().ifPresent(selVisita::seleccionar);
            }
            TextField idVisitaCampo = new TextField(
                    visitaPreseleccionada == null ? "" : visitaPreseleccionada.id().toString());
            idVisitaCampo.setPromptText("ID numérico de la visita");

            TextArea descripcion = new TextArea();
            descripcion.setPromptText("Describe claramente lo sucedido durante la visita…");
            descripcion.setWrapText(true);
            descripcion.setPrefRowCount(4);

            FormularioDialogo<Incidente> form = new FormularioDialogo<>(
                    stage, configuracionVisual, "Registrar incidente de seguridad",
                    "El incidente quedará registrado y auditado de forma inmutable", "Registrar incidente");
            if (selVisita != null) {
                form.agregarCampo("Visita relacionada", true, selVisita);
            } else {
                form.agregarCampo("ID de visita", true, idVisitaCampo);
            }
            form.agregarCampo("Descripción", true, descripcion)
                    .mostrarYEjecutar(
                            () -> {
                                if (selVisita != null && selVisita.valorSeleccionado() == null) {
                                    return ResultadoValidacion.error("Selecciona la visita asociada.", selVisita.combo());
                                }
                                if (selVisita == null) {
                                    ResultadoValidacion r = validarEnteroPositivo(
                                            idVisitaCampo, "El ID de visita debe ser un número entero positivo.");
                                    if (!r.esValido()) {
                                        return r;
                                    }
                                }
                                if (descripcion.getText().isBlank()) {
                                    return ResultadoValidacion.error("La descripción del incidente es obligatoria.", descripcion);
                                }
                                return ResultadoValidacion.ok();
                            },
                            () -> {
                                int visitaId = selVisita != null
                                        ? selVisita.valorSeleccionado().id()
                                        : Integer.parseInt(idVisitaCampo.getText().trim());
                                return servicios.incidentes().registrar(actor, visitaId, descripcion.getText().trim());
                            },
                            incidente -> {
                                mostrarObjeto("Incidente registrado", incidente);
                                mostrarNotificacionInformativa("Incidente #" + incidente.id() + " registrado.");
                            },
                            this::actualizarActividad);
        });
    }

    private void crearEmpresa() {
        TextField nombre = new TextField();
        nombre.setPromptText("Razón social o nombre de la empresa");
        TextField contacto = new TextField();
        contacto.setPromptText("Nombre del contacto principal (opcional)");
        new FormularioDialogo<Empresa>(
                stage, configuracionVisual, "Crear empresa",
                "Registra una nueva empresa vinculada al complejo", "Crear empresa")
                .agregarCampo("Nombre", true, nombre)
                .agregarCampo("Contacto principal", false, contacto)
                .mostrarYEjecutar(
                        () -> nombre.getText().isBlank()
                                ? ResultadoValidacion.error("El nombre de la empresa es obligatorio.", nombre)
                                : ResultadoValidacion.ok(),
                        () -> servicios.empresas().crear(
                                actor, new Empresa(null, nombre.getText().trim(), opcional(contacto.getText()))),
                        empresa -> {
                            mostrarNotificacionInformativa("Empresa «" + empresa.nombre() + "» creada.");
                            if (permisos.contains("consultar_empresa")) {
                                cargarEmpresasAsync(empresa.id());
                            } else {
                                mostrarObjeto("Empresa creada", empresa);
                            }
                        },
                        this::actualizarActividad);
    }

    private void actualizarEmpresaAsync(Empresa preseleccionada) {
        if (preseleccionada != null) {
            mostrarFormularioActualizarEmpresa(preseleccionada);
            return;
        }
        cargarDatosParaDialogo("Cargando empresas…",
                () -> servicios.empresas().buscarTodas(actor),
                empresas -> {
                    if (empresas.isEmpty()) {
                        mostrarNotificacionInformativa("No hay empresas registradas para actualizar.");
                        return;
                    }
                    SelectorBuscable<Empresa> sel = new SelectorBuscable<>(
                            empresas,
                            e -> "#" + e.id() + " · " + e.nombre(),
                            "Buscar empresa…", "Selecciona la empresa a actualizar");
                    TextField nombre = new TextField();
                    TextField contacto = new TextField();
                    sel.combo().valueProperty().addListener((obs, ant, val) -> {
                        if (val != null) {
                            nombre.setText(val.nombre());
                            contacto.setText(val.contactoPrincipal() == null ? "" : val.contactoPrincipal());
                        }
                    });
                    new FormularioDialogo<Empresa>(
                            stage, configuracionVisual, "Actualizar empresa",
                            "Selecciona la empresa y edita sus datos", "Guardar cambios")
                            .agregarCampo("Empresa", true, sel)
                            .agregarCampo("Nombre", true, nombre)
                            .agregarCampo("Contacto principal", false, contacto)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (sel.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona una empresa.", sel.combo());
                                        }
                                        if (nombre.getText().isBlank()) {
                                            return ResultadoValidacion.error("El nombre es obligatorio.", nombre);
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> servicios.empresas().actualizar(
                                            actor, new Empresa(
                                                    sel.valorSeleccionado().id(),
                                                    nombre.getText().trim(),
                                                    opcional(contacto.getText()))),
                                    actualizada -> {
                                        mostrarNotificacionInformativa("Empresa «" + actualizada.nombre() + "» actualizada.");
                                        cargarEmpresasAsync(actualizada.id());
                                    },
                                    this::actualizarActividad);
                });
    }

    private void mostrarFormularioActualizarEmpresa(Empresa empresa) {
        TextField nombre = new TextField(empresa.nombre());
        TextField contacto = new TextField(empresa.contactoPrincipal() == null ? "" : empresa.contactoPrincipal());
        new FormularioDialogo<Empresa>(
                stage, configuracionVisual, "Actualizar empresa #" + empresa.id(),
                "Modifica los datos de la empresa seleccionada", "Guardar cambios")
                .agregarCampo("Nombre", true, nombre)
                .agregarCampo("Contacto principal", false, contacto)
                .mostrarYEjecutar(
                        () -> nombre.getText().isBlank()
                                ? ResultadoValidacion.error("El nombre de la empresa es obligatorio.", nombre)
                                : ResultadoValidacion.ok(),
                        () -> servicios.empresas().actualizar(
                                actor, new Empresa(empresa.id(), nombre.getText().trim(), opcional(contacto.getText()))),
                        actualizada -> {
                            mostrarNotificacionInformativa("Empresa «" + actualizada.nombre() + "» actualizada.");
                            cargarEmpresasAsync(actualizada.id());
                        },
                        this::actualizarActividad);
    }

    private void eliminarEmpresaAsync(Empresa preseleccionada) {
        if (preseleccionada != null) {
            if (!confirmar("¿Eliminar la empresa «" + preseleccionada.nombre() + "» (#" + preseleccionada.id() + ")?")) {
                return;
            }
            cargarDatosParaDialogo("Eliminando empresa…",
                    () -> {
                        servicios.empresas().eliminar(actor, preseleccionada.id());
                        return null;
                    },
                    ignorado -> {
                        mostrarNotificacionInformativa("Empresa «" + preseleccionada.nombre() + "» eliminada.");
                        cargarEmpresasAsync(null);
                    });
            return;
        }
        cargarDatosParaDialogo("Cargando empresas…",
                () -> servicios.empresas().buscarTodas(actor),
                empresas -> {
                    SelectorBuscable<Empresa> sel = new SelectorBuscable<>(
                            empresas, e -> "#" + e.id() + " · " + e.nombre(),
                            "Buscar empresa…", "Selecciona la empresa a eliminar");
                    new FormularioDialogo<Void>(
                            stage, configuracionVisual, "Eliminar empresa",
                            "Esta acción elimina permanentemente la empresa si no tiene personas asociadas",
                            "Eliminar empresa")
                            .agregarCampo("Empresa", true, sel)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (sel.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona una empresa.", sel.combo());
                                        }
                                        if (!confirmar("¿Eliminar la empresa «" + sel.valorSeleccionado().nombre() + "»?")) {
                                            return ResultadoValidacion.error("Eliminación cancelada.", sel.combo());
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        servicios.empresas().eliminar(actor, sel.valorSeleccionado().id());
                                        return null;
                                    },
                                    ignorado -> {
                                        mostrarNotificacionInformativa("La empresa fue eliminada.");
                                        cargarEmpresasAsync(null);
                                    },
                                    this::actualizarActividad);
                });
    }

    private void crearUsuarioAsync() {
        cargarDatosParaDialogo("Cargando roles disponibles…",
                () -> servicios.roles().buscarTodos(),
                roles -> {
                    TextField nombre = new TextField();
                    nombre.setPromptText("Nombre completo");
                    TextField correo = new TextField();
                    correo.setPromptText("usuario@sica.local");
                    PasswordField contrasena = new PasswordField();
                    contrasena.setPromptText("Contraseña inicial");
                    ComboBox<Rol> rolCombo = crearComboRoles(roles, null);

                    new FormularioDialogo<Usuario>(
                            stage, configuracionVisual, "Crear usuario",
                            "La contraseña se almacenará cifrada con BCrypt", "Crear usuario")
                            .agregarCampo("Nombre", true, nombre)
                            .agregarCampo("Correo institucional", true, correo)
                            .agregarCampo("Contraseña inicial", true, contrasena)
                            .agregarCampo("Rol", true, rolCombo)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (nombre.getText().isBlank()) {
                                            return ResultadoValidacion.error("El nombre es obligatorio.", nombre);
                                        }
                                        if (correo.getText().isBlank()) {
                                            return ResultadoValidacion.error("El correo es obligatorio.", correo);
                                        }
                                        if (contrasena.getText().isBlank()) {
                                            return ResultadoValidacion.error("La contraseña inicial es obligatoria.", contrasena);
                                        }
                                        if (rolCombo.getValue() == null) {
                                            return ResultadoValidacion.error("Selecciona un rol.", rolCombo);
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> servicios.usuarios().crear(
                                            actor, nombre.getText().trim(), correo.getText().trim(),
                                            contrasena.getText(), rolCombo.getValue()),
                                    creado -> {
                                        mostrarNotificacionInformativa("Usuario «" + creado.nombre() + "» creado.");
                                        if (permisos.contains("consultar_usuario")) {
                                            cargarUsuariosAsync(creado.id());
                                        } else {
                                            mostrarObjeto("Usuario creado", creado);
                                        }
                                    },
                                    this::actualizarActividad);
                });
    }

    private void actualizarUsuarioAsync(Usuario preseleccionado) {
        record DatosUsuario(List<Usuario> usuarios, List<Rol> roles) {}
        cargarDatosParaDialogo("Cargando usuarios y roles…",
                () -> new DatosUsuario(
                        preseleccionado == null ? servicios.usuarios().buscarTodos(actor) : List.of(preseleccionado),
                        servicios.roles().buscarTodos()),
                datos -> {
                    SelectorBuscable<Usuario> selUsuario = preseleccionado == null
                            ? new SelectorBuscable<>(
                                    datos.usuarios(),
                                    u -> "#" + u.id() + " · " + u.nombre() + " (" + u.email() + ")",
                                    "Buscar usuario…", "Selecciona el usuario")
                            : null;
                    TextField nombre = new TextField(preseleccionado == null ? "" : preseleccionado.nombre());
                    TextField correo = new TextField(preseleccionado == null ? "" : preseleccionado.email());
                    ComboBox<Rol> rolCombo = crearComboRoles(
                            datos.roles(), preseleccionado == null ? null : preseleccionado.rol());
                    ComboBox<String> estado = new ComboBox<>();
                    estado.getItems().addAll("Activo", "Inactivo");
                    estado.setMaxWidth(Double.MAX_VALUE);
                    if (preseleccionado != null) {
                        estado.setValue(preseleccionado.estaActivo() ? "Activo" : "Inactivo");
                    }
                    PasswordField nuevaClave = new PasswordField();
                    nuevaClave.setPromptText("Dejar vacío para conservar la contraseña actual");

                    if (selUsuario != null) {
                        selUsuario.combo().valueProperty().addListener((obs, ant, val) -> {
                            if (val != null) {
                                nombre.setText(val.nombre());
                                correo.setText(val.email());
                                seleccionarRolEnCombo(rolCombo, val.rol());
                                estado.setValue(val.estaActivo() ? "Activo" : "Inactivo");
                            }
                        });
                    }

                    FormularioDialogo<Usuario> form = new FormularioDialogo<>(
                            stage, configuracionVisual,
                            preseleccionado == null ? "Actualizar usuario" : "Actualizar usuario #" + preseleccionado.id(),
                            "Si modificas tu propia cuenta, se cerrará la sesión actual para refrescar credenciales",
                            "Guardar cambios");
                    if (selUsuario != null) {
                        form.agregarCampo("Usuario", true, selUsuario);
                    }
                    form.agregarCampo("Nombre", true, nombre)
                            .agregarCampo("Correo", true, correo)
                            .agregarCampo("Rol", true, rolCombo)
                            .agregarCampo("Estado", true, estado)
                            .agregarCampo("Nueva contraseña", false, nuevaClave)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (selUsuario != null && selUsuario.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona un usuario.", selUsuario.combo());
                                        }
                                        if (nombre.getText().isBlank()) {
                                            return ResultadoValidacion.error("El nombre es obligatorio.", nombre);
                                        }
                                        if (correo.getText().isBlank()) {
                                            return ResultadoValidacion.error("El correo es obligatorio.", correo);
                                        }
                                        if (rolCombo.getValue() == null) {
                                            return ResultadoValidacion.error("Selecciona un rol.", rolCombo);
                                        }
                                        if (estado.getValue() == null) {
                                            return ResultadoValidacion.error("Selecciona el estado de la cuenta.", estado);
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        int id = preseleccionado != null
                                                ? preseleccionado.id() : selUsuario.valorSeleccionado().id();
                                        String clave = nuevaClave.getText().isBlank() ? null : nuevaClave.getText();
                                        return servicios.usuarios().actualizar(
                                                actor, id, nombre.getText().trim(), correo.getText().trim(),
                                                rolCombo.getValue(), "Activo".equals(estado.getValue()), clave);
                                    },
                                    actualizado -> {
                                        if (actualizado.id().equals(actor.id())) {
                                            salirDeSesion();
                                            return;
                                        }
                                        mostrarNotificacionInformativa("Usuario «" + actualizado.nombre() + "» actualizado.");
                                        cargarUsuariosAsync(actualizado.id());
                                    },
                                    this::actualizarActividad);
                });
    }

    private void eliminarUsuarioAsync(Usuario preseleccionado) {
        if (preseleccionado != null) {
            if (!confirmar("¿Eliminar el usuario «" + preseleccionado.nombre() + "» (#" + preseleccionado.id() + ")?")) {
                return;
            }
            cargarDatosParaDialogo("Eliminando usuario…",
                    () -> {
                        servicios.usuarios().eliminar(actor, preseleccionado.id());
                        return null;
                    },
                    ignorado -> {
                        mostrarNotificacionInformativa("Usuario «" + preseleccionado.nombre() + "» eliminado.");
                        cargarUsuariosAsync(null);
                    });
            return;
        }
        cargarDatosParaDialogo("Cargando usuarios…",
                () -> servicios.usuarios().buscarTodos(actor),
                usuarios -> {
                    SelectorBuscable<Usuario> sel = new SelectorBuscable<>(
                            usuarios, u -> "#" + u.id() + " · " + u.nombre() + " (" + u.email() + ")",
                            "Buscar usuario…", "Selecciona el usuario a eliminar");
                    new FormularioDialogo<Void>(
                            stage, configuracionVisual, "Eliminar usuario",
                            "La operación queda registrada en la bitácora de auditoría", "Eliminar usuario")
                            .agregarCampo("Usuario", true, sel)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (sel.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona un usuario.", sel.combo());
                                        }
                                        if (!confirmar("¿Eliminar el usuario «" + sel.valorSeleccionado().nombre() + "»?")) {
                                            return ResultadoValidacion.error("Eliminación cancelada.", sel.combo());
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        servicios.usuarios().eliminar(actor, sel.valorSeleccionado().id());
                                        return null;
                                    },
                                    ignorado -> {
                                        mostrarNotificacionInformativa("El usuario fue eliminado.");
                                        cargarUsuariosAsync(null);
                                    },
                                    this::actualizarActividad);
                });
    }

    private void crearPersonaAsync() {
        Supplier<List<Empresa>> cargarEmpresas = () -> permisos.contains("consultar_empresa")
                ? servicios.empresas().buscarTodas(actor) : List.of();
        cargarDatosParaDialogo("Preparando formulario de persona…", cargarEmpresas, empresas -> {
            ComboBox<String> tipoCombo = new ComboBox<>();
            tipoCombo.getItems().addAll("Trabajador", "Invitado");
            tipoCombo.setPromptText("Selecciona el tipo de persona");
            tipoCombo.setMaxWidth(Double.MAX_VALUE);

            SelectorBuscable<Empresa> selEmpresa = !empresas.isEmpty()
                    ? new SelectorBuscable<>(
                            empresas, e -> e.nombre() + " (#" + e.id() + ")",
                            "Buscar empresa…", "Selecciona una empresa (obligatoria para trabajadores)")
                    : null;
            TextField idEmpresaCampo = new TextField();
            idEmpresaCampo.setPromptText("ID numérico de empresa (obligatorio si es trabajador)");

            TextField nombre = new TextField();
            nombre.setPromptText("Nombre completo");
            TextField documento = new TextField();
            documento.setPromptText("Documento de identidad único");
            TextField foto = new TextField();
            foto.setPromptText("URL de foto (opcional)");

            FormularioDialogo<Persona> form = new FormularioDialogo<Persona>(
                    stage, configuracionVisual, "Registrar persona",
                    "Los trabajadores requieren una empresa asociada", "Registrar persona")
                    .agregarCampo("Tipo de persona", true, tipoCombo)
                    .agregarCampo("Empresa", false, selEmpresa != null ? selEmpresa : idEmpresaCampo)
                    .agregarCampo("Nombre", true, nombre)
                    .agregarCampo("Documento", true, documento)
                    .agregarCampo("URL de foto", false, foto);

            form.mostrarYEjecutar(
                    () -> {
                        if (tipoCombo.getValue() == null) {
                            return ResultadoValidacion.error("Selecciona el tipo de persona.", tipoCombo);
                        }
                        boolean trabajador = "Trabajador".equals(tipoCombo.getValue());
                        if (trabajador && selEmpresa != null && selEmpresa.valorSeleccionado() == null) {
                            return ResultadoValidacion.error(
                                    "Un trabajador debe tener una empresa asignada.", selEmpresa.combo());
                        }
                        if (trabajador && selEmpresa == null) {
                            ResultadoValidacion r = validarEnteroPositivo(
                                    idEmpresaCampo, "Indica un ID de empresa válido para el trabajador.");
                            if (!r.esValido()) {
                                return r;
                            }
                        }
                        if (nombre.getText().isBlank()) {
                            return ResultadoValidacion.error("El nombre es obligatorio.", nombre);
                        }
                        if (documento.getText().isBlank()) {
                            return ResultadoValidacion.error("El documento de identidad es obligatorio.", documento);
                        }
                        return ResultadoValidacion.ok();
                    },
                    () -> {
                        Persona.TipoPersona tipo = "Trabajador".equals(tipoCombo.getValue())
                                ? Persona.TipoPersona.TRABAJADOR : Persona.TipoPersona.INVITADO;
                        Empresa empresa = null;
                        if (tipo == Persona.TipoPersona.TRABAJADOR) {
                            empresa = selEmpresa != null
                                    ? selEmpresa.valorSeleccionado()
                                    : servicios.empresas().buscarPorId(actor, Integer.parseInt(idEmpresaCampo.getText().trim()));
                        } else if (selEmpresa != null && selEmpresa.valorSeleccionado() != null) {
                            empresa = selEmpresa.valorSeleccionado();
                        }
                        return servicios.personas().crear(
                                actor, nuevaPersona(nombre.getText().trim(), documento.getText().trim(),
                                        empresa, tipo, foto.getText()));
                    },
                    creada -> {
                        mostrarNotificacionInformativa("Persona «" + creada.nombre() + "» registrada.");
                        if (permisos.contains("consultar_persona")) {
                            cargarPersonasAsync(creada.id());
                        } else {
                            mostrarObjeto("Persona registrada", creada);
                        }
                    },
                    this::actualizarActividad);
        });
    }

    private void actualizarPersonaAsync(Persona preseleccionada) {
        cargarDatosParaDialogo("Cargando personas…",
                () -> preseleccionada == null ? servicios.personas().buscarTodas(actor) : List.of(preseleccionada),
                personas -> {
                    SelectorBuscable<Persona> selPersona = preseleccionada == null
                            ? new SelectorBuscable<>(
                                    personas,
                                    p -> "#" + p.id() + " · " + p.nombre() + " (" + p.documentoIdentidad() + ")",
                                    "Buscar persona por nombre o documento…", "Selecciona la persona")
                            : null;
                    TextField nombre = new TextField(preseleccionada == null ? "" : preseleccionada.nombre());
                    TextField documento = new TextField(preseleccionada == null ? "" : preseleccionada.documentoIdentidad());
                    TextField foto = new TextField(preseleccionada == null || preseleccionada.urlFoto() == null
                            ? "" : preseleccionada.urlFoto());
                    foto.setPromptText("URL de foto (vacío elimina si se borra, o ingresa nueva URL)");

                    if (selPersona != null) {
                        selPersona.combo().valueProperty().addListener((obs, ant, val) -> {
                            if (val != null) {
                                nombre.setText(val.nombre());
                                documento.setText(val.documentoIdentidad());
                                foto.setText(val.urlFoto() == null ? "" : val.urlFoto());
                            }
                        });
                    }

                    FormularioDialogo<Persona> form = new FormularioDialogo<>(
                            stage, configuracionVisual,
                            preseleccionada == null ? "Actualizar persona" : "Actualizar persona #" + preseleccionada.id(),
                            "Edita los datos de identificación y fotografía", "Guardar cambios");
                    if (selPersona != null) {
                        form.agregarCampo("Persona", true, selPersona);
                    }
                    form.agregarCampo("Nombre", true, nombre)
                            .agregarCampo("Documento", true, documento)
                            .agregarCampo("URL de foto", false, foto)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (selPersona != null && selPersona.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona una persona.", selPersona.combo());
                                        }
                                        if (nombre.getText().isBlank()) {
                                            return ResultadoValidacion.error("El nombre es obligatorio.", nombre);
                                        }
                                        if (documento.getText().isBlank()) {
                                            return ResultadoValidacion.error("El documento es obligatorio.", documento);
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        Persona base = preseleccionada != null
                                                ? preseleccionada : selPersona.valorSeleccionado();
                                        return servicios.personas().actualizar(
                                                actor,
                                                new Persona(
                                                        base.id(),
                                                        nombre.getText().trim(),
                                                        documento.getText().trim(),
                                                        base.empresa(),
                                                        base.tipoPersona(),
                                                        base.estadoAcceso(),
                                                        opcional(foto.getText())));
                                    },
                                    actualizada -> {
                                        mostrarNotificacionInformativa("Persona «" + actualizada.nombre() + "» actualizada.");
                                        cargarPersonasAsync(actualizada.id());
                                    },
                                    this::actualizarActividad);
                });
    }

    private void eliminarPersonaAsync(Persona preseleccionada) {
        if (preseleccionada != null) {
            if (!confirmar("¿Eliminar a «" + preseleccionada.nombre() + "» (" + preseleccionada.documentoIdentidad() + ")?")) {
                return;
            }
            cargarDatosParaDialogo("Eliminando persona…",
                    () -> {
                        servicios.personas().eliminar(actor, preseleccionada.id());
                        return null;
                    },
                    ignorado -> {
                        mostrarNotificacionInformativa("Persona «" + preseleccionada.nombre() + "» eliminada.");
                        cargarPersonasAsync(null);
                    });
            return;
        }
        cargarDatosParaDialogo("Cargando personas…",
                () -> servicios.personas().buscarTodas(actor),
                personas -> {
                    SelectorBuscable<Persona> sel = new SelectorBuscable<>(
                            personas, p -> "#" + p.id() + " · " + p.nombre() + " (" + p.documentoIdentidad() + ")",
                            "Buscar persona…", "Selecciona la persona a eliminar");
                    new FormularioDialogo<Void>(
                            stage, configuracionVisual, "Eliminar persona",
                            "La eliminación requiere que la persona no tenga visitas asociadas", "Eliminar persona")
                            .agregarCampo("Persona", true, sel)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (sel.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona una persona.", sel.combo());
                                        }
                                        if (!confirmar("¿Eliminar a «" + sel.valorSeleccionado().nombre() + "»?")) {
                                            return ResultadoValidacion.error("Eliminación cancelada.", sel.combo());
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        servicios.personas().eliminar(actor, sel.valorSeleccionado().id());
                                        return null;
                                    },
                                    ignorado -> {
                                        mostrarNotificacionInformativa("La persona fue eliminada.");
                                        cargarPersonasAsync(null);
                                    },
                                    this::actualizarActividad);
                });
    }

    private void cambiarEstadoAccesoAsync(Persona preseleccionada) {
        cargarDatosParaDialogo("Cargando personas…",
                () -> preseleccionada == null && permisos.contains("consultar_persona")
                        ? servicios.personas().buscarTodas(actor)
                        : (preseleccionada == null ? List.<Persona>of() : List.of(preseleccionada)),
                personas -> {
                    SelectorBuscable<Persona> sel = preseleccionada == null && !personas.isEmpty()
                            ? new SelectorBuscable<>(
                                    personas,
                                    p -> "#" + p.id() + " · " + p.nombre() + " (" + p.documentoIdentidad()
                                            + ") · " + estadoAcceso(p),
                                    "Buscar persona…", "Selecciona la persona")
                            : null;
                    TextField idCampo = new TextField();
                    idCampo.setPromptText("ID numérico de persona");
                    ComboBox<String> estadoCombo = new ComboBox<>();
                    estadoCombo.getItems().addAll("Activo", "Prohibición de ingreso");
                    estadoCombo.setPromptText("Selecciona el nuevo estado de acceso");
                    estadoCombo.setMaxWidth(Double.MAX_VALUE);

                    FormularioDialogo<Persona> form = new FormularioDialogo<>(
                            stage, configuracionVisual,
                            preseleccionada == null
                                    ? "Cambiar estado de acceso"
                                    : "Estado de acceso · " + preseleccionada.nombre(),
                            "Restringir el acceso bloquea aprobaciones e ingresos en portería",
                            "Aplicar cambio");
                    if (sel != null) {
                        form.agregarCampo("Persona", true, sel);
                    } else if (preseleccionada == null) {
                        form.agregarCampo("ID de persona", true, idCampo);
                    }
                    form.agregarCampo("Nuevo estado", true, estadoCombo)
                            .mostrarYEjecutar(
                                    () -> {
                                        if (sel != null && sel.valorSeleccionado() == null) {
                                            return ResultadoValidacion.error("Selecciona una persona.", sel.combo());
                                        }
                                        if (sel == null && preseleccionada == null) {
                                            ResultadoValidacion r = validarEnteroPositivo(
                                                    idCampo, "Indica un ID de persona válido.");
                                            if (!r.esValido()) {
                                                return r;
                                            }
                                        }
                                        if (estadoCombo.getValue() == null) {
                                            return ResultadoValidacion.error("Selecciona el nuevo estado.", estadoCombo);
                                        }
                                        return ResultadoValidacion.ok();
                                    },
                                    () -> {
                                        int id = preseleccionada != null
                                                ? preseleccionada.id()
                                                : (sel != null ? sel.valorSeleccionado().id()
                                                        : Integer.parseInt(idCampo.getText().trim()));
                                        Persona.EstadoAcceso nuevo = "Activo".equals(estadoCombo.getValue())
                                                ? Persona.EstadoAcceso.ACTIVO
                                                : Persona.EstadoAcceso.CON_PROHIBICION_INGRESO;
                                        return servicios.personas().cambiarEstadoAcceso(actor, id, nuevo);
                                    },
                                    actualizada -> {
                                        mostrarNotificacionInformativa("Estado de acceso de «" + actualizada.nombre()
                                                + "» cambiado a " + estadoAcceso(actualizada) + ".");
                                        if (permisos.contains("consultar_persona")) {
                                            cargarPersonasAsync(actualizada.id());
                                        } else {
                                            mostrarObjeto("Estado de acceso actualizado", actualizada);
                                        }
                                    },
                                    this::actualizarActividad);
                });
    }

    private List<UsuarioReferencia> cargarFuncionariosActivos() {
        return servicios.repositorioUsuarios().buscarTodos().stream()
                .filter(u -> u.estaActivo() && u.rol() != null
                        && "Funcionario de Empresa".equals(u.rol().nombre()))
                .map(UsuarioReferencia::desdeUsuario)
                .sorted(Comparator.comparing(UsuarioReferencia::nombre))
                .toList();
    }

    private ComboBox<Rol> crearComboRoles(List<Rol> roles, Rol inicial) {
        ComboBox<Rol> combo = new ComboBox<>();
        combo.setPromptText("Selecciona un rol");
        combo.setMaxWidth(Double.MAX_VALUE);
        combo.getItems().setAll(roles);
        combo.setCellFactory(list -> new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Rol item, boolean vacia) {
                super.updateItem(item, vacia);
                setText(vacia || item == null ? null : item.nombre());
            }
        });
        combo.setButtonCell(new javafx.scene.control.ListCell<>() {
            @Override
            protected void updateItem(Rol item, boolean vacia) {
                super.updateItem(item, vacia);
                setText(vacia || item == null ? null : item.nombre());
            }
        });
        if (inicial != null) {
            seleccionarRolEnCombo(combo, inicial);
        }
        return combo;
    }

    private void seleccionarRolEnCombo(ComboBox<Rol> combo, Rol objetivo) {
        combo.getItems().stream()
                .filter(r -> Objects.equals(r.id(), objetivo.id()) || r.nombre().equals(objetivo.nombre()))
                .findFirst()
                .ifPresent(combo::setValue);
    }

    private ResultadoValidacion validarEnteroPositivo(TextField campo, String mensajeError) {
        try {
            int valor = Integer.parseInt(campo.getText().trim());
            if (valor <= 0) {
                return ResultadoValidacion.error(mensajeError, campo);
            }
            return ResultadoValidacion.ok();
        } catch (NumberFormatException exception) {
            return ResultadoValidacion.error(mensajeError, campo);
        }
    }

    // =========================================================================
    // TABLAS PROFESIONALES UNIFICADAS (PERSONAS, VISITAS, INCIDENTES, ETC.)
    // =========================================================================

    private void cargarPersonasAsync(Integer resaltarId) {
        opcionEnCurso = 1;
        mostrarEntornoOperativo(Modulo.ACCESO);
        tituloVista.setText("Personas");
        subtituloVista.setText("Consulta, filtra, ordena y gestiona los registros de personas según tus permisos.");
        registrarVistaNavegable("Inicio  ›  Control de acceso  ›  Personas", () -> cargarPersonasAsync(null));
        cargarVistaAsincrona("Consultando personas…",
                () -> servicios.personas().buscarTodas(actor),
                personas -> mostrarTablaPersonas(personas, resaltarId),
                () -> cargarPersonasAsync(resaltarId));
    }

    private void mostrarTablaPersonas(List<Persona> personas, Integer resaltarId) {
        TablaPaginada<Persona> tabla = new TablaPaginada<>(
                personas,
                this::detallePersona,
                Persona::id,
                List.of(
                        ComponentesSica.columnaNumerica("ID", 54, p -> p.id().toString()),
                        ComponentesSica.columna("Nombre", 160, Persona::nombre),
                        ComponentesSica.columna("Documento", 120, Persona::documentoIdentidad),
                        ComponentesSica.columna("Empresa", 145, p -> nombreEmpresa(p.empresa())),
                        ComponentesSica.columna("Tipo", 95, this::tipoPersona),
                        ComponentesSica.columnaEstado(
                                "Acceso", 145, this::estadoAcceso,
                                p -> p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO
                                        ? "status-success" : "status-danger",
                                p -> p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO
                                        ? "Habilitado para ingresar con visita aprobada."
                                        : "Ingreso prohibido por seguridad.")),
                "persona",
                "personas");

        ComboBox<String> filtroTipo = new ComboBox<>();
        filtroTipo.getItems().addAll("Todos los tipos", "Trabajador", "Invitado");
        filtroTipo.setValue("Todos los tipos");
        filtroTipo.setAccessibleText("Filtrar personas por tipo");

        ComboBox<String> filtroAcceso = new ComboBox<>();
        filtroAcceso.getItems().addAll("Todos los accesos", "Activo", "Ingreso prohibido");
        filtroAcceso.setValue("Todos los accesos");
        filtroAcceso.setAccessibleText("Filtrar personas por estado de acceso");

        Runnable actualizarFiltro = () -> tabla.establecerFiltroExtra(p ->
                ("Todos los tipos".equals(filtroTipo.getValue()) || tipoPersona(p).equals(filtroTipo.getValue()))
                        && ("Todos los accesos".equals(filtroAcceso.getValue())
                                || estadoAcceso(p).equals(filtroAcceso.getValue())));
        filtroTipo.valueProperty().addListener((obs, a, b) -> actualizarFiltro.run());
        filtroAcceso.valueProperty().addListener((obs, a, b) -> actualizarFiltro.run());

        Button limpiar = crearBotonSecundario("Limpiar", () -> {
            tabla.campoBusqueda().clear();
            filtroTipo.setValue("Todos los tipos");
            filtroAcceso.setValue("Todos los accesos");
        });
        Button actualizar = crearBotonSecundario("Actualizar", () ->
                cargarDatosParaDialogo("Actualizando personas…",
                        () -> servicios.personas().buscarTodas(actor),
                        tabla::actualizarDatos));

        tabla.agregarFiltroControl(filtroTipo);
        tabla.agregarFiltroControl(filtroAcceso);
        tabla.agregarFiltroControl(limpiar);
        tabla.agregarFiltroControl(actualizar);

        if (ultimoFiltroPersonas != null) {
            tabla.campoBusqueda().setText(ultimoFiltroPersonas.texto());
            filtroTipo.setValue(ultimoFiltroPersonas.tipo());
            filtroAcceso.setValue(ultimoFiltroPersonas.acceso());
            tabla.irAPagina(ultimoFiltroPersonas.pagina());
            tabla.seleccionarPorClave(ultimoFiltroPersonas.claveSeleccion());
            ultimoFiltroPersonas = null;
        }
        if (resaltarId != null) {
            tabla.resaltarClave(resaltarId, configuracionVisual.animacionesSuaves());
        }

        if (permisos.contains("consultar_visita")) {
            Button historial = crearBotonSecundario("Ver historial", () -> {
                Persona sel = tabla.tabla().getSelectionModel().getSelectedItem();
                if (sel != null) {
                    ultimoFiltroPersonas = new FiltroPersonasEstado(
                            tabla.campoBusqueda().getText(),
                            filtroTipo.getValue(),
                            filtroAcceso.getValue(),
                            tabla.claveSeleccionada(),
                            tabla.paginaActual());
                    mostrarHistorialPersonaAsync(sel);
                }
            });
            historial.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
            tabla.agregarAccionContextual(historial);
        }
        Button carne = crearBotonSecundario("Ver carné digital", () -> {
            Persona sel = tabla.tabla().getSelectionModel().getSelectedItem();
            if (sel != null) {
                CentroIdentificacionView.mostrarCarneDigital(stage, configuracionVisual, sel);
            }
        });
        carne.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
        tabla.agregarAccionContextual(carne);
        if (opcionesMenu.containsKey(23)) {
            tabla.agregarAccionContextual(crearBotonSecundario("+ Registrar persona", this::crearPersonaAsync));
        }
        if (opcionesMenu.containsKey(24)) {
            Button editar = crearBotonSecundario("Actualizar selección", () -> {
                Persona sel = tabla.tabla().getSelectionModel().getSelectedItem();
                if (sel != null) {
                    actualizarPersonaAsync(sel);
                }
            });
            editar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
            tabla.agregarAccionContextual(editar);
        }
        if (opcionesMenu.containsKey(26)) {
            Button estado = crearBotonSecundario("Cambiar acceso", () -> {
                Persona sel = tabla.tabla().getSelectionModel().getSelectedItem();
                if (sel != null) {
                    cambiarEstadoAccesoAsync(sel);
                }
            });
            estado.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
            tabla.agregarAccionContextual(estado);
        }
        if (opcionesMenu.containsKey(9)) {
            Button pase = crearBotonSecundario("Pase temporal", () -> {
                Persona sel = tabla.tabla().getSelectionModel().getSelectedItem();
                if (sel != null) {
                    registrarPaseTemporalAsync(sel);
                }
            });
            pase.disableProperty().bind(Bindings.createBooleanBinding(() -> {
                Persona p = tabla.tabla().getSelectionModel().getSelectedItem();
                return p == null || p.tipoPersona() != Persona.TipoPersona.TRABAJADOR
                        || p.estadoAcceso() != Persona.EstadoAcceso.ACTIVO;
            }, tabla.tabla().getSelectionModel().selectedItemProperty()));
            tabla.agregarAccionContextual(pase);
        }
        if (opcionesMenu.containsKey(25)) {
            Button eliminar = crearBotonSecundario("Eliminar", () -> {
                Persona sel = tabla.tabla().getSelectionModel().getSelectedItem();
                if (sel != null) {
                    eliminarPersonaAsync(sel);
                }
            });
            eliminar.getStyleClass().add("action-reject");
            eliminar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
            tabla.agregarAccionContextual(eliminar);
        }

        contenido.getChildren().setAll(tabla);
    }

    private void mostrarHistorialPersonaAsync(Persona persona) {
        mostrarEntornoOperativo(Modulo.ACCESO);
        tituloVista.setText("Historial de " + persona.nombre());
        subtituloVista.setText("Consulta detallada de visitas, presencia actual e incidentes autorizados.");
        registrarVistaNavegable("Inicio  ›  Control de acceso  ›  Personas  ›  " + persona.nombre(),
                () -> mostrarHistorialPersonaAsync(persona));

        record DatosHistorial(List<Visita> visitas, List<Incidente> incidentes) {}
        cargarVistaAsincrona("Cargando historial de " + persona.nombre() + "…",
                () -> {
                    List<Visita> visitas = servicios.visitas().buscarPorPersona(actor, persona.id()).stream()
                            .sorted(Comparator.comparing(Visita::fechaVisitaProgramada).reversed()).toList();
                    List<Incidente> incidentes = permisos.contains("consultar_incidente")
                            ? servicios.incidentes().buscarTodos(actor).stream()
                                    .filter(i -> i.visita().persona().id().equals(persona.id()))
                                    .sorted(Comparator.comparing(Incidente::fecha).reversed()).toList()
                            : List.of();
                    return new DatosHistorial(visitas, incidentes);
                },
                datos -> {
                    boolean dentro = datos.visitas().stream()
                            .anyMatch(v -> v.estado() == Visita.EstadoVisita.DENTRO);
                    Label resumen = new Label(detallePersona(persona)
                            + "\nPresencia actual: " + (dentro ? "Dentro del complejo" : "Fuera del complejo"));
                    resumen.getStyleClass().add("person-history-summary");
                    resumen.setWrapText(true);
                    resumen.setMaxWidth(Double.MAX_VALUE);
                    resumen.setMinHeight(Region.USE_PREF_SIZE);

                    TabPane secciones = new TabPane(
                            new Tab("Visitas (" + datos.visitas().size() + ")",
                                    crearTablaVisitas(datos.visitas(), null, TODAS_VISITAS, null)));
                    if (permisos.contains("consultar_incidente")) {
                        secciones.getTabs().add(new Tab(
                                "Incidentes (" + datos.incidentes().size() + ")",
                                crearTablaIncidentes(datos.incidentes(), false, null)));
                    }
                    secciones.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
                    secciones.getStyleClass().add("report-tabs");
                    VBox.setVgrow(secciones, Priority.ALWAYS);

                    VBox panel = new VBox(10, resumen, secciones);
                    contenido.getChildren().setAll(panel);
                },
                () -> mostrarHistorialPersonaAsync(persona));
    }

    private void cargarVisitasAsync(String titulo, int opcionRecarga, String filtroInicial, Integer resaltarId) {
        opcionEnCurso = opcionRecarga;
        mostrarEntornoOperativo(Modulo.ACCESO);
        tituloVista.setText(titulo);
        subtituloVista.setText(opcionRecarga == 4
                ? "Selecciona una solicitud asignada a tu cuenta para aprobarla o rechazarla."
                : "Busca, filtra por estado o fechas, ordena columnas y gestiona visitas autorizadas.");
        registrarVistaNavegable("Inicio  ›  Control de acceso  ›  " + titulo,
                () -> cargarVisitasAsync(titulo, opcionRecarga, filtroInicial, null));

        cargarVistaAsincrona("Consultando " + titulo.toLowerCase(Locale.ROOT) + "…",
                () -> opcionRecarga == 4
                        ? servicios.visitas().buscarPendientesDeAprobacion(actor)
                        : servicios.visitas().buscarTodas(actor),
                visitas -> {
                    if (opcionRecarga == 4 && visitas.isEmpty()) {
                        subtituloVista.setText(
                                "No tienes solicitudes pendientes asignadas como anfitrión. "
                                        + "Inicio resume las visitas que tu rol puede consultar.");
                    }
                    contenido.getChildren().setAll(
                            crearTablaVisitas(visitas, opcionRecarga, filtroInicial, resaltarId));
                },
                () -> cargarVisitasAsync(titulo, opcionRecarga, filtroInicial, resaltarId));
    }

    private TablaPaginada<Visita> crearTablaVisitas(
            List<Visita> visitas, Integer opcionRecarga, String filtroInicial, Integer resaltarId) {
        TablaPaginada<Visita> tabla = new TablaPaginada<>(
                visitas,
                this::detalleVisita,
                Visita::id,
                List.of(
                        ComponentesSica.columnaNumerica("ID", 52, v -> v.id().toString()),
                        ComponentesSica.columna("Persona", 145, v -> v.persona().nombre()),
                        ComponentesSica.columna("Documento", 115, v -> v.persona().documentoIdentidad()),
                        ComponentesSica.columna("Fecha programada", 130, v -> formatearFechaVisita(v.fechaVisitaProgramada())),
                        ComponentesSica.columna("Entrada", 125, v -> formatearFechaVisita(v.fechaEntrada())),
                        ComponentesSica.columnaEstado(
                                "Estado", 215,
                                v -> v.estado().nombreEnCatalogo(),
                                v -> estiloEstado(v.estado()),
                                v -> descripcionEstado(v.estado()))),
                "visita",
                "visitas");

        tabla.campoBusqueda().setPromptText("Nombre, doc., empresa o placa…");
        DatePicker desde = filtroFecha("Desde", "Fecha programada desde");
        DatePicker hasta = filtroFecha("Hasta", "Fecha programada hasta");
        ComboBox<String> estado = new ComboBox<>();
        estado.setAccessibleText("Filtrar visitas por estado o movimiento");
        estado.setPrefWidth(210);
        estado.getItems().addAll(TODAS_VISITAS, VISITAS_PENDIENTES, ENTRADAS_HOY, SALIDAS_HOY);
        for (Visita.EstadoVisita opcion : Visita.EstadoVisita.values()) {
            estado.getItems().add(opcion.nombreEnCatalogo());
        }

        Runnable aplicar = () -> {
            LocalDate hoy = LocalDate.now();
            LocalDate inicio = desde.getValue();
            LocalDate fin = hasta.getValue();
            String filtroEstado = estado.getValue() == null ? TODAS_VISITAS : estado.getValue();
            tabla.establecerFiltroExtra(v ->
                    coincideFiltroVisita(v, filtroEstado, hoy)
                            && (inicio == null || !v.fechaVisitaProgramada().toLocalDate().isBefore(inicio))
                            && (fin == null || !v.fechaVisitaProgramada().toLocalDate().isAfter(fin)));
        };
        estado.valueProperty().addListener((obs, a, b) -> aplicar.run());
        desde.valueProperty().addListener((obs, a, b) -> aplicar.run());
        hasta.valueProperty().addListener((obs, a, b) -> aplicar.run());
        estado.setValue(filtroInicial == null ? TODAS_VISITAS : filtroInicial);

        tabla.configurarPlaceholder(() -> {
            if (desde.getValue() != null && hasta.getValue() != null && hasta.getValue().isBefore(desde.getValue())) {
                return "La fecha final debe ser igual o posterior a la inicial.";
            }
            if (tabla.origen().isEmpty()) {
                return Integer.valueOf(4).equals(opcionRecarga)
                        ? "No tienes solicitudes pendientes de aprobación."
                        : "No hay visitas registradas para mostrar.";
            }
            return "Ninguna visita coincide con los filtros seleccionados.";
        });

        Button limpiar = crearBotonSecundario("Limpiar filtros", () -> {
            tabla.campoBusqueda().clear();
            estado.setValue(TODAS_VISITAS);
            desde.setValue(null);
            hasta.setValue(null);
        });
        tabla.agregarFiltroControl(estado);
        tabla.agregarFiltroControl(desde);
        tabla.agregarFiltroControl(hasta);
        tabla.agregarFiltroControl(limpiar);

        if (opcionRecarga != null) {
            boolean bandeja = opcionRecarga == 4;
            Button actualizar = crearBotonSecundario("Actualizar", () ->
                    cargarDatosParaDialogo("Actualizando visitas…",
                            () -> bandeja
                                    ? servicios.visitas().buscarPendientesDeAprobacion(actor)
                                    : servicios.visitas().buscarTodas(actor),
                            tabla::actualizarDatos));
            tabla.agregarFiltroControl(actualizar);
        }

        if (Integer.valueOf(4).equals(opcionRecarga)) {
            if (opcionesMenu.containsKey(5)) {
                Button aprobar = crearBotonSecundario("Aprobar selección", () -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    if (v != null) {
                        confirmarYDecidirSolicitud(v, true, () -> tabla.origen().remove(v));
                    }
                });
                aprobar.getStyleClass().add("action-approve");
                aprobar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                tabla.agregarAccionContextual(aprobar);
            }
            if (opcionesMenu.containsKey(6)) {
                Button rechazar = crearBotonSecundario("Rechazar selección", () -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    if (v != null) {
                        confirmarYDecidirSolicitud(v, false, () -> tabla.origen().remove(v));
                    }
                });
                rechazar.getStyleClass().add("action-reject");
                rechazar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                tabla.agregarAccionContextual(rechazar);
            }
        } else {
            if (opcionesMenu.containsKey(7)) {
                Button entrada = crearBotonSecundario("Verificar y registrar entrada", () -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    if (v != null) {
                        verificarEntradaAsync(v.persona().documentoIdentidad());
                    }
                });
                entrada.getStyleClass().add("action-entry");
                entrada.disableProperty().bind(Bindings.createBooleanBinding(() -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    return v == null || v.estado() != Visita.EstadoVisita.APROBADO;
                }, tabla.tabla().getSelectionModel().selectedItemProperty()));
                tabla.agregarAccionContextual(entrada);
            }
            if (opcionesMenu.containsKey(8)) {
                Button salida = crearBotonSecundario("Registrar salida", () -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    if (v != null) {
                        registrarSalidaAsync(v);
                    }
                });
                salida.getStyleClass().add("action-exit");
                salida.disableProperty().bind(Bindings.createBooleanBinding(() -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    return v == null || v.estado() != Visita.EstadoVisita.DENTRO;
                }, tabla.tabla().getSelectionModel().selectedItemProperty()));
                tabla.agregarAccionContextual(salida);
            }
            if (opcionesMenu.containsKey(11)) {
                Button incidente = crearBotonSecundario("Reportar incidente", () -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    if (v != null) {
                        registrarIncidenteAsync(v);
                    }
                });
                incidente.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                tabla.agregarAccionContextual(incidente);
            }
            if (opcionesMenu.containsKey(2)) {
                Button verQr = crearBotonSecundario("Ver credencial QR", () -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    if (v != null) {
                        CentroIdentificacionView.mostrarCredencialQrVisita(
                                stage, configuracionVisual, v, servicios.credencialesQr());
                    }
                });
                verQr.disableProperty().bind(Bindings.createBooleanBinding(() -> {
                    Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
                    return v == null || v.estado() != Visita.EstadoVisita.APROBADO;
                }, tabla.tabla().getSelectionModel().selectedItemProperty()));
                tabla.agregarAccionContextual(verQr);
                tabla.agregarAccionContextual(crearAccesoOcupacion("Ocupación registrada"));
            }
        }

        if (resaltarId != null) {
            tabla.resaltarClave(resaltarId, configuracionVisual.animacionesSuaves());
        }
        return tabla;
    }

    private void cargarIncidentesAsync(Integer resaltarId) {
        opcionEnCurso = 12;
        mostrarEntornoOperativo(Modulo.INCIDENTES);
        tituloVista.setText("Incidentes");
        subtituloVista.setText("Historial de novedades de seguridad reportadas en las visitas.");
        registrarVistaNavegable("Inicio  ›  Incidentes  ›  Consultar incidentes", () -> cargarIncidentesAsync(null));
        cargarVistaAsincrona("Consultando incidentes…",
                () -> servicios.incidentes().buscarTodos(actor),
                incidentes -> contenido.getChildren().setAll(crearTablaIncidentes(incidentes, true, resaltarId)),
                () -> cargarIncidentesAsync(resaltarId));
    }

    private TablaPaginada<Incidente> crearTablaIncidentes(
            List<Incidente> incidentes, boolean conAcciones, Integer resaltarId) {
        TablaPaginada<Incidente> tabla = new TablaPaginada<>(
                incidentes,
                this::detalleIncidente,
                Incidente::id,
                List.of(
                        ComponentesSica.columnaNumerica("ID", 52, i -> i.id().toString()),
                        ComponentesSica.columna("Persona", 145, i -> i.visita().persona().nombre()),
                        ComponentesSica.columna("Fecha", 135, i -> formatearFechaVisita(i.fecha())),
                        ComponentesSica.columna("Reportado por", 135, i -> nombreUsuarioVisita(i.reportadoPor())),
                        ComponentesSica.columna("Descripción", 230, Incidente::descripcion)),
                "incidente",
                "incidentes");
        if (conAcciones) {
            tabla.agregarFiltroControl(crearBotonSecundario("Actualizar", () ->
                    cargarDatosParaDialogo("Actualizando incidentes…",
                            () -> servicios.incidentes().buscarTodos(actor),
                            tabla::actualizarDatos)));
            if (opcionesMenu.containsKey(11)) {
                tabla.agregarAccionContextual(crearBotonSecundario("+ Registrar incidente",
                        () -> registrarIncidenteAsync(null)));
            }
        }
        if (resaltarId != null) {
            tabla.resaltarClave(resaltarId, configuracionVisual.animacionesSuaves());
        }
        return tabla;
    }

    private void cargarEmpresasAsync(Integer resaltarId) {
        opcionEnCurso = 15;
        mostrarEntornoOperativo(Modulo.ADMINISTRACION);
        tituloVista.setText("Empresas");
        subtituloVista.setText("Directorio de empresas vinculadas a Zona Acme.");
        registrarVistaNavegable("Inicio  ›  Administración  ›  Empresas", () -> cargarEmpresasAsync(null));
        cargarVistaAsincrona("Consultando empresas…",
                () -> servicios.empresas().buscarTodas(actor),
                empresas -> {
                    TablaPaginada<Empresa> tabla = new TablaPaginada<>(
                            empresas,
                            this::detalleEmpresa,
                            Empresa::id,
                            List.of(
                                    ComponentesSica.columnaNumerica("ID", 54, e -> e.id().toString()),
                                    ComponentesSica.columna("Empresa", 260, Empresa::nombre),
                                    ComponentesSica.columna("Contacto principal", 230, e -> valorVisible(e.contactoPrincipal()))),
                            "empresa",
                            "empresas");
                    tabla.agregarFiltroControl(crearBotonSecundario("Actualizar", () ->
                            cargarDatosParaDialogo("Actualizando empresas…",
                                    () -> servicios.empresas().buscarTodas(actor),
                                    tabla::actualizarDatos)));
                    if (opcionesMenu.containsKey(16)) {
                        tabla.agregarAccionContextual(crearBotonSecundario("+ Crear empresa", this::crearEmpresa));
                    }
                    if (opcionesMenu.containsKey(17)) {
                        Button editar = crearBotonSecundario("Actualizar selección", () -> {
                            Empresa sel = tabla.tabla().getSelectionModel().getSelectedItem();
                            if (sel != null) {
                                actualizarEmpresaAsync(sel);
                            }
                        });
                        editar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                        tabla.agregarAccionContextual(editar);
                    }
                    if (opcionesMenu.containsKey(18)) {
                        Button eliminar = crearBotonSecundario("Eliminar selección", () -> {
                            Empresa sel = tabla.tabla().getSelectionModel().getSelectedItem();
                            if (sel != null) {
                                eliminarEmpresaAsync(sel);
                            }
                        });
                        eliminar.getStyleClass().add("action-reject");
                        eliminar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                        tabla.agregarAccionContextual(eliminar);
                    }
                    if (resaltarId != null) {
                        tabla.resaltarClave(resaltarId, configuracionVisual.animacionesSuaves());
                    }
                    contenido.getChildren().setAll(tabla);
                },
                () -> cargarEmpresasAsync(resaltarId));
    }

    private void cargarUsuariosAsync(Integer resaltarId) {
        opcionEnCurso = 19;
        mostrarEntornoOperativo(Modulo.ADMINISTRACION);
        tituloVista.setText("Usuarios");
        subtituloVista.setText("Cuentas institucionales, roles y estado de actividad.");
        registrarVistaNavegable("Inicio  ›  Administración  ›  Usuarios", () -> cargarUsuariosAsync(null));
        cargarVistaAsincrona("Consultando usuarios…",
                () -> servicios.usuarios().buscarTodos(actor),
                usuarios -> {
                    TablaPaginada<Usuario> tabla = new TablaPaginada<>(
                            usuarios,
                            this::detalleUsuario,
                            Usuario::id,
                            List.of(
                                    ComponentesSica.columnaNumerica("ID", 52, u -> u.id().toString()),
                                    ComponentesSica.columna("Nombre", 160, Usuario::nombre),
                                    ComponentesSica.columna("Correo", 180, Usuario::email),
                                    ComponentesSica.columna("Rol", 165, u -> u.rol().nombre()),
                                    ComponentesSica.columnaEstado(
                                            "Estado", 95, this::estadoUsuario,
                                            u -> u.estaActivo() ? "status-success" : "status-neutral",
                                            u -> u.estaActivo()
                                                    ? "Cuenta habilitada para iniciar sesión."
                                                    : "Cuenta inactiva.")),
                            "usuario",
                            "usuarios");

                    ComboBox<String> filtroEstado = new ComboBox<>();
                    filtroEstado.getItems().addAll("Todos los estados", "Activo", "Inactivo");
                    filtroEstado.setValue("Todos los estados");
                    filtroEstado.valueProperty().addListener((obs, a, b) -> tabla.establecerFiltroExtra(u ->
                            "Todos los estados".equals(b) || estadoUsuario(u).equals(b)));
                    tabla.agregarFiltroControl(filtroEstado);
                    tabla.agregarFiltroControl(crearBotonSecundario("Actualizar", () ->
                            cargarDatosParaDialogo("Actualizando usuarios…",
                                    () -> servicios.usuarios().buscarTodos(actor),
                                    tabla::actualizarDatos)));

                    if (opcionesMenu.containsKey(20)) {
                        tabla.agregarAccionContextual(crearBotonSecundario("+ Crear usuario", this::crearUsuarioAsync));
                    }
                    if (opcionesMenu.containsKey(21)) {
                        Button editar = crearBotonSecundario("Actualizar selección", () -> {
                            Usuario sel = tabla.tabla().getSelectionModel().getSelectedItem();
                            if (sel != null) {
                                actualizarUsuarioAsync(sel);
                            }
                        });
                        editar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                        tabla.agregarAccionContextual(editar);
                    }
                    if (opcionesMenu.containsKey(22)) {
                        Button eliminar = crearBotonSecundario("Eliminar selección", () -> {
                            Usuario sel = tabla.tabla().getSelectionModel().getSelectedItem();
                            if (sel != null) {
                                eliminarUsuarioAsync(sel);
                            }
                        });
                        eliminar.getStyleClass().add("action-reject");
                        eliminar.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
                        tabla.agregarAccionContextual(eliminar);
                    }
                    if (resaltarId != null) {
                        tabla.resaltarClave(resaltarId, configuracionVisual.animacionesSuaves());
                    }
                    contenido.getChildren().setAll(tabla);
                },
                () -> cargarUsuariosAsync(resaltarId));
    }

    private TablaPaginada<BitacoraAuditoria> tablaAuditoria(List<BitacoraAuditoria> registros) {
        return new TablaPaginada<>(
                registros,
                this::detalleAuditoria,
                BitacoraAuditoria::id,
                List.of(
                        ComponentesSica.columnaNumerica("ID", 54, a -> a.id().toString()),
                        ComponentesSica.columna("Fecha", 130, a -> formatearFechaVisita(a.fechaHora())),
                        ComponentesSica.columna("Usuario", 135, a -> nombreUsuarioVisita(a.usuario())),
                        ComponentesSica.columna("Acción", 180, BitacoraAuditoria::accionRealizada),
                        ComponentesSica.columna("Tabla", 95, a -> valorVisible(a.tablaAfectada())),
                        ComponentesSica.columna("Registro", 75, a -> Objects.toString(a.registroIdAfectado(), "—"))),
                "registro de auditoría",
                "registros de auditoría");
    }

    // =========================================================================
    // REPORTES Y ESTADÍSTICAS MEJORADOS (OPCIONES 13 Y 14)
    // =========================================================================

    private void generarReporteOperativo() {
        String titulo = "Reporte operativo";
        RangoFechas rango = DialogosSica.pedirRangoFechas(stage, configuracionVisual, titulo);
        if (rango == null) {
            return;
        }
        opcionEnCurso = 13;
        mostrarEntornoOperativo(Modulo.REPORTES);
        tituloVista.setText(titulo);
        subtituloVista.setText(rango.desde().format(FECHA_HORA) + " — " + rango.hasta().format(FECHA_HORA));
        registrarVistaNavegable("Inicio  ›  Reportes  ›  Reporte operativo", this::generarReporteOperativo);

        cargarVistaAsincrona("Generando reporte operativo…",
                () -> servicios.reportes().generarReporteOperativo(actor, rango.desde(), rango.hasta()),
                reporte -> {
                    TabPane pestanas = new TabPane(
                            new Tab("Resumen", crearResumenReporte(reporte)),
                            new Tab("Visitas (" + reporte.visitas().size() + ")",
                                    crearTablaVisitas(reporte.visitas(), null, TODAS_VISITAS, null)),
                            new Tab("Incidentes (" + reporte.incidentes().size() + ")",
                                    crearTablaIncidentes(reporte.incidentes(), false, null)));
                    pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
                    pestanas.getStyleClass().add("report-tabs");
                    contenido.getChildren().setAll(pestanas);
                },
                this::generarReporteOperativo);
    }

    private ScrollPane crearResumenReporte(ReporteOperativo reporte) {
        Map<Visita.EstadoVisita, Long> estados = new EnumMap<>(Visita.EstadoVisita.class);
        Map<String, Long> porEmpresa = new LinkedHashMap<>();
        long entradas = 0;
        long salidas = 0;
        long salidasOlvidadas = 0;
        for (Visita visita : reporte.visitas()) {
            estados.merge(visita.estado(), 1L, Long::sum);
            porEmpresa.merge(nombreEmpresa(visita.persona().empresa()), 1L, Long::sum);
            if (visita.fechaEntrada() != null) {
                entradas++;
            }
            if (visita.estado() == Visita.EstadoVisita.FUERA && visita.fechaSalida() != null) {
                salidas++;
            }
            if (visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA) {
                salidasOlvidadas++;
            }
        }

        FlowPane metricas = new FlowPane(12, 12,
                crearMetrica("Visitas en el rango", "◷", Integer.toString(reporte.visitas().size()), null, "metric-blue"),
                crearMetrica("Con entrada registrada", "↪", Long.toString(entradas), null, "metric-teal"),
                crearMetrica("Salidas registradas", "✓", Long.toString(salidas), null, "metric-violet"),
                crearMetrica("Salidas olvidadas", "!", Long.toString(salidasOlvidadas), "Cierre automático", "metric-amber"),
                crearMetrica("Incidentes", "!", Integer.toString(reporte.incidentes().size()), null, "metric-rose"));

        VBox distribucion = crearPanelDatos("Estado actual de las visitas",
                "Distribución por estado de las visitas programadas en el rango seleccionado.");
        if (estados.isEmpty()) {
            distribucion.getChildren().add(crearEstadoVacio("No hay visitas programadas en este rango."));
        } else {
            long mayor = estados.values().stream().mapToLong(Long::longValue).max().orElse(1L);
            long paso = Math.max(1, (mayor + 4) / 5);
            NumberAxis cantidades = new NumberAxis(0, paso * 5, paso);
            cantidades.setMinorTickVisible(false);
            BarChart<Number, String> grafico = new BarChart<>(cantidades, new CategoryAxis());
            grafico.getStyleClass().addAll("movement-chart", "report-status-chart");
            grafico.setAnimated(false);
            grafico.setLegendVisible(false);
            grafico.setPrefHeight(115 + estados.size() * 24);
            XYChart.Series<Number, String> serie = new XYChart.Series<>();
            estados.forEach((estado, cantidad) ->
                    serie.getData().add(new XYChart.Data<>(cantidad, nombreEstadoGrafico(estado))));
            grafico.getData().add(serie);
            distribucion.getChildren().add(grafico);
        }

        VBox empresasPanel = crearPanelDatos("Distribución por empresa",
                "Empresas con mayor volumen de visitas en el rango consultado.");
        if (porEmpresa.isEmpty()) {
            empresasPanel.getChildren().add(crearEstadoVacio("No hay registros de empresa en este periodo."));
        } else {
            List<Map.Entry<String, Long>> topEmpresas = porEmpresa.entrySet().stream()
                    .sorted(Map.Entry.<String, Long>comparingByValue().reversed()
                            .thenComparing(Map.Entry::getKey))
                    .limit(8)
                    .toList();
            long maxEmp = topEmpresas.stream().mapToLong(Map.Entry::getValue).max().orElse(1L);
            long pasoEmp = Math.max(1, (maxEmp + 4) / 5);
            NumberAxis ejeCant = new NumberAxis(0, pasoEmp * 5, pasoEmp);
            ejeCant.setMinorTickVisible(false);
            BarChart<Number, String> graficoEmp = new BarChart<>(ejeCant, new CategoryAxis());
            graficoEmp.getStyleClass().addAll("movement-chart", "report-status-chart");
            graficoEmp.setAnimated(false);
            graficoEmp.setLegendVisible(false);
            graficoEmp.setPrefHeight(110 + topEmpresas.size() * 24);
            XYChart.Series<Number, String> serieEmp = new XYChart.Series<>();
            for (Map.Entry<String, Long> entry : topEmpresas) {
                serieEmp.getData().add(new XYChart.Data<>(entry.getValue(), entry.getKey()));
            }
            graficoEmp.getData().add(serieEmp);
            empresasPanel.getChildren().add(graficoEmp);
        }

        HBox graficosFila = new HBox(14, distribucion, empresasPanel);
        HBox.setHgrow(distribucion, Priority.ALWAYS);
        HBox.setHgrow(empresasPanel, Priority.ALWAYS);

        VBox resumen = new VBox(14, metricas, graficosFila);
        resumen.getStyleClass().add("report-overview");
        ScrollPane scroll = new ScrollPane(resumen);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("home-scroll");
        return scroll;
    }

    private void generarReporteAuditoria() {
        String titulo = "Reporte de auditoría";
        RangoFechas rango = DialogosSica.pedirRangoFechas(stage, configuracionVisual, titulo);
        if (rango == null) {
            return;
        }
        opcionEnCurso = 14;
        mostrarEntornoOperativo(Modulo.REPORTES);
        tituloVista.setText(titulo);
        subtituloVista.setText(rango.desde().format(FECHA_HORA) + " — " + rango.hasta().format(FECHA_HORA)
                + "  ·  Bitácora inmutable de operaciones");
        registrarVistaNavegable("Inicio  ›  Reportes  ›  Auditoría", this::generarReporteAuditoria);

        cargarVistaAsincrona("Consultando bitácora de auditoría…",
                () -> servicios.reportes().generarReporteAuditoria(actor, rango.desde(), rango.hasta()),
                eventos -> contenido.getChildren().setAll(tablaAuditoria(eventos)),
                this::generarReporteAuditoria);
    }

    // =========================================================================
    // MÓDULOS Y OCUPACIÓN
    // =========================================================================

    private void mostrarEntornoOperativo() {
        mostrarEntornoOperativo(Modulo.deOpcion(opcionEnCurso));
    }

    private void mostrarEntornoOperativo(Modulo categoria) {
        barraModulos.setVisible(true);
        if (moduloActivo != null) {
            moduloActivo.getStyleClass().remove("module-menu-active");
        }
        moduloActivo = menusModulo.get(categoria);
        if (moduloActivo != null) {
            moduloActivo.getStyleClass().add("module-menu-active");
        }
        contenido.getStyleClass().remove("home-surface");
        tituloVista.setVisible(true);
        subtituloVista.setVisible(true);
    }

    private void abrirModulo(Modulo modulo) {
        mostrarEntornoOperativo(modulo);
        tituloVista.setText(modulo.titulo);
        subtituloVista.setText(modulo.descripcion);
        registrarVistaNavegable("Inicio  ›  " + modulo.titulo, () -> abrirModulo(modulo));

        if (modulo == Modulo.ADMINISTRACION) {
            cargarVistaAsincrona("Cargando indicadores de administración…",
                    this::construirIndicadoresAdminDatos,
                    metricas -> renderizarPaginaModulo(modulo, metricas),
                    () -> abrirModulo(modulo));
        } else {
            renderizarPaginaModulo(modulo, null);
        }
    }

    private record DatosAdmin(Integer empresas, Integer usuarios, Long usuariosActivos, Integer personas, Long dentro) {}

    private DatosAdmin construirIndicadoresAdminDatos() {
        Integer empresas = permisos.contains("consultar_empresa")
                ? servicios.empresas().buscarTodas(actor).size() : null;
        Integer usuariosTotal = null;
        Long usuariosActivos = null;
        if (permisos.contains("consultar_usuario")) {
            List<Usuario> lista = servicios.usuarios().buscarTodos(actor);
            usuariosTotal = lista.size();
            usuariosActivos = lista.stream().filter(Usuario::estaActivo).count();
        }
        Integer personas = permisos.contains("consultar_persona")
                ? servicios.personas().buscarTodas(actor).size() : null;
        Long dentro = permisos.contains("consultar_visita")
                ? servicios.visitas().buscarDentro(actor).size() * 1L : null;
        return new DatosAdmin(empresas, usuariosTotal, usuariosActivos, personas, dentro);
    }

    private void renderizarPaginaModulo(Modulo modulo, DatosAdmin datosAdmin) {
        VBox pagina = new VBox(14);
        pagina.getStyleClass().add("module-overview");
        if (modulo == Modulo.ACCESO && opcionesMenu.containsKey(7)) {
            pagina.getChildren().add(crearBusquedaPorteria());
        }
        if (modulo == Modulo.ACCESO && (puedeUsarCentroIdentificacion() || opcionesMenu.containsKey(2))) {
            FlowPane accesosEspeciales = new FlowPane(10, 8);
            if (puedeUsarCentroIdentificacion()) {
                Button centro = crearBotonSecundario(
                        "Centro de identificación (Facial · Carné · QR · Documento)",
                        this::mostrarCentroIdentificacion);
                centro.getStyleClass().add("action-entry");
                accesosEspeciales.getChildren().add(centro);
            }
            if (opcionesMenu.containsKey(2)) {
                accesosEspeciales.getChildren().add(crearAccesoOcupacion("Consultar ocupación registrada"));
            }
            pagina.getChildren().add(accesosEspeciales);
        }
        if (modulo == Modulo.ADMINISTRACION && datosAdmin != null) {
            FlowPane indicadores = new FlowPane(12, 12);
            if (datosAdmin.empresas() != null) {
                indicadores.getChildren().add(crearMetrica("Empresas registradas", "▦",
                        datosAdmin.empresas().toString(), null, "metric-blue"));
            }
            if (datosAdmin.usuarios() != null) {
                indicadores.getChildren().add(crearMetrica("Usuarios del sistema", "◎",
                        datosAdmin.usuarios().toString(), datosAdmin.usuariosActivos() + " activos", "metric-teal"));
            }
            if (datosAdmin.personas() != null) {
                indicadores.getChildren().add(crearMetrica("Personas registradas", "●",
                        datosAdmin.personas().toString(), null, "metric-violet"));
            }
            if (datosAdmin.dentro() != null) {
                indicadores.getChildren().add(crearMetrica("Accesos activos", "↪",
                        datosAdmin.dentro().toString(), "Visitas dentro del complejo", "metric-amber"));
            }
            if (!indicadores.getChildren().isEmpty()) {
                pagina.getChildren().add(indicadores);
            }
        }
        for (GrupoAcciones grupo : modulo.grupos) {
            GridPane acciones = crearMosaico(grupo.primera(), grupo.ultima(), 4);
            if (!acciones.getChildren().isEmpty()) {
                Label simbolo = new Label(grupo.icono());
                simbolo.getStyleClass().add("group-icon");
                Label titulo = new Label(grupo.titulo());
                titulo.getStyleClass().add("module-title");
                titulo.setWrapText(true);
                Label descripcion = new Label(grupo.descripcion());
                descripcion.setWrapText(true);
                descripcion.getStyleClass().add("module-description");
                HBox cabecera = new HBox(12, simbolo, new VBox(3, titulo, descripcion));
                cabecera.getStyleClass().add("group-heading");
                HBox fila = new HBox(14, cabecera, acciones);
                fila.getStyleClass().addAll("action-group", modulo.estilo);
                if (modulo == Modulo.ADMINISTRACION && grupo.primera() == 15) {
                    fila.getStyleClass().add("group-companies");
                } else if (modulo == Modulo.ADMINISTRACION && grupo.primera() == 19) {
                    fila.getStyleClass().add("group-users");
                }
                fila.setAlignment(Pos.CENTER_LEFT);
                fila.setFillHeight(false);
                HBox.setHgrow(acciones, Priority.ALWAYS);
                pagina.getChildren().add(fila);
            }
        }
        ScrollPane scroll = new ScrollPane(pagina);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("home-scroll");
        contenido.getChildren().setAll(scroll);
        mostrarConsejoContextual(modulo);
    }

    private void mostrarOcupacionAsync() {
        if (!opcionesMenu.containsKey(2)) {
            return;
        }
        opcionEnCurso = 2;
        mostrarEntornoOperativo(Modulo.ACCESO);
        tituloVista.setText("Ocupación registrada");
        subtituloVista.setText("Consulta de personas con un ingreso abierto en SICA.");
        registrarVistaNavegable("Inicio  ›  Control de acceso  ›  Ocupación registrada", this::mostrarOcupacionAsync);

        cargarVistaAsincrona("Consultando ocupación registrada…",
                () -> servicios.visitas().buscarDentro(actor),
                visitasDentro -> {
                    Map<Integer, Visita> porPersona = new LinkedHashMap<>();
                    for (Visita visita : visitasDentro) {
                        porPersona.merge(visita.persona().id(), visita, (anterior, actual) ->
                                Comparator.nullsFirst(Comparator.<LocalDateTime>naturalOrder())
                                        .compare(actual.fechaEntrada(), anterior.fechaEntrada()) > 0
                                        ? actual : anterior);
                    }
                    List<Visita> presentes = List.copyOf(porPersona.values());
                    LocalDateTime corte = LocalDateTime.now();
                    long trabajadores = presentes.stream()
                            .filter(v -> v.persona().tipoPersona() == Persona.TipoPersona.TRABAJADOR).count();
                    FlowPane metricas = new FlowPane(12, 12,
                            crearMetrica("Personas registradas dentro", "↪",
                                    Integer.toString(presentes.size()), null, "metric-blue"),
                            crearMetrica("Trabajadores", "●", Long.toString(trabajadores), null, "metric-teal"),
                            crearMetrica("Invitados", "◎",
                                    Long.toString(presentes.size() - trabajadores), null, "metric-violet"));
                    Label nota = new Label("Corte: " + corte.format(FECHA_HORA)
                            + " · La ocupación registrada puede incluir personas que salieron sin registrar su salida.");
                    nota.setWrapText(true);
                    nota.getStyleClass().add("panel-subtitle");
                    HBox opciones = new HBox(12, crearAccesoOcupacion("Actualizar ocupación"), nota);
                    opciones.setAlignment(Pos.CENTER_LEFT);

                    TablaPaginada<Visita> tabla = new TablaPaginada<>(
                            presentes,
                            this::detalleVisita,
                            Visita::id,
                            List.of(
                                    ComponentesSica.columna("Persona", 180, v -> v.persona().nombre()),
                                    ComponentesSica.columna("Documento", 120, v -> v.persona().documentoIdentidad()),
                                    ComponentesSica.columna("Empresa", 175, v -> nombreEmpresa(v.persona().empresa())),
                                    ComponentesSica.columna("Tipo", 100, v -> tipoPersona(v.persona())),
                                    ComponentesSica.columna("Entrada", 130, v -> formatearFechaVisita(v.fechaEntrada())),
                                    ComponentesSica.columna("Tiempo registrado", 130, v -> tiempoDentro(v.fechaEntrada(), corte))),
                            "persona dentro",
                            "personas dentro");

                    Map<Empresa, Long> porEmpresa = new LinkedHashMap<>();
                    presentes.forEach(v -> porEmpresa.merge(v.persona().empresa(), 1L, Long::sum));
                    var ocupacionPorEmpresa = porEmpresa.entrySet().stream()
                            .sorted(Comparator.comparing(e -> nombreEmpresa(e.getKey()))).toList();
                    TablaPaginada<Map.Entry<Empresa, Long>> tablaEmpresas = new TablaPaginada<>(
                            ocupacionPorEmpresa,
                            e -> nombreEmpresa(e.getKey()) + " · " + e.getValue() + " personas registradas dentro",
                            e -> nombreEmpresa(e.getKey()),
                            List.of(
                                    ComponentesSica.columna("Empresa", 320, e -> nombreEmpresa(e.getKey())),
                                    ComponentesSica.columnaNumerica("Personas dentro", 150, e -> e.getValue().toString())),
                            "empresa",
                            "empresas");

                    TabPane pestanas = new TabPane(
                            new Tab("Personas dentro (" + presentes.size() + ")", tabla),
                            new Tab("Por empresa (" + ocupacionPorEmpresa.size() + ")", tablaEmpresas));
                    pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
                    pestanas.getStyleClass().add("report-tabs");
                    VBox panel = new VBox(12, metricas, opciones, pestanas);
                    VBox.setVgrow(pestanas, Priority.ALWAYS);
                    contenido.getChildren().setAll(panel);
                },
                this::mostrarOcupacionAsync);
    }

    // =========================================================================
    // CENTRO DE TRABAJO PERSONALIZADO (INICIO)
    // =========================================================================

    private void mostrarInicioAsync() {
        opcionEnCurso = 0;
        barraModulos.setVisible(false);
        tituloVista.setVisible(false);
        subtituloVista.setVisible(false);
        if (!contenido.getStyleClass().contains("home-surface")) {
            contenido.getStyleClass().add("home-surface");
        }
        registrarVistaNavegable("Inicio", this::mostrarInicioAsync);

        boolean puedeVerPersonas = permisos.contains("consultar_persona");
        boolean puedeVerVisitas = permisos.contains("consultar_visita");
        boolean puedeVerIncidentes = permisos.contains("consultar_incidente");
        boolean puedeAprobar = permisos.contains("aprobar_visita");
        boolean administracion = espacioTrabajo == EspacioTrabajo.ADMINISTRACION;

        cargarVistaAsincrona("Cargando tu panel de control…",
                () -> new DatosInicio(
                        puedeVerPersonas ? servicios.personas().buscarTodas(actor) : List.of(),
                        puedeVerVisitas ? servicios.visitas().buscarTodas(actor) : List.of(),
                        puedeVerIncidentes ? servicios.incidentes().buscarTodos(actor) : List.of(),
                        puedeAprobar ? servicios.visitas().buscarPendientesDeAprobacion(actor) : List.of(),
                        administracion && permisos.contains("consultar_empresa")
                                ? servicios.empresas().buscarTodas(actor).size() : null,
                        administracion && permisos.contains("consultar_usuario")
                                ? servicios.usuarios().buscarTodos(actor) : List.of()),
                datos -> renderizarInicio(datos, puedeVerPersonas, puedeVerVisitas, puedeVerIncidentes),
                this::mostrarInicioAsync);
    }

    private void renderizarInicio(
            DatosInicio datos,
            boolean puedeVerPersonas,
            boolean puedeVerVisitas,
            boolean puedeVerIncidentes) {
        List<Persona> personas = datos.personas();
        List<Visita> visitas = datos.visitas();
        List<Incidente> incidentes = datos.incidentes();
        List<Visita> misPendientes = datos.misPendientes();

        long dentro = visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.DENTRO).count();
        long pendientes = visitas.stream().filter(this::estaPendiente).count();
        long aprobadas = visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.APROBADO).count();
        long prohibidas = personas.stream()
                .filter(p -> p.estadoAcceso() == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO).count();

        VBox pagina = new VBox(16);
        pagina.getStyleClass().add("home-content");
        pagina.getChildren().add(crearCabeceraInicio());
        if (avisoEspacio != null) {
            Label aviso = new Label(avisoEspacio);
            aviso.setWrapText(true);
            aviso.getStyleClass().add("workspace-switch-note");
            pagina.getChildren().add(aviso);
        }
        Node prioridad = crearPrioridadEspacio(datos);
        if (prioridad != null) {
            pagina.getChildren().add(prioridad);
        }

        Node atencion = crearPanelAtencionPersonalizado(misPendientes, dentro, aprobadas, prohibidas);
        if (atencion != null) {
            pagina.getChildren().add(atencion);
        }


        HBox metricas = new HBox(14);
        if (puedeVerPersonas) {
            metricas.getChildren().add(enlazarMetrica(crearMetrica(
                    "Personas registradas", "●", Integer.toString(personas.size()),
                    prohibidas > 0 ? prohibidas + " con restricción" : null, "metric-blue"),
                    true, "Consultar personas", () -> navegar(1)));
        }
        if (puedeVerVisitas) {
            metricas.getChildren().add(enlazarMetrica(crearMetrica(
                    "Dentro del complejo", "↪", Long.toString(dentro),
                    "Ocupación registrada", "metric-teal"),
                    true, "Consultar ocupación registrada", this::mostrarOcupacionAsync));
            metricas.getChildren().add(enlazarMetrica(crearMetrica(
                    "Solicitudes pendientes", "◷", Long.toString(pendientes),
                    !misPendientes.isEmpty() ? misPendientes.size() + " asignadas a ti" : "Total pendientes",
                    "metric-amber"),
                    true, "Consultar visitas pendientes", () -> filtrarVisitasInicio(VISITAS_PENDIENTES)));
        }
        if (puedeVerIncidentes) {
            metricas.getChildren().add(enlazarMetrica(crearMetrica(
                    "Incidentes", "!", Integer.toString(incidentes.size()),
                    "Reportes registrados", "metric-rose"),
                    true, "Consultar incidentes", () -> navegar(12)));
        }
        if (!metricas.getChildren().isEmpty()) {
            pagina.getChildren().add(metricas);
        }

        if (puedeVerVisitas) {
            pagina.getChildren().add(crearResumenVisitas(visitas));
        }

        pagina.getChildren().add(crearAccionesRapidasYPersonalizadas());
        pagina.getChildren().add(crearModulosInicio());

        if (puedeVerVisitas || puedeVerIncidentes) {
            HBox actividad = new HBox(16);
            actividad.setFillHeight(false);
            if (puedeVerVisitas) {
                VBox grafico = crearGraficoMovimientos(visitas);
                HBox.setHgrow(grafico, Priority.ALWAYS);
                actividad.getChildren().add(grafico);
            }
            VBox movimientos = crearPanelMovimientos(visitas, incidentes);
            HBox.setHgrow(movimientos, Priority.ALWAYS);
            actividad.getChildren().add(movimientos);
            pagina.getChildren().add(actividad);
        }

        if (puedeVerVisitas || puedeVerIncidentes) {
            HBox paneles = new HBox(16);
            if (puedeVerVisitas) {
                VBox panelVisitas = crearPanelVisitas(visitas, true);
                panelVisitas.setPrefWidth(440);
                HBox.setHgrow(panelVisitas, Priority.ALWAYS);
                paneles.getChildren().add(panelVisitas);
            }
            if (puedeVerIncidentes) {
                VBox panelIncidentes = crearPanelIncidentes(incidentes, true);
                panelIncidentes.setPrefWidth(440);
                HBox.setHgrow(panelIncidentes, Priority.ALWAYS);
                paneles.getChildren().add(panelIncidentes);
            }
            pagina.getChildren().add(paneles);
        }

        ScrollPane desplazamiento = new ScrollPane(pagina);
        desplazamiento.setFitToWidth(true);
        desplazamiento.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        desplazamiento.getStyleClass().add("home-scroll");
        contenido.getChildren().setAll(desplazamiento);
    }

    void informarEspacioElegido(EspacioTrabajo elegido) {
        if (elegido != null && elegido != espacioTrabajo) {
            avisoEspacio = "Elegiste " + elegido.titulo + ". Tu cuenta pertenece a "
                    + actor.rol().nombre() + " y abrió " + espacioTrabajo.titulo + ".";
        }
    }

    private Node crearPrioridadEspacio(DatosInicio datos) {
        return switch (espacioTrabajo) {
            case ADMINISTRACION -> crearResumenAdministracion(datos);
            case SUPERVISION -> crearResumenSupervision(datos);
            case VIGILANCIA -> opcionesMenu.containsKey(7) ? crearBusquedaPorteria() : null;
            case FUNCIONARIO -> crearAgendaFuncionario(datos);
            default -> null;
        };
    }

    private Node crearResumenAdministracion(DatosInicio datos) {
        HBox indicadores = new HBox(12);
        if (datos.numeroEmpresas() != null) {
            indicadores.getChildren().add(enlazarMetrica(crearMetrica("Empresas", "▦",
                    datos.numeroEmpresas().toString(), null, "metric-violet"),
                    true, "Consultar empresas", () -> navegar(15)));
        }
        if (permisos.contains("consultar_usuario")) {
            long activos = datos.usuarios().stream().filter(Usuario::estaActivo).count();
            indicadores.getChildren().add(enlazarMetrica(crearMetrica("Usuarios", "◎",
                    Integer.toString(datos.usuarios().size()), activos + " activos", "metric-blue"),
                    true, "Consultar usuarios", () -> navegar(19)));
        }
        return indicadores.getChildren().isEmpty() ? null : indicadores;
    }

    private Node crearResumenSupervision(DatosInicio datos) {
        HBox indicadores = new HBox(12);
        if (permisos.contains("consultar_incidente")) {
            long hoy = datos.incidentes().stream().filter(i -> ocurreEnFecha(i.fecha(), LocalDate.now())).count();
            indicadores.getChildren().add(enlazarMetrica(crearMetrica("Incidentes de hoy", "!",
                    Long.toString(hoy), null, "metric-rose"), true, "Consultar incidentes", () -> navegar(12)));
        }
        if (opcionesMenu.containsKey(2)) {
            var cerrado = Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA;
            long cierres = datos.visitas().stream().filter(v -> v.estado() == cerrado).count();
            indicadores.getChildren().add(enlazarMetrica(crearMetrica("Salidas regularizadas", "↪",
                    Long.toString(cierres), null, "metric-blue"),
                    true, "Consultar cierres automáticos", () -> filtrarVisitasInicio(cerrado.nombreEnCatalogo())));
        }
        return indicadores.getChildren().isEmpty() ? null : indicadores;
    }

    private Node crearAgendaFuncionario(DatosInicio datos) {
        if (!opcionesMenu.containsKey(2) && !opcionesMenu.containsKey(4)) {
            return null;
        }
        FlowPane acciones = new FlowPane(8, 8);
        agregarAtajo(acciones, "Prerregistrar invitado", 3, "action-visitor");
        agregarAtajo(acciones, "Bandeja asignada (" + datos.misPendientes().size() + ")", 4, "action-approve");
        VBox agenda = new VBox(8, acciones);
        agenda.getStyleClass().add("quick-actions");
        if (opcionesMenu.containsKey(2)) {
            LocalDateTime ahora = LocalDateTime.now();
            List<Visita> proximas = datos.visitas().stream()
                    .filter(v -> v.funcionarioAnfitrion() != null && actor.id().equals(v.funcionarioAnfitrion().id()))
                    .filter(v -> v.estado() == Visita.EstadoVisita.APROBADO && !v.fechaVisitaProgramada().isBefore(ahora))
                    .sorted(Comparator.comparing(Visita::fechaVisitaProgramada)).limit(3).toList();
            Label titulo = new Label("Próximas visitas a tu cargo");
            titulo.getStyleClass().add("section-title");
            agenda.getChildren().addFirst(titulo);
            if (proximas.isEmpty()) {
                agenda.getChildren().add(new Label("No tienes visitas aprobadas próximas."));
            } else {
                proximas.stream().map(this::crearFilaVisita).forEach(agenda.getChildren()::add);
            }
        }
        return agenda;
    }

    private Node crearPanelAtencionPersonalizado(
            List<Visita> misPendientes, long dentro, long aprobadas, long prohibidas) {
        if (!misPendientes.isEmpty() && opcionesMenu.containsKey(4)) {
            int n = misPendientes.size();
            return crearTarjetaAtencion(
                    "Requiere tu atención: " + n + (n == 1 ? " solicitud pendiente" : " solicitudes pendientes"),
                    "Tienes solicitudes asignadas como funcionario anfitrión esperando aprobación o rechazo.",
                    "Abrir bandeja",
                    () -> navegar(4));
        }
        if ("Guarda de Seguridad".equals(actor.rol().nombre()) && aprobadas > 0 && opcionesMenu.containsKey(2)) {
            return crearTarjetaAtencion(
                    aprobadas + (aprobadas == 1 ? " visita aprobada" : " visitas aprobadas") + " lista(s) para ingreso",
                    "Actualmente hay " + dentro + " ingreso(s) abierto(s) en el complejo.",
                    "Ver aprobadas",
                    () -> filtrarVisitasInicio(Visita.EstadoVisita.APROBADO.nombreEnCatalogo()));
        }
        if ("Supervisor de Seguridad".equals(actor.rol().nombre()) && prohibidas > 0 && opcionesMenu.containsKey(1)) {
            return crearTarjetaAtencion(
                    "Supervisión activa · " + dentro + " personas dentro y " + prohibidas + " con restricción de ingreso",
                    "Puedes revisar ocupación, incidentes recientes o generar reportes de auditoría.",
                    "Consultar ocupación",
                    this::mostrarOcupacionAsync);
        }
        return null;
    }

    private HBox crearTarjetaAtencion(String titulo, String detalle, String textoAccion, Runnable accion) {
        Label insignia = new Label("!");
        insignia.getStyleClass().add("attention-badge");
        Label lblTitulo = new Label(titulo);
        lblTitulo.getStyleClass().add("attention-title");
        lblTitulo.setWrapText(true);
        Label lblDetalle = new Label(detalle);
        lblDetalle.getStyleClass().add("attention-detail");
        lblDetalle.setWrapText(true);
        VBox textos = new VBox(2, lblTitulo, lblDetalle);
        HBox.setHgrow(textos, Priority.ALWAYS);
        Button boton = new Button(textoAccion);
        boton.getStyleClass().add("quick-action-button");
        boton.setOnAction(event -> accion.run());
        HBox banner = new HBox(12, insignia, textos, boton);
        banner.getStyleClass().add("attention-banner");
        return banner;
    }

    private VBox crearAccionesRapidasYPersonalizadas() {
        Label titulo = new Label("Flujo rápido");
        titulo.getStyleClass().add("section-title");

        FlowPane botones = new FlowPane(10, 8);
        if (puedeUsarCentroIdentificacion()) {
            Button centro = crearBotonSecundario("Centro de identificación", this::mostrarCentroIdentificacion);
            centro.getStyleClass().add("action-entry");
            centro.setTooltip(new Tooltip("Identificación facial 1:1, carné, código QR y documento"));
            botones.getChildren().add(centro);
        }
        agregarAtajo(botones, "Registrar entrada", 7, "action-entry");
        agregarAtajo(botones, "Registrar salida", 8, "action-exit");
        agregarAtajo(botones, "Invitado no anunciado", 10, "action-visitor");
        agregarAtajo(botones, "Solicitudes pendientes", 4, "action-approve");
        agregarAtajo(botones, "Aprobar solicitud", 5, "action-approve");
        agregarAtajo(botones, "Rechazar solicitud", 6, "action-reject");
        Button buscar = new Button("⌕ Buscar (Ctrl+K)");
        buscar.getStyleClass().add("quick-action-button");
        buscar.setOnAction(event -> mostrarDialogoAccesos());
        botones.getChildren().addAll(buscar, crearAccionRapida("Actualizar panel", 0));

        HBox filaPrincipal = new HBox(16, titulo, botones);
        filaPrincipal.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(botones, Priority.ALWAYS);

        VBox contenedor = new VBox(10, filaPrincipal);
        contenedor.getStyleClass().add("quick-actions");

        try {
            PreferenciasAprendizaje prefs = preferenciasAprendizaje();
            List<Integer> favoritos = prefs.favoritos(actor.id()).stream()
                    .filter(opcionesMenu::containsKey).limit(5).toList();
            List<Integer> recientes = prefs.accesosRecientes(actor.id()).stream()
                    .filter(opcionesMenu::containsKey)
                    .filter(op -> !favoritos.contains(op))
                    .limit(4).toList();
            if (!favoritos.isEmpty() || !recientes.isEmpty()) {
                FlowPane chips = new FlowPane(8, 6);
                for (int fav : favoritos) {
                    String etiqueta = "★ " + CatalogoOperacionesSica.etiquetaCorta(fav, opcionesMenu.get(fav));
                    Button btn = crearAccionRapida(etiqueta, fav);
                    btn.setTooltip(new Tooltip("Favorito · " + opcionesMenu.get(fav)));
                    chips.getChildren().add(btn);
                }
                for (int rec : recientes) {
                    String etiqueta = "◷ " + CatalogoOperacionesSica.etiquetaCorta(rec, opcionesMenu.get(rec));
                    Button btn = crearAccionRapida(etiqueta, rec);
                    btn.setTooltip(new Tooltip("Reciente · " + opcionesMenu.get(rec)));
                    chips.getChildren().add(btn);
                }
                Label lblPers = new Label("Tus accesos");
                lblPers.getStyleClass().add("panel-subtitle");
                lblPers.setMinWidth(106);
                HBox filaPersonal = new HBox(16, lblPers, chips);
                filaPersonal.setAlignment(Pos.CENTER_LEFT);
                HBox.setHgrow(chips, Priority.ALWAYS);
                contenedor.getChildren().add(filaPersonal);
            }
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ignored) {
            // Las preferencias locales son opcionales; si no están disponibles se omiten sin bloquear.
        }
        return contenedor;
    }

    // =========================================================================
    // DIÁLOGOS: BUSCADOR, PREFERENCIAS, AYUDA Y TUTORIAL
    // =========================================================================

    private void mostrarDialogoAccesos() {
        if (!sesionActiva) {
            return;
        }
        DialogosSica.mostrarCentroComandos(
                stage,
                actor,
                opcionesMenu,
                this::preferenciasAprendizaje,
                configuracionVisual,
                this::navegar,
                () -> {
                    if (opcionEnCurso == 0) {
                        mostrarInicioAsync();
                    }
                },
                this::mostrarError);
    }

    private void mostrarDialogoPreferencias() {
        DialogosSica.mostrarPreferenciasVisuales(
                stage,
                actor,
                configuracionVisual,
                nueva -> {
                    configuracionVisual = nueva;
                    TemaSica.aplicar(this, configuracionVisual);
                    try {
                        preferenciasAprendizaje().guardarConfiguracionVisual(actor.id(), nueva);
                    } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
                        mostrarNotificacionInformativa(
                                "Preferencias aplicadas en esta sesión (no se pudieron guardar localmente).");
                    }
                },
                () -> {
                    configuracionVisual = ConfiguracionVisual.POR_DEFECTO;
                    TemaSica.aplicar(this, configuracionVisual);
                    try {
                        preferenciasAprendizaje().restaurarConfiguracionVisual(actor.id());
                    } catch (IllegalArgumentException | IllegalStateException | SecurityException ignored) {
                        // Restauración en memoria ya aplicada.
                    }
                });
    }

    private void mostrarCentroAyuda() {
        DialogosSica.mostrarCentroAyuda(
                stage, actor, permisos, opcionesMenu, configuracionVisual, this::mostrarTutorial);
    }

    private void mostrarTutorialAutomatico() {
        if (!sesionActiva) {
            return;
        }
        try {
            if (preferenciasAprendizaje().debeIniciarTutorial(actor.id())) {
                mostrarTutorial();
            }
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            mostrarNotificacionInformativa(
                    "No se pudo consultar la preferencia local del tutorial. Puedes abrirlo desde Ayuda.");
        }
    }

    private void mostrarTutorial() {
        if (!sesionActiva) {
            return;
        }
        List<PasoTutorial> pasos = crearPasosTutorial();
        DialogosSica.mostrarTutorial(
                stage, actor, this::preferenciasAprendizaje, configuracionVisual,
                pasos, barraModulos, this::mostrarError);
    }

    private List<PasoTutorial> crearPasosTutorial() {
        List<PasoTutorial> pasos = new ArrayList<>();
        pasos.add(new PasoTutorial(
                espacioTrabajo.titulo,
                espacioTrabajo.descripcion + " Los indicadores y las acciones se ajustan a los permisos de tu cuenta.",
                contenido));
        if (!menusModulo.isEmpty()) {
            pasos.add(new PasoTutorial(
                    "Navegación por módulos",
                    "La barra superior organiza tus operaciones por módulo sin usar menús laterales fijos.",
                    barraModulos));
        }
        for (Modulo modulo : Modulo.values()) {
            MenuButton menu = menusModulo.get(modulo);
            if (menu == null) {
                continue;
            }
            List<String> acciones = opcionesMenu.entrySet().stream()
                    .filter(e -> Modulo.deOpcion(e.getKey()) == modulo)
                    .map(Map.Entry::getValue)
                    .toList();
            pasos.add(new PasoTutorial(
                    modulo.titulo,
                    descripcionTutorialModulo(modulo, acciones),
                    menu));
        }
        pasos.add(new PasoTutorial(
                "Centro de comandos (Ctrl+K)",
                "Pulsa Buscar o Ctrl+K desde cualquier pantalla para encontrar operaciones por nombre, "
                        + "módulo o palabra clave y gestionar tus favoritos.",
                botonBuscar));
        pasos.add(new PasoTutorial(
                "Preferencias visuales",
                "Desde Preferencias puedes elegir tema claro u oscuro, densidad cómoda o compacta y "
                        + "tamaño de texto para tu cuenta.",
                botonPreferencias));
        pasos.add(new PasoTutorial(
                "Avisos y centro de ayuda",
                "Los avisos operativos en tiempo real se acumulan en «Avisos». En «Ayuda» encontrarás "
                        + "guías adaptadas a tus permisos y la opción para repetir este recorrido.",
                botonAyuda));
        return List.copyOf(pasos);
    }

    private String descripcionTutorialModulo(Modulo modulo, List<String> acciones) {
        String introduccion = switch (modulo) {
            case ACCESO -> "Consulta personas y visitas; realiza únicamente las operaciones "
                    + "de acceso y solicitudes disponibles para tu rol.";
            case INCIDENTES -> "Registra o consulta incidentes según tus permisos.";
            case REPORTES -> "Consulta reportes operativos o de auditoría autorizados.";
            case ADMINISTRACION -> "Gestiona empresas, cuentas y personas según tus permisos.";
        };
        return introduccion + "\n\nFunciones disponibles: " + String.join(", ", acciones) + ".";
    }

    // =========================================================================
    // NOTIFICACIONES INTELIGENTES (EDUCATIVA, INFORMATIVA, OPERATIVA, CRÍTICA)
    // =========================================================================

    private void mostrarConsejoContextual(Modulo modulo) {
        try {
            PreferenciasAprendizaje prefs = preferenciasAprendizaje();
            if (prefs.moduloVisitado(actor.id(), modulo.name())) {
                return;
            }
            if (cajaNotificacion.isVisible() && (severidadVisible == SeveridadNotificacion.OPERATIVA
                    || severidadVisible == SeveridadNotificacion.CRITICA)) {
                return;
            }
            List<String> acciones = opcionesMenu.entrySet().stream()
                    .filter(e -> Modulo.deOpcion(e.getKey()) == modulo)
                    .map(Map.Entry::getValue)
                    .toList();
            prefs.registrarModuloVisitado(actor.id(), modulo.name());
            mostrarBanner(
                    SeveridadNotificacion.EDUCATIVA,
                    modulo.titulo + ": " + String.join(", ", acciones) + ".",
                    null, null, 7);
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ignored) {
            // La ayuda contextual local no debe interrumpir el trabajo operativo.
        }
    }

    private void mostrarNotificacionInformativa(String texto) {
        if (!sesionActiva) {
            return;
        }
        if (cajaNotificacion.isVisible() && severidadVisible == SeveridadNotificacion.CRITICA) {
            return;
        }
        mostrarBanner(SeveridadNotificacion.INFORMATIVA, texto, null, null, 5);
    }

    private void mostrarNotificacionOperativa(String texto) {
        Platform.runLater(() -> {
            if (!sesionActiva) {
                return;
            }
            agregarAviso(SeveridadNotificacion.OPERATIVA, texto);
            mostrarBanner(SeveridadNotificacion.OPERATIVA, texto, null, null, 0);
        });
    }

    private void mostrarNotificacionCritica(String texto, Runnable reintentar) {
        if (!sesionActiva) {
            return;
        }
        agregarAviso(SeveridadNotificacion.CRITICA, texto);
        mostrarBanner(
                SeveridadNotificacion.CRITICA,
                texto,
                reintentar != null ? "Reintentar" : null,
                reintentar,
                0);
    }

    private void mostrarErrorNotificaciones(String texto) {
        Platform.runLater(() -> {
            if (!sesionActiva) {
                return;
            }
            actualizarSaludConexion(false, "Sincronización de avisos detenida");
            mostrarNotificacionCritica(
                    "El sondeo de avisos se detuvo por un problema de conexión.",
                    () -> {
                        notificador.iniciar();
                        ocultarBannerNotificacion();
                        actualizarSaludConexion(true, null);
                    });
        });
    }

    private void mostrarBanner(
            SeveridadNotificacion severidad,
            String mensaje,
            String textoAccion,
            Runnable accion,
            int autoOcultarSegundos) {
        detenerPausaNotificacion();
        severidadVisible = severidad;
        cajaNotificacion.getStyleClass().removeAll(
                "notification-education", "notification-info", "notification-error");
        if (!severidad.claseCss.isEmpty()) {
            cajaNotificacion.getStyleClass().add(severidad.claseCss);
        }
        etiquetaTipoNotificacion.setText(severidad.etiqueta);
        textoNotificacion.setText(mensaje);
        if (textoAccion != null && accion != null) {
            botonAccionNotificacion.setText(textoAccion);
            botonAccionNotificacion.setOnAction(event -> accion.run());
            botonAccionNotificacion.setVisible(true);
        } else {
            botonAccionNotificacion.setVisible(false);
        }
        cajaNotificacion.setVisible(true);

        if (autoOcultarSegundos > 0) {
            pausaNotificacion = new PauseTransition(javafx.util.Duration.seconds(autoOcultarSegundos));
            pausaNotificacion.setOnFinished(event -> {
                if (severidadVisible == severidad) {
                    ocultarBannerNotificacion();
                }
            });
            pausaNotificacion.playFromStart();
        }
    }

    private void ocultarBannerNotificacion() {
        detenerPausaNotificacion();
        cajaNotificacion.setVisible(false);
        severidadVisible = null;
    }

    private void detenerPausaNotificacion() {
        if (pausaNotificacion != null) {
            pausaNotificacion.stop();
        }
    }

    private void reiniciarMenuAvisos() {
        avisos.getItems().setAll(new CustomMenuItem(new Label("Sin avisos en esta sesión."), false));
        avisosSinLeer = 0;
        avisos.setText("Avisos");
    }

    private void agregarAviso(SeveridadNotificacion severidad, String texto) {
        if (avisosSinLeer == 0 && avisos.getItems().size() == 1 && "Avisos".equals(avisos.getText())) {
            avisos.getItems().clear();
            MenuItem marcarLeidos = new MenuItem("Marcar avisos como vistos (solo lectura visual)");
            marcarLeidos.setOnAction(event -> {
                avisosSinLeer = 0;
                avisos.setText("Avisos");
            });
            avisos.getItems().addAll(new SeparatorMenuItem(), marcarLeidos);
        }
        Label entrada = new Label("[" + severidad.etiqueta + "] "
                + LocalDateTime.now().format(FECHA_HORA) + " · " + texto);
        entrada.setWrapText(true);
        entrada.setMaxWidth(330);
        entrada.getStyleClass().add("session-notice");
        avisos.getItems().addFirst(new CustomMenuItem(entrada, false));
        while (avisos.getItems().size() > 12) {
            avisos.getItems().remove(avisos.getItems().size() - 3);
        }
        avisosSinLeer++;
        avisos.setText("Avisos (" + avisosSinLeer + ")");
    }

    // =========================================================================
    // COMPONENTES AUXILIARES DE INICIO, MÓDULOS Y FORMATO
    // =========================================================================

    private VBox crearBusquedaPorteria() {
        Label titulo = new Label("Verificar acceso por documento");
        titulo.getStyleClass().add("section-title");
        TextField documento = new TextField();
        documento.setPromptText("Documento de identidad (Enter para verificar)");
        documento.setPrefColumnCount(24);
        titulo.setLabelFor(documento);
        Button verificar = new Button("Verificar acceso");
        verificar.getStyleClass().addAll("quick-action-button", "action-entry");
        verificar.disableProperty().bind(Bindings.createBooleanBinding(
                () -> documento.getText().isBlank(), documento.textProperty()));
        verificar.setOnAction(event -> verificarEntradaAsync(documento.getText().strip()));
        documento.setOnAction(event -> verificar.fire());
        FlowPane campos = new FlowPane(8, 8, documento, verificar);
        campos.getStyleClass().add("visit-filters");
        VBox busqueda = new VBox(8, titulo, campos);
        busqueda.getStyleClass().add("quick-actions");
        return busqueda;
    }

    private Button crearAccesoOcupacion(String texto) {
        Button boton = new Button(texto);
        boton.getStyleClass().addAll("quick-action-button", "occupancy-open");
        boton.setOnAction(event -> mostrarOcupacionAsync());
        return boton;
    }

    private Button crearBotonSecundario(String texto, Runnable accion) {
        Button boton = new Button(texto);
        boton.getStyleClass().add("quick-action-button");
        boton.setOnAction(event -> accion.run());
        return boton;
    }

    private DatePicker filtroFecha(String texto, String descripcion) {
        DatePicker campo = new DatePicker();
        campo.setPromptText(texto);
        campo.setAccessibleText(descripcion);
        campo.setPrefWidth(125);
        campo.setEditable(false);
        return campo;
    }

    private HBox crearCabeceraInicio() {
        Label titulo = new Label(espacioTrabajo.icono + "  " + espacioTrabajo.titulo);
        titulo.getStyleClass().add("page-title");
        Label subtitulo = new Label(espacioTrabajo.descripcion);
        subtitulo.getStyleClass().add("home-subtitle");
        Label fecha = new Label(LocalDate.now().format(
                DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(Locale.forLanguageTag("es-CO"))));
        fecha.getStyleClass().add("home-date");
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cabecera = new HBox(14, new VBox(2, titulo, subtitulo), espacio, fecha);
        cabecera.getStyleClass().add("workspace-heading");
        cabecera.setAlignment(Pos.CENTER_LEFT);
        return cabecera;
    }

    private Node enlazarMetrica(HBox tarjeta, boolean permitida, String etiqueta, Runnable accion) {
        if (!permitida) {
            return tarjeta;
        }
        Button boton = new Button();
        boton.getStyleClass().add("metric-control");
        boton.setAccessibleText(etiqueta);
        boton.setTooltip(new Tooltip(etiqueta));
        boton.setOnAction(event -> accion.run());
        boton.setMaxWidth(Double.MAX_VALUE);
        boton.setMaxHeight(Double.MAX_VALUE);
        StackPane control = new StackPane(tarjeta, boton);
        control.setMinWidth(160);
        HBox.setHgrow(control, Priority.ALWAYS);
        return control;
    }

    private FlowPane crearResumenVisitas(List<Visita> visitas) {
        LocalDate hoy = LocalDate.now();
        FlowPane resumen = new FlowPane(8, 8);
        resumen.getStyleClass().add("movement-summary");
        agregarResumen(resumen, ENTRADAS_HOY,
                visitas.stream().filter(v -> ocurreEnFecha(v.fechaEntrada(), hoy)).count(), ENTRADAS_HOY);
        agregarResumen(resumen, SALIDAS_HOY,
                visitas.stream().filter(v -> salidaRegistradaEnFecha(v, hoy)).count(), SALIDAS_HOY);
        agregarResumen(resumen, "Aprobadas",
                visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.APROBADO).count(),
                Visita.EstadoVisita.APROBADO.nombreEnCatalogo());
        agregarResumen(resumen, "Rechazadas",
                visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.RECHAZADO).count(),
                Visita.EstadoVisita.RECHAZADO.nombreEnCatalogo());
        agregarResumen(resumen, "Finalizadas",
                visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.FUERA).count(),
                Visita.EstadoVisita.FUERA.nombreEnCatalogo());
        long olvidadas = visitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA).count();
        if (olvidadas > 0) {
            agregarResumen(resumen, "Salidas olvidadas", olvidadas,
                    Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA.nombreEnCatalogo());
        }
        return resumen;
    }

    private void agregarResumen(FlowPane resumen, String etiqueta, long cantidad, String filtro) {
        Button boton = new Button(etiqueta + "  ·  " + cantidad);
        boton.getStyleClass().addAll("quick-action-button", "movement-summary-item");
        boton.setOnAction(event -> filtrarVisitasInicio(filtro));
        resumen.getChildren().add(boton);
    }

    private void filtrarVisitasInicio(String filtro) {
        if (!opcionesMenu.containsKey(2)) {
            return;
        }
        cargarVisitasAsync("Visitas", 2, filtro, null);
    }

    private VBox crearGraficoMovimientos(List<Visita> visitas) {
        LocalDate primerDia = LocalDate.now().minusDays(6);
        CategoryAxis dias = new CategoryAxis();
        NumberAxis cantidades = new NumberAxis();
        cantidades.setMinorTickVisible(false);
        cantidades.setForceZeroInRange(true);
        BarChart<String, Number> grafico = new BarChart<>(dias, cantidades);
        grafico.setAnimated(false);
        grafico.setCategoryGap(12);
        grafico.setBarGap(2);
        grafico.setPrefHeight(225);
        grafico.setMinWidth(0);
        grafico.getStyleClass().add("movement-chart");
        XYChart.Series<String, Number> entradas = new XYChart.Series<>();
        entradas.setName("Entradas");
        XYChart.Series<String, Number> salidas = new XYChart.Series<>();
        salidas.setName("Salidas");
        DateTimeFormatter formatoDia = DateTimeFormatter.ofPattern("dd/MM");
        for (int indice = 0; indice < 7; indice++) {
            LocalDate fecha = primerDia.plusDays(indice);
            String etiqueta = fecha.format(formatoDia);
            entradas.getData().add(new XYChart.Data<>(etiqueta,
                    visitas.stream().filter(v -> ocurreEnFecha(v.fechaEntrada(), fecha)).count()));
            salidas.getData().add(new XYChart.Data<>(etiqueta,
                    visitas.stream().filter(v -> salidaRegistradaEnFecha(v, fecha)).count()));
        }
        grafico.getData().add(entradas);
        grafico.getData().add(salidas);
        VBox panel = crearPanelDatos("Entradas y salidas", "Últimos siete días, incluido hoy");
        panel.getChildren().add(grafico);
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setPrefWidth(520);
        return panel;
    }

    private VBox crearPanelMovimientos(List<Visita> visitas, List<Incidente> incidentes) {
        VBox panel = crearPanelDatos("Actividad reciente", "Movimientos e incidentes por hora de registro");
        panel.setMaxWidth(Double.MAX_VALUE);
        panel.setPrefWidth(430);
        List<Movimiento> movimientos = new ArrayList<>();
        for (Visita visita : visitas) {
            String nombre = visita.persona().nombre();
            if (visita.fechaEntrada() != null) {
                movimientos.add(new Movimiento(visita.fechaEntrada(), "Entrada", nombre));
            }
            if (visita.fechaSalida() != null) {
                String tipo = visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA
                        ? "Cierre automático" : "Salida";
                movimientos.add(new Movimiento(visita.fechaSalida(), tipo, nombre));
            }
        }
        for (Incidente incidente : incidentes) {
            movimientos.add(new Movimiento(incidente.fecha(), "Incidente", incidente.visita().persona().nombre()));
        }
        movimientos.stream().sorted(Comparator.comparing(Movimiento::fecha).reversed())
                .limit(6).map(this::crearFilaMovimiento).forEach(panel.getChildren()::add);
        if (movimientos.isEmpty()) {
            panel.getChildren().add(crearEstadoVacio("Aún no hay movimientos para mostrar."));
        }
        return panel;
    }

    private VBox crearFilaMovimiento(Movimiento movimiento) {
        Label accion = new Label(movimiento.tipo() + " · " + movimiento.persona());
        accion.setWrapText(true);
        accion.getStyleClass().add("record-name");
        Label fecha = new Label(movimiento.fecha().format(FECHA_HORA));
        fecha.getStyleClass().add("record-date");
        VBox fila = new VBox(3, accion, fecha);
        fila.getStyleClass().add("record-row");
        return fila;
    }

    private HBox crearMetrica(String titulo, String icono, String valor, String detalle, String estilo) {
        Label etiqueta = new Label(titulo);
        etiqueta.getStyleClass().add("metric-title");
        etiqueta.setWrapText(true);
        Label numero = new Label(valor);
        numero.getStyleClass().add("metric-value");
        VBox datos = new VBox(2, etiqueta, numero);
        if (detalle != null) {
            Label descripcion = new Label(detalle);
            descripcion.getStyleClass().add("metric-detail");
            descripcion.setWrapText(true);
            datos.getChildren().add(descripcion);
        }
        Label marca = new Label(icono);
        marca.getStyleClass().add("metric-mark");
        HBox tarjeta = new HBox(12, marca, datos);
        tarjeta.setAlignment(Pos.CENTER_LEFT);
        tarjeta.getStyleClass().addAll("metric-card", estilo);
        HBox.setHgrow(tarjeta, Priority.ALWAYS);
        tarjeta.setPrefWidth(220);
        return tarjeta;
    }

    private void agregarAtajo(FlowPane botones, String texto, int opcion, String estilo) {
        if (opcionesMenu.containsKey(opcion)) {
            Button boton = crearAccionRapida(texto, opcion);
            boton.getStyleClass().add(estilo);
            botones.getChildren().add(boton);
        }
    }

    private HBox crearModulosInicio() {
        VBox acceso = crearModulo(Modulo.ACCESO);
        VBox incidentes = crearModulo(Modulo.INCIDENTES);
        VBox reportes = crearModulo(Modulo.REPORTES);
        VBox administracion = crearModulo(Modulo.ADMINISTRACION);
        HBox tareas = new HBox(14, incidentes, reportes);
        tareas.setVisible(incidentes.isVisible() || reportes.isVisible());
        tareas.managedProperty().bind(tareas.visibleProperty());
        HBox.setHgrow(incidentes, Priority.ALWAYS);
        HBox.setHgrow(reportes, Priority.ALWAYS);
        VBox gestion = new VBox(14, tareas, administracion);
        gestion.setVisible(tareas.isVisible() || administracion.isVisible());
        gestion.managedProperty().bind(gestion.visibleProperty());
        gestion.setMinWidth(0);
        gestion.setPrefWidth(600);
        acceso.setPrefWidth(390);
        HBox.setHgrow(gestion, Priority.ALWAYS);
        HBox.setHgrow(acceso, Priority.ALWAYS);
        HBox modulos = new HBox(14, acceso, gestion);
        modulos.setAlignment(Pos.TOP_LEFT);
        return modulos;
    }

    private VBox crearModulo(Modulo categoria) {
        Button nombre = new Button(categoria.titulo + "  ›");
        nombre.getStyleClass().addAll("module-title", "module-open");
        nombre.setOnAction(event -> abrirModulo(categoria));
        Label detalle = new Label(categoria.descripcion);
        detalle.setWrapText(true);
        detalle.getStyleClass().add("module-description");
        VBox encabezado = new VBox(2, nombre, detalle);
        encabezado.getStyleClass().add("module-header");
        GridPane opciones = crearMosaico(categoria.grupos.getFirst().primera(), categoria.ultimaOpcion, 2);
        opciones.getStyleClass().add("module-actions");
        VBox modulo = new VBox(encabezado, opciones);
        modulo.getStyleClass().addAll("module-card", categoria.estilo);
        modulo.setMinWidth(0);
        modulo.setMaxHeight(Region.USE_PREF_SIZE);
        modulo.setVisible(!opciones.getChildren().isEmpty());
        modulo.managedProperty().bind(modulo.visibleProperty());
        return modulo;
    }

    private GridPane crearMosaico(int primera, int ultima, int columnasMaximas) {
        GridPane mosaico = new GridPane();
        mosaico.setHgap(8);
        mosaico.setVgap(8);
        mosaico.getStyleClass().add("action-grid");
        mosaico.setAlignment(Pos.TOP_LEFT);
        mosaico.setMinWidth(0);
        mosaico.setPrefWidth(0);
        for (int numero = primera; numero <= ultima; numero++) {
            String texto = opcionesMenu.get(numero);
            if (texto != null) {
                int opcion = numero;
                TipoAccion tipo = TipoAccion.deOpcion(opcion);
                Label icono = new Label(tipo.icono);
                icono.getStyleClass().add("action-icon");
                String etiqueta = CatalogoOperacionesSica.etiquetaCorta(opcion, texto);
                Button enlace = new Button(etiqueta, icono);
                enlace.setAccessibleText(texto);
                if (!etiqueta.equals(texto)) {
                    enlace.setTooltip(new Tooltip(texto));
                }
                enlace.getStyleClass().addAll("module-link", tipo.estilo);
                enlace.setWrapText(true);
                enlace.setMaxWidth(300);
                enlace.setMaxHeight(Double.MAX_VALUE);
                enlace.setMinWidth(0);
                enlace.setMinHeight(Region.USE_PREF_SIZE);
                enlace.setOnAction(event -> navegar(opcion));
                mosaico.getChildren().add(enlace);
            }
        }
        if (!mosaico.getChildren().isEmpty()) {
            int maximo = Math.min(columnasMaximas, mosaico.getChildren().size());
            distribuirMosaico(mosaico, maximo);
            mosaico.widthProperty().addListener((observable, anterior, ancho) -> {
                double disponible = ancho.doubleValue() - mosaico.getInsets().getLeft()
                        - mosaico.getInsets().getRight();
                int columnas = Math.max(1, Math.min(maximo, (int) ((disponible + 8) / 147)));
                if (columnas != mosaico.getColumnConstraints().size()) {
                    distribuirMosaico(mosaico, columnas);
                }
            });
        }
        return mosaico;
    }

    private void distribuirMosaico(GridPane mosaico, int columnas) {
        mosaico.getColumnConstraints().clear();
        for (int indice = 0; indice < columnas; indice++) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(100.0 / columnas);
            mosaico.getColumnConstraints().add(columna);
        }
        for (int indice = 0; indice < mosaico.getChildren().size(); indice++) {
            Node accion = mosaico.getChildren().get(indice);
            GridPane.setConstraints(accion, indice % columnas, indice / columnas);
            GridPane.setHalignment(accion, HPos.LEFT);
        }
    }

    private Button crearAccionRapida(String texto, int opcion) {
        Button boton = new Button(texto);
        boton.getStyleClass().add("quick-action-button");
        boton.setOnAction(event -> navegar(opcion));
        return boton;
    }

    private VBox crearPanelVisitas(List<Visita> visitas, boolean visible) {
        VBox panel = crearPanelDatos(
                "Visitas recientes",
                visible ? "Por fecha programada, de más reciente a más antigua" : "No disponible para este rol");
        if (!visible || visitas.isEmpty()) {
            panel.getChildren().add(crearEstadoVacio(
                    visible ? "No hay visitas registradas aún." : "Tu rol no tiene permiso para consultar visitas."));
            return panel;
        }
        visitas.stream()
                .sorted(Comparator.comparing(Visita::fechaVisitaProgramada).reversed())
                .limit(5)
                .map(this::crearFilaVisita)
                .forEach(panel.getChildren()::add);
        return panel;
    }

    private HBox crearFilaVisita(Visita visita) {
        Label persona = new Label(visita.persona().nombre());
        persona.getStyleClass().add("record-name");
        persona.setWrapText(true);
        Label detalle = new Label(
                visita.persona().documentoIdentidad() + "  |  " + visita.fechaVisitaProgramada().format(FECHA_HORA));
        detalle.getStyleClass().add("record-detail");
        detalle.setWrapText(true);
        VBox texto = new VBox(4, persona, detalle);
        HBox.setHgrow(texto, Priority.ALWAYS);

        Label estado = new Label(visita.estado().nombreEnCatalogo());
        estado.getStyleClass().addAll("status-chip", estiloEstado(visita.estado()));
        estado.setWrapText(true);
        estado.setMinHeight(Region.USE_PREF_SIZE);
        estado.setTooltip(new Tooltip(descripcionEstado(visita.estado())));
        HBox fila = new HBox(12, texto, estado);
        fila.getStyleClass().add("record-row");
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private VBox crearPanelIncidentes(List<Incidente> incidentes, boolean visible) {
        VBox panel = crearPanelDatos(
                "Incidentes recientes",
                visible ? "Reportes de seguridad" : "No disponible para este rol");
        if (!visible || incidentes.isEmpty()) {
            panel.getChildren().add(crearEstadoVacio(
                    visible ? "No hay incidentes registrados." : "Tu rol no tiene permiso para consultar incidentes."));
            return panel;
        }
        incidentes.stream()
                .sorted(Comparator.comparing(Incidente::fecha).reversed())
                .limit(4)
                .map(this::crearFilaIncidente)
                .forEach(panel.getChildren()::add);
        return panel;
    }

    private HBox crearFilaIncidente(Incidente incidente) {
        Label persona = new Label(incidente.visita().persona().nombre());
        persona.getStyleClass().add("record-name");
        persona.setWrapText(true);
        Label detalle = new Label(incidente.descripcion());
        detalle.getStyleClass().add("record-detail");
        detalle.setWrapText(true);
        VBox texto = new VBox(4, persona, detalle);
        HBox.setHgrow(texto, Priority.ALWAYS);

        Label fecha = new Label(incidente.fecha().format(FECHA_HORA));
        fecha.getStyleClass().add("record-date");
        fecha.setMinWidth(Region.USE_PREF_SIZE);
        HBox fila = new HBox(12, texto, fecha);
        fila.getStyleClass().add("record-row");
        fila.setAlignment(Pos.CENTER_LEFT);
        return fila;
    }

    private VBox crearPanelDatos(String titulo, String descripcion) {
        Label encabezado = new Label(titulo);
        encabezado.getStyleClass().add("section-title");
        Label detalle = new Label(descripcion);
        detalle.getStyleClass().add("panel-subtitle");
        detalle.setWrapText(true);
        VBox panel = new VBox(12, encabezado, detalle);
        panel.getStyleClass().add("data-panel");
        HBox.setHgrow(panel, Priority.ALWAYS);
        return panel;
    }

    private Label crearEstadoVacio(String texto) {
        Label estadoVacio = new Label(texto);
        estadoVacio.setWrapText(true);
        estadoVacio.getStyleClass().add("empty-state");
        return estadoVacio;
    }

    private void mostrarObjeto(String titulo, Object objeto) {
        String resumen = switch (objeto) {
            case Visita visita -> detalleVisita(visita);
            case Persona persona -> detallePersona(persona);
            case Incidente incidente -> detalleIncidente(incidente);
            case Empresa empresa -> detalleEmpresa(empresa);
            case Usuario usuario -> detalleUsuario(usuario);
            default -> "Operación completada.";
        };
        mostrarTexto(titulo, resumen);
        if (objeto instanceof Visita visita && visita.estado() == Visita.EstadoVisita.APROBADO) {
            Button btnQr = crearBotonSecundario("Ver credencial QR", () ->
                    CentroIdentificacionView.mostrarCredencialQrVisita(
                            stage, configuracionVisual, visita, servicios.credencialesQr()));
            btnQr.getStyleClass().add("action-entry");
            accionesResultado.getChildren().add(btnQr);
        } else if (objeto instanceof Persona persona) {
            accionesResultado.getChildren().add(crearBotonSecundario("Ver carné digital", () ->
                    CentroIdentificacionView.mostrarCarneDigital(stage, configuracionVisual, persona)));
        }
    }

    private void mostrarTexto(String titulo, String texto) {
        solicitudMostrada = null;
        accionesResultado.getChildren().clear();
        mostrarEntornoOperativo();
        tituloVista.setText(titulo);
        subtituloVista.setText("Resultado de la operación");
        resultados.setText(texto);
        resultados.positionCaret(0);
        contenido.getChildren().setAll(tarjetaResultado);
    }

    private void actualizarComprobanteSolicitud(Visita visita) {
        Platform.runLater(() -> {
            if (!sesionActiva || !Objects.equals(solicitudMostrada, visita.id())
                    || !contenido.getChildren().contains(tarjetaResultado)) {
                return;
            }
            mostrarObjeto("Decisión de solicitud", visita);
            if (visita.estado() == Visita.EstadoVisita.APROBADO && opcionesMenu.containsKey(7)) {
                Button verificar = new Button("Verificar acceso");
                verificar.getStyleClass().addAll("quick-action-button", "action-entry", "receipt-verify");
                verificar.setOnAction(event -> verificarEntradaAsync(visita.persona().documentoIdentidad()));
                accionesResultado.getChildren().add(verificar);
            }
        });
    }

    private void mostrarError(String texto) {
        Alert alerta = new Alert(Alert.AlertType.ERROR);
        decorarDialogo(alerta);
        alerta.getDialogPane().getStyleClass().add("dialog-error");
        alerta.setTitle("Operación no completada");
        alerta.setHeaderText("No se pudo completar la operación");
        alerta.setGraphic(null);
        alerta.setContentText(texto);
        alerta.showAndWait();
    }

    private void decorarDialogo(Dialog<?> dialogo) {
        dialogo.initOwner(stage);
        TemaSica.aplicar(dialogo.getDialogPane(), configuracionVisual);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.getDialogPane().setMinWidth(380);
    }

    private boolean confirmar(String pregunta) {
        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION, pregunta, ButtonType.OK, ButtonType.CANCEL);
        decorarDialogo(alerta);
        alerta.getDialogPane().getStyleClass().add("dialog-confirm");
        alerta.setTitle("Confirmar acción");
        alerta.setHeaderText("Confirmar acción");
        alerta.setGraphic(null);
        return alerta.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private PreferenciasAprendizaje preferenciasAprendizaje() {
        if (preferenciasAprendizaje == null) {
            preferenciasAprendizaje = new PreferenciasAprendizaje();
        }
        return preferenciasAprendizaje;
    }

    private void salirDeSesion() {
        finalizarSesion();
        cerrarSesion.run();
    }

    private void finalizarSesion() {
        sesionActiva = false;
        generacionVista.incrementAndGet();
        if (escenaAtajos != null) {
            escenaAtajos.getAccelerators().remove(ATAJO_BUSQUEDA);
            escenaAtajos.getAccelerators().remove(ATAJO_PANTALLA_COMPLETA);
            escenaAtajos = null;
        }
        detenerPausaNotificacion();
        notificador.close();
    }

    private boolean coincideFiltroVisita(Visita visita, String filtro, LocalDate hoy) {
        return switch (filtro) {
            case TODAS_VISITAS -> true;
            case VISITAS_PENDIENTES -> estaPendiente(visita);
            case ENTRADAS_HOY -> ocurreEnFecha(visita.fechaEntrada(), hoy);
            case SALIDAS_HOY -> salidaRegistradaEnFecha(visita, hoy);
            default -> visita.estado().nombreEnCatalogo().equals(filtro);
        };
    }

    private boolean estaPendiente(Visita visita) {
        return visita.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION
                || visita.estado() == Visita.EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO;
    }

    private boolean ocurreEnFecha(LocalDateTime marca, LocalDate fecha) {
        return marca != null && marca.toLocalDate().equals(fecha);
    }

    private boolean salidaRegistradaEnFecha(Visita visita, LocalDate fecha) {
        return visita.estado() == Visita.EstadoVisita.FUERA && ocurreEnFecha(visita.fechaSalida(), fecha);
    }

    private String tiempoDentro(LocalDateTime entrada, LocalDateTime corte) {
        if (entrada == null || entrada.isAfter(corte)) {
            return "—";
        }
        Duration tiempo = Duration.between(entrada, corte);
        return "%d h %02d min".formatted(tiempo.toHours(), tiempo.toMinutesPart());
    }

    private String nombreEstadoGrafico(Visita.EstadoVisita estado) {
        return switch (estado) {
            case PENDIENTE_APROBACION -> "Pendiente";
            case PENDIENTE_APROBACION_POR_OLVIDO -> "Pendiente por olvido";
            case CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> "Cierre automático";
            default -> estado.nombreEnCatalogo();
        };
    }

    private String descripcionEstado(Visita.EstadoVisita estado) {
        return switch (estado) {
            case PENDIENTE_APROBACION -> "La solicitud espera la decisión del anfitrión asignado.";
            case PENDIENTE_APROBACION_POR_OLVIDO ->
                "El pase temporal por olvido del carné espera la decisión del anfitrión.";
            case APROBADO -> "La solicitud fue aprobada; aún no representa un ingreso registrado.";
            case DENTRO -> "El ingreso está abierto y todavía no se registra la salida.";
            case FUERA -> "La visita tiene registrada su salida.";
            case RECHAZADO -> "La solicitud fue rechazada.";
            case EXPIRADO -> "La visita ya no está vigente.";
            case CERRADA_POR_SISTEMA_SALIDA_OLVIDADA ->
                "El sistema cerró la visita por falta de un registro de salida.";
        };
    }

    private String estiloEstado(Visita.EstadoVisita estado) {
        return switch (estado) {
            case DENTRO -> "status-success";
            case APROBADO -> "status-info";
            case PENDIENTE_APROBACION, PENDIENTE_APROBACION_POR_OLVIDO -> "status-warning";
            case RECHAZADO, EXPIRADO -> "status-danger";
            case FUERA, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> "status-neutral";
        };
    }

    private String detalleVisita(Visita visita) {
        return """
                Visita %s · %s
                Persona: %s · Documento: %s · Empresa: %s
                Programada: %s
                Entrada: %s · Salida: %s
                Anfitrión: %s · Aprobada por: %s · Placa: %s""".formatted(
                visita.id(), visita.estado().nombreEnCatalogo(),
                visita.persona().nombre(), visita.persona().documentoIdentidad(),
                nombreEmpresa(visita.persona().empresa()),
                formatearFechaVisita(visita.fechaVisitaProgramada()),
                formatearFechaVisita(visita.fechaEntrada()), formatearFechaVisita(visita.fechaSalida()),
                nombreUsuarioVisita(visita.funcionarioAnfitrion()),
                nombreUsuarioVisita(visita.visitaAprobadaPor()), valorVisible(visita.vehiculoPlaca()));
    }

    private String detallePersona(Persona persona) {
        return """
                Persona %s · %s
                Documento: %s
                Empresa: %s · Tipo: %s
                Acceso: %s · Foto: %s""".formatted(
                persona.id(), persona.nombre(), persona.documentoIdentidad(),
                nombreEmpresa(persona.empresa()), tipoPersona(persona),
                estadoAcceso(persona), valorVisible(persona.urlFoto()));
    }

    private String detalleIncidente(Incidente incidente) {
        return """
                Incidente %s · Visita %s
                Persona: %s
                Fecha: %s · Reportado por: %s
                Descripción: %s""".formatted(incidente.id(), incidente.visita().id(),
                incidente.visita().persona().nombre(), formatearFechaVisita(incidente.fecha()),
                nombreUsuarioVisita(incidente.reportadoPor()), incidente.descripcion());
    }

    private String detalleEmpresa(Empresa empresa) {
        return "Empresa %s · %s%nContacto principal: %s".formatted(
                empresa.id(), empresa.nombre(), valorVisible(empresa.contactoPrincipal()));
    }

    private String detalleUsuario(Usuario usuario) {
        return "Usuario %s · %s%nCorreo: %s%nRol: %s · Estado: %s".formatted(
                usuario.id(), usuario.nombre(), usuario.email(), usuario.rol().nombre(), estadoUsuario(usuario));
    }

    private String detalleAuditoria(BitacoraAuditoria registro) {
        return """
                Registro %s · %s
                Fecha: %s · Usuario: %s
                Tabla: %s · ID afectado: %s
                Detalles: %s""".formatted(registro.id(), registro.accionRealizada(),
                formatearFechaVisita(registro.fechaHora()), nombreUsuarioVisita(registro.usuario()),
                valorVisible(registro.tablaAfectada()), Objects.toString(registro.registroIdAfectado(), "—"),
                valorVisible(registro.detalles()));
    }

    private String tipoPersona(Persona persona) {
        return persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado";
    }

    private String estadoAcceso(Persona persona) {
        return persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO ? "Activo" : "Ingreso prohibido";
    }

    private String estadoUsuario(Usuario usuario) {
        return usuario.estaActivo() ? "Activo" : "Inactivo";
    }

    private String nombreEmpresa(Empresa empresa) {
        return empresa == null ? "Sin empresa" : empresa.nombre();
    }

    private String valorVisible(String valor) {
        return valor == null || valor.isBlank() ? "—" : valor;
    }

    private String formatearFechaVisita(LocalDateTime fecha) {
        return fecha == null ? "Sin registro" : fecha.format(FECHA_HORA);
    }

    private String nombreUsuarioVisita(UsuarioReferencia usuario) {
        return usuario == null ? "Sin asignar" : usuario.nombre();
    }

    private Persona nuevaPersona(
            String nombre, String documento, Empresa empresa, Persona.TipoPersona tipo, String foto) {
        return new Persona(
                null, nombre, documento, empresa, tipo, Persona.EstadoAcceso.ACTIVO, opcional(foto));
    }

    private String opcional(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }

    private record Movimiento(LocalDateTime fecha, String tipo, String persona) {}
}
