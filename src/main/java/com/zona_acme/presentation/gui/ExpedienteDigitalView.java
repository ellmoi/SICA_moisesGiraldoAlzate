package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.ExpedienteDigitalService;
import com.zona_acme.application.ExpedienteDigitalService.ExpedientePersona;
import com.zona_acme.application.ExpedienteDigitalService.ExpedienteVisita;
import com.zona_acme.application.ExpedienteDigitalService.FiltroHistorial;
import com.zona_acme.application.ExpedienteDigitalService.Movimiento;
import com.zona_acme.application.ExpedienteDigitalService.TipoMovimiento;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.ComponentesSica.TablaPaginada;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Vista profesional del Expediente Digital individual de trabajadores e invitados.
 * Consume directamente el contrato ExpedienteDigitalService desarrollado por Codex,
 * mostrando unicamente las secciones autorizadas por los permisos efectivos del actor.
 */
final class ExpedienteDigitalView {
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private ExpedienteDigitalView() {}

    static VBox construirExpediente(
            Stage owner,
            Usuario actor,
            ExpedientePersona expediente,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual) {
        Objects.requireNonNull(expediente, "El expediente es obligatorio.");
        Persona persona = expediente.persona();
        boolean activo = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;
        List<Visita> visitas = expediente.visitas().orElse(List.of());
        boolean dentro = visitas.stream().anyMatch(v -> v.estado() == Visita.EstadoVisita.DENTRO);

        // Cabecera moderna del expediente
        Node avatar = AvataresSica.crearAvatar(persona, 76);
        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("page-title");
        nombre.setStyle("-fx-font-size: 21px;");

        Label sub = new Label(
                persona.documentoIdentidad() + "  ·  "
                        + (persona.empresa() == null ? "Visitante externo" : persona.empresa().nombre())
                        + "  ·  "
                        + (persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado"));
        sub.getStyleClass().add("help-copy");

        Label chipAcceso = new Label(activo ? "✓ Activo" : "⊘ Ingreso prohibido");
        chipAcceso.getStyleClass().addAll("status-chip", activo ? "status-success" : "status-danger");
        chipAcceso.setMaxWidth(Region.USE_PREF_SIZE);

        Label chipPresencia = new Label(dentro ? "● Dentro del complejo" : "○ Fuera del complejo");
        chipPresencia.getStyleClass().addAll("status-chip", dentro ? "status-info" : "status-neutral");
        chipPresencia.setMaxWidth(Region.USE_PREF_SIZE);

        HBox chips = new HBox(8, chipAcceso, chipPresencia);
        VBox cabeceraTexto = new VBox(5, nombre, sub, chips);
        HBox.setHgrow(cabeceraTexto, Priority.ALWAYS);

        Button btnCarne = new Button("Carné imprimible");
        btnCarne.getStyleClass().add("quick-action-button");
        btnCarne.setOnAction(e -> PlantillasCredencialesView.mostrarVistaImpresionCarne(
                owner, configActual.get(), persona));

        HBox cabecera = new HBox(16, avatar, cabeceraTexto, btnCarne);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().add("expediente-header");

        // Pestanas segun permisos reales (Optional.empty() => seccion restringida)
        TabPane pestanas = new TabPane();
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().add("report-tabs");

        pestanas.getTabs().add(new Tab("Resumen", construirResumen(expediente)));

        if (expediente.visitas().isPresent()) {
            pestanas.getTabs().add(new Tab("Línea de tiempo", construirTimeline(
                    owner, actor, persona, expedienteService, qrService, configActual)));
            pestanas.getTabs().add(new Tab("Visitas (" + visitas.size() + ")",
                    construirTabVisitas(owner, actor, visitas, expedienteService, qrService, configActual)));
        }

        pestanas.getTabs().add(new Tab("Credenciales", construirTabCredenciales(
                owner, persona, visitas, qrService, configActual)));

        pestanas.getTabs().add(new Tab("Fotografías y evidencias",
                construirGaleriaEvidencias(persona)));

        if (expediente.incidentes().isPresent()) {
            List<Incidente> incs = expediente.incidentes().get();
            pestanas.getTabs().add(new Tab("Incidentes (" + incs.size() + ")",
                    construirTabIncidentes(incs)));
        }

        VBox.setVgrow(pestanas, Priority.ALWAYS);
        return new VBox(12, cabecera, pestanas);
    }

    private static ScrollPane construirResumen(ExpedientePersona expediente) {
        Persona p = expediente.persona();
        List<Visita> visitas = expediente.visitas().orElse(List.of());
        long entradas = visitas.stream().filter(v -> v.fechaEntrada() != null).count();
        long salidas = visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.FUERA).count();
        long autoCierres = visitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA).count();

        FlowPane kpis = new FlowPane(12, 12);
        if (expediente.visitas().isPresent()) {
            kpis.getChildren().addAll(
                    crearMiniKpi("Visitas registradas", Integer.toString(visitas.size()), "metric-blue"),
                    crearMiniKpi("Entradas", Long.toString(entradas), "metric-teal"),
                    crearMiniKpi("Salidas normales", Long.toString(salidas), "metric-violet"),
                    crearMiniKpi("Salidas regularizadas", Long.toString(autoCierres), "metric-amber"));
        }
        if (expediente.incidentes().isPresent()) {
            kpis.getChildren().add(crearMiniKpi(
                    "Incidentes", Integer.toString(expediente.incidentes().get().size()), "metric-rose"));
        }

        GridPane info = new GridPane();
        info.setHgap(24);
        info.setVgap(10);
        info.getStyleClass().add("expediente-header");
        agregarPar(info, 0, 0, "Nombre completo", p.nombre());
        agregarPar(info, 1, 0, "Documento de identidad", p.documentoIdentidad());
        agregarPar(info, 0, 1, "Empresa vinculada", p.empresa() == null ? "Sin empresa" : p.empresa().nombre());
        agregarPar(info, 1, 1, "Categoría", p.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado");
        agregarPar(info, 0, 2, "Estado de acceso", p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO ? "Activo" : "Ingreso prohibido");
        agregarPar(info, 1, 2, "Referencia de perfil", AvataresSica.esReferenciaLocalSegura(p.urlFoto())
                ? "Avatar sintético local de demostración" : (p.urlFoto() == null ? "Sin referencia registrada" : "Referencia URL heredada (no cargada automáticamente)"));

        VBox cuerpo = new VBox(14, kpis, info);
        cuerpo.getStyleClass().add("module-overview");
        return envolverScroll(cuerpo);
    }

    private static VBox construirTimeline(
            Stage owner,
            Usuario actor,
            Persona persona,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual) {
        DatePicker desde = new DatePicker();
        desde.setPromptText("Desde");
        desde.setPrefWidth(130);
        desde.setEditable(false);
        DatePicker hasta = new DatePicker();
        hasta.setPromptText("Hasta");
        hasta.setPrefWidth(130);
        hasta.setEditable(false);

        ComboBox<String> tipo = new ComboBox<>();
        tipo.getItems().addAll("Todos los movimientos", "Entrada", "Salida", "Cierre automático");
        tipo.setValue("Todos los movimientos");

        VBox lista = new VBox(8);
        Label estadoLista = new Label();
        estadoLista.getStyleClass().add("panel-subtitle");

        Runnable cargar = () -> {
            TipoMovimiento tipoEnum = switch (tipo.getValue()) {
                case "Entrada" -> TipoMovimiento.ENTRADA;
                case "Salida" -> TipoMovimiento.SALIDA;
                case "Cierre automático" -> TipoMovimiento.CIERRE_POR_SISTEMA;
                default -> null;
            };
            FiltroHistorial filtro;
            try {
                filtro = new FiltroHistorial(desde.getValue(), hasta.getValue(), tipoEnum, null, null, null);
            } catch (IllegalArgumentException ex) {
                estadoLista.setText("⚠ " + ex.getMessage());
                return;
            }
            estadoLista.setText("Consultando historial cronológico…");
            Task<List<Movimiento>> task = new Task<>() {
                @Override
                protected List<Movimiento> call() {
                    return expedienteService.consultarHistorial(actor, persona.id(), filtro);
                }
            };
            task.setOnSucceeded(ev -> {
                List<Movimiento> movs = task.getValue();
                lista.getChildren().clear();
                estadoLista.setText(movs.size() + (movs.size() == 1 ? " movimiento registrado" : " movimientos registrados"));
                if (movs.isEmpty()) {
                    Label vacio = new Label("No hay movimientos registrados para los filtros seleccionados.");
                    vacio.getStyleClass().add("empty-state");
                    lista.getChildren().add(vacio);
                    return;
                }
                movs.stream().limit(80).forEach(m -> lista.getChildren().add(
                        crearFilaTimeline(m, () -> abrirDetalleVisitaAsync(
                                owner, actor, m.visitaId(), expedienteService, qrService, configActual))));
                if (movs.size() > 80) {
                    Label mas = new Label("Mostrando los 80 movimientos más recientes de " + movs.size()
                            + ". Usa el rango de fechas para acotar.");
                    mas.getStyleClass().add("panel-subtitle");
                    lista.getChildren().add(mas);
                }
            });
            task.setOnFailed(ev -> estadoLista.setText("⚠ No se pudo cargar el historial."));
            Thread h = new Thread(task, "sica-expediente-timeline");
            h.setDaemon(true);
            h.start();
        };

        Button btnFiltrar = new Button("Aplicar filtros");
        btnFiltrar.getStyleClass().add("quick-action-button");
        btnFiltrar.setOnAction(e -> cargar.run());
        Button btnLimpiar = new Button("Limpiar");
        btnLimpiar.getStyleClass().add("quick-action-button");
        btnLimpiar.setOnAction(e -> {
            desde.setValue(null);
            hasta.setValue(null);
            tipo.setValue("Todos los movimientos");
            cargar.run();
        });

        FlowPane barra = new FlowPane(8, 8, desde, hasta, tipo, btnFiltrar, btnLimpiar);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("visit-filters");

        ScrollPane scroll = envolverScroll(lista);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        VBox contenedor = new VBox(10, barra, estadoLista, scroll);
        contenedor.getStyleClass().add("module-overview");
        cargar.run();
        return contenedor;
    }

    private static HBox crearFilaTimeline(Movimiento m, Runnable alAbrirVisita) {
        String icono;
        String claseDot;
        String titulo;
        switch (m.tipo()) {
            case ENTRADA -> {
                icono = "↪";
                claseDot = "timeline-dot-entry";
                titulo = "Entrada registrada";
            }
            case SALIDA -> {
                icono = "✓";
                claseDot = "timeline-dot-exit";
                titulo = "Salida registrada";
            }
            case CIERRE_POR_SISTEMA -> {
                icono = "!";
                claseDot = "timeline-dot-auto";
                titulo = "Regularización automática (Salida olvidada)";
            }
            default -> {
                icono = "•";
                claseDot = "timeline-dot-exit";
                titulo = m.tipo().name();
            }
        }
        Label dot = new Label(icono);
        dot.getStyleClass().addAll("timeline-dot", claseDot);
        Label lblTitulo = new Label(titulo + "  ·  Visita #" + m.visitaId());
        lblTitulo.getStyleClass().add("record-name");
        Label lblFecha = new Label(m.fecha().format(FECHA_HORA));
        lblFecha.getStyleClass().add("record-date");
        VBox textos = new VBox(2, lblTitulo, lblFecha);
        HBox.setHgrow(textos, Priority.ALWAYS);

        Button btnDetalle = new Button("Ver visita");
        btnDetalle.getStyleClass().add("quick-action-button");
        btnDetalle.setOnAction(e -> alAbrirVisita.run());

        HBox fila = new HBox(12, dot, textos, btnDetalle);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.getStyleClass().add("timeline-item");
        return fila;
    }

    private static VBox construirTabVisitas(
            Stage owner,
            Usuario actor,
            List<Visita> visitas,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual) {
        TablaPaginada<Visita> tabla = new TablaPaginada<>(
                visitas,
                v -> "Visita #" + v.id() + " · " + v.estado().nombreEnCatalogo()
                        + " · Programada: " + v.fechaVisitaProgramada().format(FECHA_HORA)
                        + " · Anfitrión: " + (v.funcionarioAnfitrion() == null
                                ? "Sin asignar" : v.funcionarioAnfitrion().nombre()),
                Visita::id,
                List.of(
                        ComponentesSica.columnaNumerica("ID", 54, v -> v.id().toString()),
                        ComponentesSica.columna("Programada", 135, v -> v.fechaVisitaProgramada().format(FECHA_HORA)),
                        ComponentesSica.columna("Entrada", 130, v -> v.fechaEntrada() == null ? "—" : v.fechaEntrada().format(FECHA_HORA)),
                        ComponentesSica.columna("Salida", 130, v -> v.fechaSalida() == null ? "—" : v.fechaSalida().format(FECHA_HORA)),
                        ComponentesSica.columna("Estado", 190, v -> v.estado().nombreEnCatalogo())),
                "visita", "visitas");

        Button btnFicha = new Button("Abrir ficha de visita");
        btnFicha.getStyleClass().add("quick-action-button");
        btnFicha.disableProperty().bind(tabla.tabla().getSelectionModel().selectedItemProperty().isNull());
        btnFicha.setOnAction(e -> {
            Visita v = tabla.tabla().getSelectionModel().getSelectedItem();
            if (v != null) {
                abrirDetalleVisitaAsync(owner, actor, v.id(), expedienteService, qrService, configActual);
            }
        });
        tabla.agregarAccionContextual(btnFicha);
        return tabla;
    }

    private static ScrollPane construirTabCredenciales(
            Stage owner,
            Persona persona,
            List<Visita> visitas,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual) {
        VBox carne = PlantillasCredencialesView.crearTarjetaCarne(persona);
        Button btnImprimir = new Button("Vista previa de impresión del carné");
        btnImprimir.getStyleClass().add("quick-action-button");
        btnImprimir.setOnAction(e -> PlantillasCredencialesView.mostrarVistaImpresionCarne(
                owner, configActual.get(), persona));

        VBox contenedor = new VBox(14, carne, btnImprimir);
        visitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.APROBADO)
                .findFirst()
                .ifPresent(aprobada -> {
                    Label tituloPase = new Label("Pase de visita aprobada vigente");
                    tituloPase.getStyleClass().add("section-title");
                    contenedor.getChildren().addAll(
                            new Separator(),
                            tituloPase,
                            PlantillasCredencialesView.crearPlantillaPaseVisita(aprobada, qrService));
                });
        contenedor.getStyleClass().add("module-overview");
        return envolverScroll(contenedor);
    }

    private static ScrollPane construirGaleriaEvidencias(Persona persona) {
        Node perfil = AvataresSica.crearAvatar(persona, 112);
        Label notaPerfil = new Label(AvataresSica.esReferenciaLocalSegura(persona.urlFoto())
                ? "Avatar sintético local de demostración (no constituye captura real ni plantilla biométrica)."
                : "Sin fotografía local verificada. Por seguridad, SICA no carga URLs externas sin autorización.");
        notaPerfil.setWrapText(true);
        notaPerfil.getStyleClass().add("help-copy");
        HBox filaPerfil = new HBox(16, perfil, notaPerfil);
        filaPerfil.setAlignment(Pos.CENTER_LEFT);
        filaPerfil.getStyleClass().add("evidence-card");

        Label tituloGaleria = new Label("Galería de evidencias fotográficas de movimientos");
        tituloGaleria.getStyleClass().add("section-title");
        Label estadoGaleria = new Label(
                "No existen evidencias fotográficas almacenadas en el esquema actual. "
                        + "La captura y consulta de evidencias asociadas a entradas/salidas e incidentes "
                        + "está definida en la propuesta aditiva (docs/expedientes-digitales.md) "
                        + "y se activará únicamente tras autorización de esquema y cámara.");
        estadoGaleria.setWrapText(true);
        estadoGaleria.getStyleClass().add("empty-state");

        VBox box = new VBox(14, new Label("Fotografía de perfil"), filaPerfil, tituloGaleria, estadoGaleria);
        box.getStyleClass().add("module-overview");
        return envolverScroll(box);
    }

    private static VBox construirTabIncidentes(List<Incidente> incidentes) {
        return new TablaPaginada<>(
                incidentes,
                i -> "Incidente #" + i.id() + " · Visita #" + i.visita().id()
                        + " · " + i.fecha().format(FECHA_HORA) + "\n" + i.descripcion(),
                Incidente::id,
                List.of(
                        ComponentesSica.columnaNumerica("ID", 54, i -> i.id().toString()),
                        ComponentesSica.columnaNumerica("Visita", 64, i -> i.visita().id().toString()),
                        ComponentesSica.columna("Fecha", 135, i -> i.fecha().format(FECHA_HORA)),
                        ComponentesSica.columna("Descripción", 320, Incidente::descripcion)),
                "incidente", "incidentes");
    }

    private static void abrirDetalleVisitaAsync(
            Stage owner,
            Usuario actor,
            int visitaId,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual) {
        Task<ExpedienteVisita> task = new Task<>() {
            @Override
            protected ExpedienteVisita call() {
                return expedienteService.consultarVisita(actor, visitaId);
            }
        };
        task.setOnSucceeded(ev -> {
            ExpedienteVisita expVisita = task.getValue();
            Dialog<Void> dialogo = new Dialog<>();
            dialogo.initOwner(owner);
            TemaSica.aplicar(dialogo.getDialogPane(), configActual.get());
            dialogo.getDialogPane().getStyleClass().add("sica-dialog");
            dialogo.setTitle("Expediente de visita #" + visitaId);
            dialogo.setHeaderText(null);
            dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

            VBox pase = PlantillasCredencialesView.crearPlantillaPaseVisita(expVisita.visita(), qrService);
            VBox movsBox = new VBox(6);
            Label tMov = new Label("Movimientos de la visita (" + expVisita.movimientos().size() + ")");
            tMov.getStyleClass().add("section-title");
            movsBox.getChildren().add(tMov);
            if (expVisita.movimientos().isEmpty()) {
                movsBox.getChildren().add(new Label("Sin movimientos de entrada/salida registrados."));
            } else {
                for (Movimiento m : expVisita.movimientos()) {
                    movsBox.getChildren().add(new Label("• " + m.tipo().name() + " · " + m.fecha().format(FECHA_HORA)));
                }
            }
            VBox cuerpo = new VBox(12, pase, movsBox);
            cuerpo.setPrefWidth(640);
            cuerpo.getStyleClass().add("dialog-fields");
            dialogo.getDialogPane().setContent(cuerpo);
            dialogo.showAndWait();
        });
        Thread h = new Thread(task, "sica-expediente-visita");
        h.setDaemon(true);
        h.start();
    }

    private static VBox crearMiniKpi(String titulo, String valor, String estilo) {
        Label t = new Label(titulo);
        t.getStyleClass().add("metric-title");
        Label v = new Label(valor);
        v.getStyleClass().add("metric-value");
        v.setStyle("-fx-font-size: 22px;");
        VBox card = new VBox(4, t, v);
        card.getStyleClass().addAll("metric-card", estilo);
        card.setPrefWidth(175);
        return card;
    }

    private static void agregarPar(GridPane g, int col, int fila, String k, String v) {
        Label lk = new Label(k);
        lk.getStyleClass().add("panel-subtitle");
        Label lv = new Label(v == null || v.isBlank() ? "—" : v);
        lv.getStyleClass().add("record-name");
        lv.setWrapText(true);
        VBox box = new VBox(2, lk, lv);
        GridPane.setHgrow(box, Priority.ALWAYS);
        g.add(box, col, fila);
    }

    private static ScrollPane envolverScroll(Node n) {
        ScrollPane s = new ScrollPane(n);
        s.setFitToWidth(true);
        s.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        s.getStyleClass().add("home-scroll");
        return s;
    }
}
