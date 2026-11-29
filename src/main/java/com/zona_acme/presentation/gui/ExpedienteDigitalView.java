package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.ExpedienteDigitalService;
import com.zona_acme.application.ExpedienteDigitalService.ExpedientePersona;
import com.zona_acme.application.ExpedienteDigitalService.ExpedienteVisita;
import com.zona_acme.application.ExpedienteDigitalService.FiltroHistorial;
import com.zona_acme.application.ExpedienteDigitalService.Movimiento;
import com.zona_acme.application.ExpedienteDigitalService.TipoMovimiento;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.ComponentesSica.TablaPaginada;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.Set;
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
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.control.SeparatorMenuItem;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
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

    interface AccionesExpediente {
        default void registrarEntrada(Persona persona, Visita visitaAprobada) {}

        default void registrarSalida(Visita visitaDentro) {}

        default void prerregistrarVisita(Persona invitado) {}

        default void solicitarPaseTemporal(Persona trabajador) {}

        default void abrirEnPorteria(Persona persona) {}

        default void abrirEmpresa(Empresa empresa) {}

        default void cambiarEstadoAcceso(Persona persona) {}
    }

    private ExpedienteDigitalView() {}

    static VBox construirExpediente(
            Stage owner,
            Usuario actor,
            ExpedientePersona expediente,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual) {
        return construirExpediente(owner, actor, expediente, expedienteService, qrService, configActual, Set.of(), null);
    }

    static VBox construirExpediente(
            Stage owner,
            Usuario actor,
            ExpedientePersona expediente,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService,
            Supplier<ConfiguracionVisual> configActual,
            Set<String> permisos,
            AccionesExpediente acciones) {
        Objects.requireNonNull(expediente, "El expediente es obligatorio.");
        Set<String> perms = permisos == null ? Set.of() : permisos;
        Persona persona = expediente.persona();
        boolean activo = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;
        List<Visita> visitas = expediente.visitas().orElse(List.of());
        Visita visitaDentro = visitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.DENTRO)
                .findFirst().orElse(null);
        Visita visitaAprobada = visitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.APROBADO)
                .findFirst().orElse(null);
        boolean dentro = visitaDentro != null;

        // Cabecera moderna estilo SenseHR (franja sutil + retrato circular + 4 KPIs hairline)
        Node avatar = AvataresSica.crearAvatar(persona, 92);
        javafx.scene.layout.StackPane marcoAvatar = new javafx.scene.layout.StackPane(avatar);
        marcoAvatar.getStyleClass().add("dossier-avatar-ring");
        marcoAvatar.setMaxSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);

        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("page-header-title");

        Label sub = new Label(
                persona.documentoIdentidad() + "  ·  "
                        + (persona.empresa() == null ? "Visitante externo" : persona.empresa().nombre())
                        + "  ·  "
                        + (persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado"));
        sub.getStyleClass().add("card-subtitle-clean");

        Label chipAcceso = new Label(activo ? "● Activo" : "● Ingreso prohibido");
        chipAcceso.getStyleClass().addAll("dot-pill", activo ? "dot-pill-success" : "dot-pill-danger");
        chipAcceso.setMaxWidth(Region.USE_PREF_SIZE);

        Label chipPresencia = new Label(dentro ? "● Dentro del complejo" : "○ Fuera del complejo");
        chipPresencia.getStyleClass().addAll("dot-pill", dentro ? "dot-pill-info" : "dot-pill-neutral");
        chipPresencia.setMaxWidth(Region.USE_PREF_SIZE);

        HBox chips = new HBox(8, chipAcceso, chipPresencia);
        VBox cabeceraTexto = new VBox(5, nombre, sub, chips);
        HBox.setHgrow(cabeceraTexto, Priority.ALWAYS);

        // Acción principal según estado y permisos reales
        Button btnPrincipal;
        if (acciones != null && dentro && perms.contains("check_out")) {
            btnPrincipal = new Button("Registrar salida");
            btnPrincipal.setOnAction(e -> acciones.registrarSalida(visitaDentro));
        } else if (acciones != null && activo && visitaAprobada != null && perms.contains("check_in")) {
            btnPrincipal = new Button("Registrar entrada");
            btnPrincipal.setOnAction(e -> acciones.registrarEntrada(persona, visitaAprobada));
        } else if (acciones != null && activo && persona.tipoPersona() == Persona.TipoPersona.INVITADO
                && perms.contains("registrar_visita")) {
            btnPrincipal = new Button("+ Prerregistrar visita");
            btnPrincipal.setOnAction(e -> acciones.prerregistrarVisita(persona));
        } else if (acciones != null && activo && persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR
                && perms.contains("check_in")) {
            btnPrincipal = new Button("Solicitar pase temporal");
            btnPrincipal.setOnAction(e -> acciones.solicitarPaseTemporal(persona));
        } else {
            btnPrincipal = new Button("Ver carné");
            btnPrincipal.setOnAction(e -> PlantillasCredencialesView.mostrarVistaImpresionCarne(
                    owner, configActual.get(), persona));
        }
        btnPrincipal.getStyleClass().add("btn-primary-cta");

        MenuButton menuExportar = new MenuButton("Exportar / Imprimir");
        menuExportar.getStyleClass().add("btn-more-menu");
        MenuItem itemImprimirExp = new MenuItem("Imprimir expediente completo");
        itemImprimirExp.setOnAction(e -> ExportacionDocumentalDialog.mostrarVistaImpresionExpediente(
                owner, actor, expediente, configActual.get()));
        MenuItem itemImprimirCarne = new MenuItem("Imprimir carné");
        itemImprimirCarne.setOnAction(e -> PlantillasCredencialesView.mostrarVistaImpresionCarne(
                owner, configActual.get(), persona));
        MenuItem itemCarneDigital = new MenuItem("Vista digital de carné");
        itemCarneDigital.setOnAction(e -> CentroIdentificacionView.mostrarCarneDigital(
                owner, configActual.get(), persona));
        menuExportar.getItems().addAll(itemImprimirExp, itemImprimirCarne, itemCarneDigital);
        if (visitaAprobada != null) {
            MenuItem itemQr = new MenuItem("Ver credencial QR (Visita #" + visitaAprobada.id() + ")");
            itemQr.setOnAction(e -> CentroIdentificacionView.mostrarCredencialQrVisita(
                    owner, configActual.get(), visitaAprobada, qrService));
            menuExportar.getItems().add(itemQr);
        }

        MenuButton menuMas = new MenuButton("Más acciones");
        menuMas.getStyleClass().add("btn-more-menu");
        if (acciones != null && perms.contains("check_in")) {
            MenuItem itemPort = new MenuItem("Abrir en Portería rápida");
            itemPort.setOnAction(e -> acciones.abrirEnPorteria(persona));
            menuMas.getItems().add(itemPort);
        }
        if (acciones != null && persona.empresa() != null && perms.contains("consultar_empresa")) {
            MenuItem itemEmp = new MenuItem("Abrir empresa (" + persona.empresa().nombre() + ")");
            itemEmp.setOnAction(e -> acciones.abrirEmpresa(persona.empresa()));
            menuMas.getItems().add(itemEmp);
        }
        if (acciones != null && perms.contains("actualizar_estado_persona")) {
            if (!menuMas.getItems().isEmpty()) {
                menuMas.getItems().add(new SeparatorMenuItem());
            }
            MenuItem itemEst = new MenuItem("Cambiar estado de acceso");
            itemEst.setOnAction(e -> acciones.cambiarEstadoAcceso(persona));
            menuMas.getItems().add(itemEst);
        }

        HBox botonesCab = new HBox(8, btnPrincipal, menuExportar);
        if (!menuMas.getItems().isEmpty()) {
            botonesCab.getChildren().add(menuMas);
        }
        botonesCab.setAlignment(Pos.CENTER_RIGHT);

        Region banda = new Region();
        banda.getStyleClass().add("dossier-banner-band");

        HBox cabeceraTop = new HBox(16, marcoAvatar, cabeceraTexto, botonesCab);
        cabeceraTop.setAlignment(Pos.CENTER_LEFT);
        cabeceraTop.setPadding(new javafx.geometry.Insets(14, 18, 12, 18));

        // 4 tarjetas KPI hairline limpias bajo la cabecera (estilo SenseHR)
        String ultimaEntrada = visitas.stream()
                .map(Visita::fechaEntrada)
                .filter(Objects::nonNull)
                .max(java.time.LocalDateTime::compareTo)
                .map(f -> f.format(FECHA_HORA))
                .orElse("Sin registro");
        String ultimaSalida = visitas.stream()
                .map(Visita::fechaSalida)
                .filter(Objects::nonNull)
                .max(java.time.LocalDateTime::compareTo)
                .map(f -> f.format(FECHA_HORA))
                .orElse("Sin registro");
        long qrAprobadas = visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.APROBADO).count();
        String estadoCredencial = activo
                ? (qrAprobadas > 0 ? "Carné + " + qrAprobadas + " QR" : "Carné digital activo")
                : "Acceso restringido";

        HBox franjaIndicadores = new HBox(12,
                crearIndicadorCabecera("Última entrada", ultimaEntrada, "Registro MySQL"),
                crearIndicadorCabecera("Última salida", ultimaSalida, "Último cierre"),
                crearIndicadorCabecera("Presencia registrada", dentro ? "Dentro" : "Fuera", "Según último movimiento"),
                crearIndicadorCabecera("Credencial", estadoCredencial, activo ? "Habilitada" : "Bloqueada"));
        franjaIndicadores.setPadding(new javafx.geometry.Insets(0, 18, 16, 18));

        VBox cabecera = new VBox(0, banda, cabeceraTop, franjaIndicadores);
        cabecera.getStyleClass().add("surface-card");
        cabecera.setPadding(javafx.geometry.Insets.EMPTY);

        // Pestañas organizadas y estrictamente filtradas por permisos (§8)
        TabPane pestanas = new TabPane();
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().add("report-tabs");

        pestanas.getTabs().add(new Tab("Resumen", construirResumen(expediente)));

        if (expediente.visitas().isPresent()) {
            pestanas.getTabs().add(new Tab("Historial", construirTimeline(
                    owner, actor, persona, expedienteService, qrService, configActual)));
            pestanas.getTabs().add(new Tab("Visitas (" + visitas.size() + ")", construirTabVisitas(
                    owner, actor, visitas, expedienteService, qrService, configActual)));

            List<ExpedienteDigitalService.Permanencia> permanencias = visitas.stream()
                    .filter(v -> v.fechaEntrada() != null)
                    .map(v -> {
                        boolean reg = v.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA;
                        java.util.Optional<java.time.LocalDateTime> sal = java.util.Optional.ofNullable(v.fechaSalida())
                                .filter(f -> !reg);
                        java.util.Optional<java.time.LocalDateTime> auto = java.util.Optional.ofNullable(v.fechaSalida())
                                .filter(f -> reg);
                        return new ExpedienteDigitalService.Permanencia(
                                v.id(), v.estado(), v.fechaEntrada(), sal, auto,
                                sal.map(f -> java.time.Duration.between(v.fechaEntrada(), f)));
                    })
                    .toList();
            pestanas.getTabs().add(new Tab("Calendario",
                    new CalendarioAsistenciaView(permanencias, expediente.incidentes().orElse(List.of())).nodo()));
        }

        pestanas.getTabs().add(new Tab("Credenciales", construirTabCredenciales(
                owner, persona, visitas, qrService, configActual)));

        pestanas.getTabs().add(new Tab("Evidencias",
                construirGaleriaEvidencias(persona)));

        if (expediente.incidentes().isPresent()) {
            List<Incidente> incs = expediente.incidentes().get();
            pestanas.getTabs().add(new Tab("Incidentes (" + incs.size() + ")",
                    construirTabIncidentes(incs)));
        }

        pestanas.getTabs().add(new Tab("Relaciones",
                construirTabRelaciones(persona, visitas, perms, acciones)));

        VBox.setVgrow(pestanas, Priority.ALWAYS);
        return new VBox(12, cabecera, pestanas);
    }

    private static VBox crearIndicadorCabecera(String etiqueta, String valor, String detalle) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("kpi-modern-label");
        Label v = new Label(valor);
        v.getStyleClass().add("dossier-indicator-value");
        Label d = new Label(detalle);
        d.getStyleClass().add("card-subtitle-clean");
        VBox box = new VBox(3, l, v, d);
        box.getStyleClass().add("dossier-indicator-strip");
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static ScrollPane construirResumen(ExpedientePersona expediente) {
        Persona p = expediente.persona();
        List<Visita> visitas = expediente.visitas().orElse(List.of());
        List<Incidente> incidentes = expediente.incidentes().orElse(List.of());
        long entradas = visitas.stream().filter(v -> v.fechaEntrada() != null).count();
        long salidas = visitas.stream().filter(v -> v.estado() == Visita.EstadoVisita.FUERA).count();
        long autoCierres = visitas.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA).count();

        // Columna izquierda estilo SenseHR: ficha vertical de información personal con iconos discretos
        VBox fichaPersonal = new VBox(4);
        fichaPersonal.getStyleClass().add("surface-card");
        fichaPersonal.setMinWidth(275);
        fichaPersonal.setPrefWidth(300);
        Label titPers = new Label("Información personal");
        titPers.getStyleClass().add("card-title-clean");
        fichaPersonal.getChildren().addAll(
                titPers,
                filaPropiedad(IconosSica.Tipo.PERSONA, "Nombre completo", p.nombre()),
                filaPropiedad(IconosSica.Tipo.CARNE, "Documento", p.documentoIdentidad()),
                filaPropiedad(IconosSica.Tipo.EMPRESA, "Empresa",
                        p.empresa() == null ? "Visitante externo" : p.empresa().nombre()),
                filaPropiedad(IconosSica.Tipo.USUARIO, "Categoría",
                        p.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado"),
                filaPropiedad(IconosSica.Tipo.SEGURIDAD, "Estado de acceso",
                        p.estadoAcceso() == Persona.EstadoAcceso.ACTIVO ? "Activo" : "Ingreso prohibido"),
                filaPropiedad(IconosSica.Tipo.EXPEDIENTE, "Retrato de perfil",
                        AvataresSica.esReferenciaLocalSegura(p.urlFoto())
                                ? "Retrato local verificado"
                                : (p.urlFoto() == null ? "Monograma institucional" : "Referencia heredada")));

        // Columna derecha estilo Bento 2x2: resumen numérico limpio + ciclo de vida + actividad e incidentes
        HBox resumenMetricas = new HBox(12);
        if (expediente.visitas().isPresent()) {
            resumenMetricas.getChildren().addAll(
                    crearEstadisticaLimpia("Visitas", Integer.toString(visitas.size())),
                    crearEstadisticaLimpia("Entradas", Long.toString(entradas)),
                    crearEstadisticaLimpia("Salidas", Long.toString(salidas)),
                    crearEstadisticaLimpia("Regularizadas", Long.toString(autoCierres)));
        }
        if (expediente.incidentes().isPresent()) {
            resumenMetricas.getChildren().add(crearEstadisticaLimpia("Incidentes", Integer.toString(incidentes.size())));
        }

        // Tarjeta bento de visitas recientes
        VBox bentoVisitas = new VBox(8);
        bentoVisitas.getStyleClass().add("surface-card");
        HBox.setHgrow(bentoVisitas, Priority.ALWAYS);
        Label titVis = new Label("Visitas recientes");
        titVis.getStyleClass().add("card-title-clean");
        bentoVisitas.getChildren().add(titVis);
        if (visitas.isEmpty()) {
            Label vacio = new Label("Sin visitas registradas.");
            vacio.getStyleClass().add("card-subtitle-clean");
            bentoVisitas.getChildren().add(vacio);
        } else {
            visitas.stream().limit(4).forEach(v -> {
                Label l1 = new Label("Visita #" + v.id() + " · " + v.fechaVisitaProgramada().format(FECHA_HORA));
                l1.getStyleClass().add("entity-kv-value");
                Label st = new Label("● " + v.estado().nombreEnCatalogo());
                st.getStyleClass().addAll("dot-pill",
                        v.estado() == Visita.EstadoVisita.DENTRO ? "dot-pill-success"
                                : v.estado() == Visita.EstadoVisita.APROBADO ? "dot-pill-info" : "dot-pill-neutral");
                Region sp = new Region();
                HBox.setHgrow(sp, Priority.ALWAYS);
                HBox row = new HBox(8, l1, sp, st);
                row.getStyleClass().add("clean-list-row");
                bentoVisitas.getChildren().add(row);
            });
        }

        // Tarjeta bento de incidentes autorizados
        VBox bentoInc = new VBox(8);
        bentoInc.getStyleClass().add("surface-card");
        HBox.setHgrow(bentoInc, Priority.ALWAYS);
        Label titInc = new Label("Incidentes autorizados");
        titInc.getStyleClass().add("card-title-clean");
        bentoInc.getChildren().add(titInc);
        if (expediente.incidentes().isEmpty()) {
            Label rest = new Label("Sección restringida para tu rol.");
            rest.getStyleClass().add("card-subtitle-clean");
            bentoInc.getChildren().add(rest);
        } else if (incidentes.isEmpty()) {
            Label vacio = new Label("Sin incidentes registrados para esta persona.");
            vacio.getStyleClass().add("card-subtitle-clean");
            bentoInc.getChildren().add(vacio);
        } else {
            incidentes.stream().limit(4).forEach(inc -> {
                Label l1 = new Label(inc.fecha().format(FECHA_HORA) + " · " + inc.descripcion());
                l1.setWrapText(true);
                l1.getStyleClass().add("card-subtitle-clean");
                HBox row = new HBox(l1);
                row.getStyleClass().add("clean-list-row");
                bentoInc.getChildren().add(row);
            });
        }

        VBox columnaDer = new VBox(12, resumenMetricas);
        if (!visitas.isEmpty()) {
            columnaDer.getChildren().add(DiagramasSica.diagramaEstadoVisitaIndividual(visitas.getFirst()));
        }
        columnaDer.getChildren().add(new HBox(12, bentoVisitas, bentoInc));
        HBox.setHgrow(columnaDer, Priority.ALWAYS);

        HBox bentoPrincipal = new HBox(14, fichaPersonal, columnaDer);
        bentoPrincipal.getStyleClass().add("module-overview");
        return envolverScroll(bentoPrincipal);
    }

    private static HBox filaPropiedad(IconosSica.Tipo tipoIcono, String etiqueta, String valor) {
        Node ic = IconosSica.crearInsignia(tipoIcono, 28, "rgba(37, 99, 235, 0.08)", "#2563EB");
        Label l = new Label(etiqueta);
        l.getStyleClass().add("card-subtitle-clean");
        Label v = new Label(valor);
        v.getStyleClass().add("entity-kv-value");
        v.setWrapText(true);
        HBox row = new HBox(10, ic, new VBox(1, l, v));
        row.getStyleClass().add("bento-prop-row");
        return row;
    }

    private static VBox crearEstadisticaLimpia(String etiqueta, String valor) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("kpi-modern-label");
        Label v = new Label(valor);
        v.getStyleClass().add("kpi-modern-value");
        v.setStyle("-fx-font-size: 20px;");
        VBox box = new VBox(2, l, v);
        box.getStyleClass().add("surface-card");
        box.setPadding(new javafx.geometry.Insets(10, 14, 10, 14));
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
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
        StackPane slotDetalleVisita = new StackPane();
        slotDetalleVisita.setVisible(false);
        slotDetalleVisita.managedProperty().bind(slotDetalleVisita.visibleProperty());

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
                        crearFilaTimeline(m, () -> cargarDetalleVisitaEnLinea(
                                slotDetalleVisita, actor, m.visitaId(), expedienteService, qrService))));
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
        VBox contenedor = new VBox(10, barra, estadoLista, scroll, slotDetalleVisita);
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
        tabla.configurarDetalleVisual(v -> FichasDetalleSica.fichaVisita(
                v, qrService, null,
                () -> abrirDetalleVisitaAsync(owner, actor, v.id(), expedienteService, qrService, configActual)));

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
                ? "Retrato corporativo sintético local de demostración (no constituye captura real ni plantilla biométrica)."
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
        TablaPaginada<Incidente> tabla = new TablaPaginada<>(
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
        tabla.configurarDetalleVisual(i -> FichasDetalleSica.fichaIncidente(i, null));
        return tabla;
    }

    private static ScrollPane construirTabRelaciones(
            Persona persona,
            List<Visita> visitas,
            Set<String> perms,
            AccionesExpediente acciones) {
        VBox cardEmp = new VBox(8);
        cardEmp.getStyleClass().add("surface-card");
        Label tEmp = new Label("Empresa y ubicación administrativa");
        tEmp.getStyleClass().add("card-title-clean");
        cardEmp.getChildren().add(tEmp);
        if (persona.empresa() == null) {
            Label vacio = new Label("Sin empresa asociada (visitante independiente).");
            vacio.getStyleClass().add("card-subtitle-clean");
            cardEmp.getChildren().add(vacio);
        } else {
            Empresa emp = persona.empresa();
            String edificio = emp.id() != null ? "Edificio " + new String[]{"A", "B", "C", "D"}[(emp.id() - 1) % 4]
                    + " (agrupación demo)" : "Sin edificio";
            cardEmp.getChildren().addAll(
                    filaPropiedad(IconosSica.Tipo.EMPRESA, "Empresa", emp.nombre()),
                    filaPropiedad(IconosSica.Tipo.AUDITORIA, "Edificio asociado", edificio),
                    filaPropiedad(IconosSica.Tipo.CORREO, "Contacto principal",
                            emp.contactoPrincipal() == null || emp.contactoPrincipal().isBlank()
                                    ? "Sin contacto registrado" : emp.contactoPrincipal()));
            if (acciones != null && perms.contains("consultar_empresa")) {
                Button btnEmp = new Button("Abrir ficha de empresa");
                btnEmp.getStyleClass().add("quick-action-button");
                btnEmp.setOnAction(e -> acciones.abrirEmpresa(emp));
                cardEmp.getChildren().add(btnEmp);
            }
        }

        VBox cardVinculos = new VBox(8);
        cardVinculos.getStyleClass().add("surface-card");
        Label tVin = new Label("Anfitriones y vehículos en visitas registradas");
        tVin.getStyleClass().add("card-title-clean");
        cardVinculos.getChildren().add(tVin);

        List<String> anfitriones = visitas.stream()
                .map(Visita::funcionarioAnfitrion)
                .filter(Objects::nonNull)
                .map(u -> u.nombre() + " (" + u.email() + ")")
                .distinct().limit(6).toList();
        Label lblAnf = new Label(anfitriones.isEmpty()
                ? "Anfitriones: sin registros consultables."
                : "Anfitriones vinculados: " + String.join(" · ", anfitriones));
        lblAnf.setWrapText(true);
        lblAnf.getStyleClass().add("card-subtitle-clean");

        List<String> placas = visitas.stream()
                .map(Visita::vehiculoPlaca)
                .filter(p -> p != null && !p.isBlank())
                .map(String::trim)
                .distinct().limit(8).toList();
        Label lblPlacas = new Label(placas.isEmpty()
                ? "Vehículos en visitas: sin placas registradas."
                : "Placas registradas en visitas: " + String.join(", ", placas));
        lblPlacas.setWrapText(true);
        lblPlacas.getStyleClass().add("card-subtitle-clean");

        cardVinculos.getChildren().addAll(lblAnf, lblPlacas);
        VBox box = new VBox(12, cardEmp, cardVinculos);
        box.getStyleClass().add("module-overview");
        return envolverScroll(box);
    }

    private static void cargarDetalleVisitaEnLinea(
            StackPane slot,
            Usuario actor,
            int visitaId,
            ExpedienteDigitalService expedienteService,
            CredencialQrService qrService) {
        Label cargando = new Label("Cargando detalle de visita #" + visitaId + "…");
        cargando.getStyleClass().add("panel-subtitle");
        slot.getChildren().setAll(cargando);
        slot.setVisible(true);

        Task<ExpedienteVisita> task = new Task<>() {
            @Override
            protected ExpedienteVisita call() {
                return expedienteService.consultarVisita(actor, visitaId);
            }
        };
        task.setOnSucceeded(ev -> {
            ExpedienteVisita exp = task.getValue();
            VBox pase = PlantillasCredencialesView.crearPlantillaPaseVisita(exp.visita(), qrService);
            VBox movsBox = new VBox(4);
            Label tit = new Label("Visita #" + visitaId + " · " + exp.visita().estado().nombreEnCatalogo()
                    + " (" + exp.movimientos().size() + " movimientos)");
            tit.getStyleClass().add("section-title");
            Button cerrar = new Button("Ocultar detalle");
            cerrar.getStyleClass().add("quick-action-button");
            cerrar.setOnAction(e -> {
                slot.getChildren().clear();
                slot.setVisible(false);
            });
            Region sp = new Region();
            HBox.setHgrow(sp, Priority.ALWAYS);
            HBox cab = new HBox(10, tit, sp, cerrar);
            cab.setAlignment(Pos.CENTER_LEFT);
            movsBox.getChildren().add(cab);
            if (exp.movimientos().isEmpty()) {
                movsBox.getChildren().add(new Label("Sin movimientos de entrada o salida registrados."));
            } else {
                for (Movimiento m : exp.movimientos()) {
                    Label lm = new Label("• " + m.tipo().name() + " · " + m.fecha().format(FECHA_HORA));
                    lm.getStyleClass().add("card-subtitle-clean");
                    movsBox.getChildren().add(lm);
                }
            }
            VBox ficha = new VBox(10, movsBox, pase);
            ficha.getStyleClass().add("surface-card");
            slot.getChildren().setAll(ficha);
        });
        task.setOnFailed(ev -> {
            Label err = new Label(MensajesSica.clasificar(task.getException(), "consulta de visita").textoCompleto());
            err.setWrapText(true);
            err.getStyleClass().add("form-error-banner");
            slot.getChildren().setAll(err);
        });
        Thread h = new Thread(task, "sica-expediente-visita-inline");
        h.setDaemon(true);
        h.start();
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
