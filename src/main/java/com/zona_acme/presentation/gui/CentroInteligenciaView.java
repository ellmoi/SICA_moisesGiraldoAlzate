package com.zona_acme.presentation.gui;

import com.zona_acme.application.automation.AnalisisEstadisticoService;
import com.zona_acme.application.automation.AnalisisEstadisticoService.ComparacionPeriodos;
import com.zona_acme.application.automation.AnalisisEstadisticoService.ResumenEstadistico;
import com.zona_acme.application.automation.AnalisisEstadisticoService.TipoComparacion;
import com.zona_acme.application.automation.AsistenteConsultasService;
import com.zona_acme.application.automation.BandejaTrabajoService;
import com.zona_acme.application.automation.CentroDiagnosticoService;
import com.zona_acme.application.automation.DetectorInconsistenciasService;
import com.zona_acme.application.automation.EventoOperativoBus;
import com.zona_acme.application.automation.MotorReglasOperativasService;
import com.zona_acme.application.automation.ProgramadorTareasSica;
import com.zona_acme.application.automation.SimuladorActividadControlado;
import com.zona_acme.domain.entity.Usuario;
import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Integración visual mínima del Centro de Automatización, Análisis y Diagnóstico.
 * Reutiliza estrictamente los estilos existentes de SICA sin rediseñar dashboards
 * y ejecuta todas las consultas fuera del hilo gráfico JavaFX.
 */
final class CentroInteligenciaView {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-centro-inteligencia");
        t.setDaemon(true);
        return t;
    });

    private CentroInteligenciaView() {}

    static VBox construir(
            Usuario actor,
            Set<String> permisos,
            ServiciosSica servicios,
            ProgramadorTareasSica programador,
            EventoOperativoBus busEventos,
            SimuladorActividadControlado simulador) {
        Objects.requireNonNull(actor);
        Objects.requireNonNull(servicios);

        MotorReglasOperativasService motorReglas = new MotorReglasOperativasService(
                servicios.autorizacion(), servicios.visitas(), servicios.personas(),
                servicios.incidentes(), servicios.alertas());
        DetectorInconsistenciasService detector = new DetectorInconsistenciasService(
                servicios.autorizacion(), servicios.personas(), servicios.visitas(),
                servicios.empresas(), servicios.usuarios());
        AnalisisEstadisticoService analisis = new AnalisisEstadisticoService(
                servicios.autorizacion(), servicios.visitas(), servicios.incidentes(), servicios.reportes());
        BandejaTrabajoService bandeja = new BandejaTrabajoService(
                servicios.autorizacion(), servicios.visitas(), servicios.incidentes(), servicios.alertas());
        AsistenteConsultasService asistente = new AsistenteConsultasService(
                servicios.autorizacion(), servicios.visitas(), servicios.incidentes(), analisis);
        CentroDiagnosticoService diagnostico = new CentroDiagnosticoService(
                servicios.autorizacion(), programador);

        TabPane tabs = new TabPane();
        tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        tabs.getStyleClass().add("report-tabs");

        tabs.getTabs().add(new Tab("Bandeja operativa", tabBandeja(actor, bandeja)));
        tabs.getTabs().add(new Tab("Reglas e integridad", tabReglasEIntegridad(actor, motorReglas, detector)));
        if (permisos.contains("consultar_visita")) {
            tabs.getTabs().add(new Tab("Análisis y comparativa", tabAnalisis(actor, analisis)));
        }
        tabs.getTabs().add(new Tab("Asistente (Reglas)", tabAsistente(actor, asistente)));
        tabs.getTabs().add(new Tab("Diagnóstico y tareas",
                tabDiagnostico(actor, diagnostico, programador, busEventos, simulador)));

        VBox.setVgrow(tabs, Priority.ALWAYS);
        VBox raiz = new VBox(12, tabs);
        VBox.setVgrow(raiz, Priority.ALWAYS);
        return raiz;
    }

    private static ScrollPane tabBandeja(Usuario actor, BandejaTrabajoService bandeja) {
        VBox lista = new VBox(8);
        Label estado = new Label("Consultando bandeja operativa autorizada…");
        estado.getStyleClass().add("card-subtitle-clean");

        Button btnRefrescar = new Button("Actualizar bandeja");
        btnRefrescar.getStyleClass().add("top-ghost-btn");

        Runnable cargar = () -> {
            btnRefrescar.setDisable(true);
            estado.setText("Consultando registros reales en MySQL…");
            CompletableFuture.supplyAsync(() -> bandeja.consultar(actor), EJECUTOR)
                    .whenComplete((items, err) -> Platform.runLater(() -> {
                        btnRefrescar.setDisable(false);
                        lista.getChildren().clear();
                        if (err != null) {
                            estado.setText("Error al consultar bandeja: " + causaMensaje(err));
                            return;
                        }
                        estado.setText(items.size() + " elemento(s) operativos reales en tu alcance autorizado.");
                        if (items.isEmpty()) {
                            lista.getChildren().add(subtitulo("No tienes elementos pendientes ni alertas activas."));
                            return;
                        }
                        for (var it : items) {
                            String pillCls = switch (it.prioridad()) {
                                case ALTA -> "dot-pill-danger";
                                case MEDIA -> "dot-pill-warning";
                                case NORMAL -> "dot-pill-info";
                            };
                            Label pill = new Label("● " + it.tipo().name().replace('_', ' '));
                            pill.getStyleClass().addAll("dot-pill", pillCls);
                            Label tit = new Label(it.titulo());
                            tit.getStyleClass().add("table-person-name");
                            Label det = new Label(it.detalle());
                            det.getStyleClass().add("card-subtitle-clean");
                            det.setWrapText(true);
                            VBox tx = new VBox(2, tit, det);
                            HBox.setHgrow(tx, Priority.ALWAYS);
                            HBox fila = new HBox(12, tx, pill);
                            fila.getStyleClass().add("clean-list-row");
                            lista.getChildren().add(fila);
                        }
                    }));
        };
        btnRefrescar.setOnAction(e -> cargar.run());
        cargar.run();

        HBox top = new HBox(12, estado, spacer(), btnRefrescar);
        top.setAlignment(Pos.CENTER_LEFT);
        VBox card = new VBox(10, top, lista);
        card.getStyleClass().add("surface-card");
        return envolverScroll(new VBox(12, card));
    }

    private static ScrollPane tabReglasEIntegridad(
            Usuario actor, MotorReglasOperativasService motor, DetectorInconsistenciasService detector) {
        VBox boxReglas = new VBox(8);
        VBox boxInteg = new VBox(8);
        Label resumen = new Label("Evaluando reglas operativas y consistencia no destructiva…");
        resumen.getStyleClass().add("card-subtitle-clean");

        Button btnEval = new Button("Re-evaluar ahora");
        btnEval.getStyleClass().add("btn-primary-cta");

        Runnable ejecutar = () -> {
            btnEval.setDisable(true);
            resumen.setText("Ejecutando motor de reglas y detector no destructivo…");
            CompletableFuture.supplyAsync(() -> new Object[] {
                    motor.evaluar(actor, Duration.ofHours(4), Duration.ofHours(24)),
                    detector.diagnosticar(actor)
            }, EJECUTOR).whenComplete((par, err) -> Platform.runLater(() -> {
                btnEval.setDisable(false);
                boxReglas.getChildren().clear();
                boxInteg.getChildren().clear();
                if (err != null) {
                    resumen.setText("Error en evaluación: " + causaMensaje(err));
                    return;
                }
                @SuppressWarnings("unchecked")
                var hallazgos = (List<MotorReglasOperativasService.HallazgoRegla>) par[0];
                var informe = (DetectorInconsistenciasService.InformeInconsistencias) par[1];
                resumen.setText("Hallazgos de reglas: " + hallazgos.size()
                        + "  ·  Inconsistencias detectadas: " + informe.hallazgos().size()
                        + " (" + informe.comprobacionesEjecutadas() + " comprobaciones · solo lectura, sin modificaciones).");

                if (hallazgos.isEmpty()) {
                    boxReglas.getChildren().add(subtitulo("Sin hallazgos activos en las reglas evaluadas."));
                } else {
                    hallazgos.stream().limit(20).forEach(h -> {
                        Label pill = new Label("● " + h.prioridad().name());
                        pill.getStyleClass().addAll("dot-pill",
                                h.prioridad() == MotorReglasOperativasService.Prioridad.ALTA ? "dot-pill-danger"
                                        : h.prioridad() == MotorReglasOperativasService.Prioridad.MEDIA
                                        ? "dot-pill-warning" : "dot-pill-info");
                        VBox tx = new VBox(2,
                                negrita(h.reglaId() + " · " + h.condicion()),
                                subtitulo(h.explicacion() + " Acción recomendada: " + h.accionRecomendada()));
                        HBox.setHgrow(tx, Priority.ALWAYS);
                        HBox fila = new HBox(10, tx, pill);
                        fila.getStyleClass().add("clean-list-row");
                        boxReglas.getChildren().add(fila);
                    });
                }

                if (informe.hallazgos().isEmpty()) {
                    boxInteg.getChildren().add(subtitulo("Sin inconsistencias en las entidades autorizadas."));
                } else {
                    informe.hallazgos().stream().limit(20).forEach(inc -> {
                        Label pill = new Label("● " + inc.severidad().name());
                        pill.getStyleClass().addAll("dot-pill",
                                inc.severidad() == DetectorInconsistenciasService.Severidad.ALTA ? "dot-pill-danger"
                                        : inc.severidad() == DetectorInconsistenciasService.Severidad.MEDIA
                                        ? "dot-pill-warning" : "dot-pill-neutral");
                        VBox tx = new VBox(2,
                                negrita(inc.codigo() + " (" + inc.entidad() + " #" + inc.registroId() + ")"),
                                subtitulo(inc.descripcion() + " Recomendación: " + inc.recomendacion()));
                        HBox.setHgrow(tx, Priority.ALWAYS);
                        HBox fila = new HBox(10, tx, pill);
                        fila.getStyleClass().add("clean-list-row");
                        boxInteg.getChildren().add(fila);
                    });
                }
            }));
        };
        btnEval.setOnAction(e -> ejecutar.run());
        ejecutar.run();

        HBox bar = new HBox(12, resumen, spacer(), btnEval);
        bar.setAlignment(Pos.CENTER_LEFT);
        VBox card1 = new VBox(10, titulo("Motor de reglas operativas (sin sanciones automáticas)"), boxReglas);
        card1.getStyleClass().add("surface-card");
        VBox card2 = new VBox(10, titulo("Detector de inconsistencias (diagnóstico no destructivo)"), boxInteg);
        card2.getStyleClass().add("surface-card");
        return envolverScroll(new VBox(12, bar, card1, card2));
    }

    private static ScrollPane tabAnalisis(Usuario actor, AnalisisEstadisticoService analisis) {
        VBox boxResumen = new VBox(8);
        VBox boxComp = new VBox(8);
        ComboBox<TipoComparacion> selector = new ComboBox<>();
        selector.getItems().addAll(TipoComparacion.values());
        selector.setValue(TipoComparacion.HOY_VS_AYER);

        Runnable cargar = () -> {
            boxResumen.getChildren().setAll(subtitulo("Calculando estadísticas persistidas…"));
            boxComp.getChildren().setAll(subtitulo("Comparando periodos…"));
            TipoComparacion tipo = selector.getValue();
            CompletableFuture.supplyAsync(() -> new Object[] {
                    analisis.calcularResumen(actor),
                    analisis.comparar(actor, tipo)
            }, EJECUTOR).whenComplete((par, err) -> Platform.runLater(() -> {
                boxResumen.getChildren().clear();
                boxComp.getChildren().clear();
                if (err != null) {
                    boxResumen.getChildren().add(subtitulo("Error: " + causaMensaje(err)));
                    return;
                }
                ResumenEstadistico r = (ResumenEstadistico) par[0];
                ComparacionPeriodos c = (ComparacionPeriodos) par[1];

                String permTxt = r.promedioPermanenciaRegistradaMinutos().isPresent()
                        ? String.format(Locale.US, "%.1f min", r.promedioPermanenciaRegistradaMinutos().getAsDouble())
                        : "Sin visitas finalizadas";
                boxResumen.getChildren().addAll(
                        negrita("Visitas analizadas: " + r.totalVisitasAnalizadas()
                                + "  ·  Permanencia registrada promedio: " + permTxt
                                + "  ·  Salidas olvidadas: " + r.totalSalidasOlvidadas()
                                + String.format(Locale.US, " (%.1f%%)", r.porcentajeSalidasOlvidadas())
                                + "  ·  Incidentes: " + r.totalIncidentes()),
                        subtitulo(r.notaPermanencia() + " · " + r.notaTiempoRespuesta()));
                if (!r.empresasConMayorActividad().isEmpty()) {
                    boxResumen.getChildren().add(negrita("Empresas con mayor actividad registrada:"));
                    r.empresasConMayorActividad().stream().limit(5).forEach(emp ->
                            boxResumen.getChildren().add(subtitulo("• " + emp.empresa() + ": "
                                    + emp.totalVisitas() + " visitas (" + emp.ingresosAbiertos() + " ingresos abiertos)")));
                }

                String avisoParcial = c.periodoActualParcial()
                        ? " (periodo actual parcial / en curso)" : " (periodos completos)";
                boxComp.getChildren().add(subtitulo(c.titulo() + ": " + c.desdeActual() + " a " + c.hastaActual()
                        + " vs. " + c.desdeAnterior() + " a " + c.hastaAnterior() + avisoParcial));
                for (var m : c.metricas()) {
                    String varPct = m.baseCero()
                            ? "Base anterior 0 (N/A %)"
                            : String.format(Locale.US, "%+.1f%%", m.variacionPorcentual());
                    Label l1 = negrita(m.nombre());
                    HBox.setHgrow(l1, Priority.ALWAYS);
                    Label l2 = subtitulo("Actual: " + m.valorActual() + "  ·  Anterior: " + m.valorAnterior()
                            + "  ·  Δ " + (m.variacionAbsoluta() >= 0 ? "+" : "") + m.variacionAbsoluta()
                            + "  ·  " + varPct);
                    HBox row = new HBox(12, l1, l2);
                    row.getStyleClass().add("clean-list-row");
                    boxComp.getChildren().add(row);
                }
            }));
        };
        selector.setOnAction(e -> cargar.run());
        cargar.run();

        VBox c1 = new VBox(10, titulo("Análisis estadístico observado (datos persistidos)"), boxResumen);
        c1.getStyleClass().add("surface-card");
        HBox hComp = new HBox(12, titulo("Comparación de periodos"), spacer(), selector);
        hComp.setAlignment(Pos.CENTER_LEFT);
        VBox c2 = new VBox(10, hComp, boxComp);
        c2.getStyleClass().add("surface-card");
        return envolverScroll(new VBox(12, c1, c2));
    }

    private static ScrollPane tabAsistente(Usuario actor, AsistenteConsultasService asistente) {
        TextField campo = new TextField();
        campo.getStyleClass().add("login-input");
        campo.setPromptText("Escribe una pregunta operativa autorizada (solo lectura)…");
        HBox.setHgrow(campo, Priority.ALWAYS);

        Button btn = new Button("Consultar");
        btn.getStyleClass().add("btn-primary-cta");

        Label lblResp = new Label("Selecciona una consulta sugerida o escribe tu pregunta.");
        lblResp.setWrapText(true);
        lblResp.getStyleClass().add("entity-kv-value");
        Label lblFuente = subtitulo("Asistente local basado en reglas deterministas (no utiliza IA generativa ni SQL arbitrario).");

        Runnable preguntar = () -> {
            String q = campo.getText();
            btn.setDisable(true);
            lblResp.setText("Consultando servicios autorizados…");
            CompletableFuture.supplyAsync(() -> asistente.responder(actor, q), EJECUTOR)
                    .whenComplete((res, err) -> Platform.runLater(() -> {
                        btn.setDisable(false);
                        if (err != null) {
                            lblResp.setText("No autorizado o error: " + causaMensaje(err));
                            return;
                        }
                        lblResp.setText(res.respuesta());
                        lblFuente.setText("Fuente verificada: " + res.fuenteVerificada()
                                + "  ·  Motor basado en reglas locales (solo lectura).");
                    }));
        };
        btn.setOnAction(e -> preguntar.run());
        campo.setOnAction(e -> preguntar.run());

        FlowPane sugerencias = new FlowPane(8, 8);
        for (String s : AsistenteConsultasService.CONSULTAS_SUGERIDAS) {
            Button chip = new Button(s);
            chip.getStyleClass().add("top-ghost-btn");
            chip.setOnAction(e -> {
                campo.setText(s);
                preguntar.run();
            });
            sugerencias.getChildren().add(chip);
        }

        VBox cardResp = new VBox(6, lblResp, lblFuente);
        cardResp.getStyleClass().add("diagram-inline-box");

        VBox card = new VBox(12,
                titulo("Asistente local de consultas (basado en reglas · solo lectura)"),
                new HBox(8, campo, btn),
                sugerencias,
                cardResp);
        card.getStyleClass().add("surface-card");
        return envolverScroll(new VBox(12, card));
    }

    private static ScrollPane tabDiagnostico(
            Usuario actor,
            CentroDiagnosticoService diagnostico,
            ProgramadorTareasSica programador,
            EventoOperativoBus busEventos,
            SimuladorActividadControlado simulador) {
        VBox boxSalud = new VBox(8);
        VBox boxTareas = new VBox(6);
        VBox boxEventos = new VBox(6);

        Button btnCheck = new Button("Ejecutar diagnóstico de salud");
        btnCheck.getStyleClass().add("btn-primary-cta");

        Runnable actualizar = () -> {
            btnCheck.setDisable(true);
            boxSalud.getChildren().setAll(subtitulo("Comprobando MySQL, esquema, recursos y almacenamiento…"));
            CompletableFuture.supplyAsync(() -> diagnostico.ejecutarDiagnostico(actor), EJECUTOR)
                    .whenComplete((inf, err) -> Platform.runLater(() -> {
                        btnCheck.setDisable(false);
                        boxSalud.getChildren().clear();
                        if (err != null) {
                            boxSalud.getChildren().add(subtitulo("Error: " + causaMensaje(err)));
                            return;
                        }
                        boxSalud.getChildren().add(negrita("Estado global: " + inf.estadoGlobal().name()
                                + "  ·  Corte: " + inf.fechaComprobacion().format(FECHA_HORA)));
                        for (var c : inf.comprobaciones()) {
                            String cls = switch (c.estado()) {
                                case DISPONIBLE -> "dot-pill-success";
                                case DEGRADADO -> "dot-pill-warning";
                                case NO_DISPONIBLE -> "dot-pill-danger";
                                case NO_COMPROBADO -> "dot-pill-neutral";
                            };
                            Label pill = new Label("● " + c.estado().name());
                            pill.getStyleClass().addAll("dot-pill", cls);
                            VBox tx = new VBox(2, negrita(c.componente()), subtitulo(c.resumen()));
                            HBox.setHgrow(tx, Priority.ALWAYS);
                            HBox row = new HBox(10, tx, pill);
                            row.getStyleClass().add("clean-list-row");
                            boxSalud.getChildren().add(row);
                        }

                        boxTareas.getChildren().clear();
                        var tareas = programador == null ? List.<ProgramadorTareasSica.EstadoTarea>of() : programador.estados();
                        if (tareas.isEmpty()) {
                            boxTareas.getChildren().add(subtitulo("Sin tareas periódicas registradas."));
                        } else {
                            for (var t : tareas) {
                                boxTareas.getChildren().add(subtitulo("• " + t.nombre()
                                        + " · " + (t.activa() ? "Activa" : "Pausada")
                                        + " · Cada " + t.periodo().toSeconds() + " s · Éxitos: "
                                        + t.ejecucionesExitosas() + " · Errores: " + t.errores()));
                            }
                        }

                        boxEventos.getChildren().clear();
                        var evs = busEventos == null ? List.<EventoOperativoBus.EventoOperativo>of() : busEventos.historialReciente();
                        if (evs.isEmpty()) {
                            boxEventos.getChildren().add(subtitulo("Sin eventos confirmados en esta sesión aún."));
                        } else {
                            evs.stream().limit(8).forEach(ev -> boxEventos.getChildren().add(subtitulo(
                                    "• [" + ev.fechaConfirmacion().format(FECHA_HORA) + "] "
                                            + ev.tipo().name() + " · " + ev.resumen())));
                        }
                    }));
        };
        btnCheck.setOnAction(e -> actualizar.run());
        actualizar.run();

        VBox cSalud = new VBox(10, new HBox(12, titulo("Centro de diagnóstico del sistema"), spacer(), btnCheck), boxSalud);
        cSalud.getStyleClass().add("surface-card");
        VBox cTareas = new VBox(8, titulo("Tareas programadas (ScheduledExecutorService)"), boxTareas);
        cTareas.getStyleClass().add("surface-card");
        VBox cEventos = new VBox(8, titulo("Eventos operativos confirmados (Observer en proceso)"), boxEventos);
        cEventos.getStyleClass().add("surface-card");

        VBox contenedor = new VBox(12, cSalud, cTareas, cEventos);
        if (simulador != null && simulador.estaPermitidoEnEntorno()) {
            Label lblSim = subtitulo(simulador.snapshot().mensaje());
            Button bIni = new Button("Iniciar simulador demo");
            bIni.getStyleClass().add("top-ghost-btn");
            Button bPau = new Button("Pausar");
            bPau.getStyleClass().add("top-ghost-btn");
            Button bDet = new Button("Detener");
            bDet.getStyleClass().add("top-ghost-btn");
            bIni.setOnAction(e -> {
                simulador.iniciar(actor, Duration.ofSeconds(15), snap -> Platform.runLater(() -> lblSim.setText(snap.mensaje())));
                lblSim.setText(simulador.snapshot().mensaje());
            });
            bPau.setOnAction(e -> {
                simulador.pausar();
                lblSim.setText(simulador.snapshot().mensaje());
            });
            bDet.setOnAction(e -> {
                simulador.detener();
                lblSim.setText(simulador.snapshot().mensaje());
            });
            VBox cSim = new VBox(8, titulo("Simulador controlado (solo entorno demo local)"),
                    lblSim, new HBox(8, bIni, bPau, bDet));
            cSim.getStyleClass().add("surface-card");
            contenedor.getChildren().add(cSim);
        }
        return envolverScroll(contenedor);
    }

    private static ScrollPane envolverScroll(VBox contenido) {
        contenido.getStyleClass().add("module-overview");
        ScrollPane sp = new ScrollPane(contenido);
        sp.setFitToWidth(true);
        sp.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        sp.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        return sp;
    }

    private static Label titulo(String txt) {
        Label l = new Label(txt);
        l.getStyleClass().add("card-title-clean");
        return l;
    }

    private static Label negrita(String txt) {
        Label l = new Label(txt);
        l.getStyleClass().add("table-person-name");
        return l;
    }

    private static Label subtitulo(String txt) {
        Label l = new Label(txt);
        l.getStyleClass().add("card-subtitle-clean");
        l.setWrapText(true);
        return l;
    }

    private static Region spacer() {
        Region r = new Region();
        HBox.setHgrow(r, Priority.ALWAYS);
        return r;
    }

    private static String causaMensaje(Throwable t) {
        Throwable c = t.getCause() != null ? t.getCause() : t;
        return c.getMessage() == null ? c.getClass().getSimpleName() : c.getMessage();
    }
}
