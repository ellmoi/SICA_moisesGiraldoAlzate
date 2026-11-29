package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.ComponentesSica.TablaPaginada;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Centro de emergencias de alta legibilidad para consultar personas con ingresos abiertos (Dentro).
 * Presenta fotografías autorizadas, empresa, documento, hora de ingreso, filtros, contadores
 * y vista de impresión, aclarando siempre que refleja ingresos abiertos registrados en SICA
 * y no ubicaciones físicas verificadas en tiempo real.
 */
final class CentroEmergenciasView {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private CentroEmergenciasView() {}

    static VBox construir(
            Stage owner,
            List<Visita> visitasDentro,
            LocalDateTime corte,
            CredencialQrService qrService,
            ConfiguracionVisual config,
            Consumer<Persona> onAbrirExpediente,
            Runnable onActualizar) {
        return construir(owner, visitasDentro, corte, qrService, config, onAbrirExpediente, onActualizar, null);
    }

    static VBox construir(
            Stage owner,
            List<Visita> visitasDentro,
            LocalDateTime corte,
            CredencialQrService qrService,
            ConfiguracionVisual config,
            Consumer<Persona> onAbrirExpediente,
            Runnable onActualizar,
            Runnable onExportarCsv) {
        Objects.requireNonNull(visitasDentro, "El listado de visitas dentro es obligatorio.");
        LocalDateTime referencia = corte == null ? LocalDateTime.now() : corte;

        long personasDistintas = visitasDentro.stream().map(v -> v.persona().id()).distinct().count();
        long trabajadores = visitasDentro.stream()
                .filter(v -> v.persona().tipoPersona() == Persona.TipoPersona.TRABAJADOR)
                .map(v -> v.persona().id()).distinct().count();
        long invitados = Math.max(0, personasDistintas - trabajadores);
        long empresasRepresentadas = visitasDentro.stream()
                .map(v -> v.persona().empresa() == null ? -1 : v.persona().empresa().id())
                .distinct().count();

        // Aviso de honestidad operativa (no ubicación física verificada)
        HBox aviso = new HBox(12);
        aviso.setAlignment(Pos.CENTER_LEFT);
        aviso.getStyleClass().add("emergency-banner");
        Node iconoAviso = IconosSica.crearInsignia(
                IconosSica.Tipo.INCIDENTE, 40, "rgba(220, 38, 38, 0.14)", "#DC2626");
        Label tituloAviso = new Label("Centro de Emergencias · Personas con ingreso abierto");
        tituloAviso.getStyleClass().add("section-title");
        Label textoAviso = new Label(
                "Corte: " + referencia.format(FECHA_HORA)
                        + " · Muestra personas con entrada registrada sin salida aún en SICA. "
                        + "No constituye verificación física ni ubicación en tiempo real.");
        textoAviso.getStyleClass().add("panel-subtitle");
        textoAviso.setWrapText(true);
        VBox textosAviso = new VBox(2, tituloAviso, textoAviso);
        HBox.setHgrow(textosAviso, Priority.ALWAYS);

        Button btnImprimir = new Button("Imprimir listado");
        btnImprimir.getStyleClass().add("login-submit");
        btnImprimir.setStyle("-fx-font-size: 12px; -fx-padding: 8 14;");
        btnImprimir.setGraphic(IconosSica.crear(IconosSica.Tipo.IMPRIMIR, 14, "#FFFFFF"));
        btnImprimir.setOnAction(e -> mostrarVistaImpresion(owner, visitasDentro, referencia, config));

        aviso.getChildren().addAll(iconoAviso, textosAviso, btnImprimir);
        if (onExportarCsv != null) {
            Button btnCsv = new Button("Exportar CSV…");
            btnCsv.getStyleClass().add("quick-action-button");
            btnCsv.setOnAction(e -> onExportarCsv.run());
            aviso.getChildren().add(btnCsv);
        }
        if (onActualizar != null) {
            Button btnRecargar = new Button("Actualizar");
            btnRecargar.getStyleClass().add("quick-action-button");
            btnRecargar.setOnAction(e -> onActualizar.run());
            aviso.getChildren().add(btnRecargar);
        }

        // Contadores claros
        HBox contadores = new HBox(12,
                crearContador("Total con ingreso abierto", Long.toString(personasDistintas), "status-danger"),
                crearContador("Trabajadores", Long.toString(trabajadores), "status-info"),
                crearContador("Invitados", Long.toString(invitados), "status-warning"),
                crearContador("Empresas representadas", Long.toString(empresasRepresentadas), "status-neutral"));
        contadores.setMaxHeight(Region.USE_PREF_SIZE);

        // Tabla enriquecida con retratos, filtros y detalle visual
        TablaPaginada<Visita> tabla = new TablaPaginada<>(
                visitasDentro,
                v -> v.persona().nombre() + " " + v.persona().documentoIdentidad() + " "
                        + nombreEmpresa(v.persona()),
                Visita::id,
                List.of(
                        ComponentesSica.columnaConFoto(
                                "Persona", 230,
                                v -> AvataresSica.crearMiniaturaTabla(v.persona()),
                                v -> v.persona().nombre(),
                                v -> v.persona().documentoIdentidad() + " · " + tipoTexto(v.persona())),
                        ComponentesSica.columna("Empresa", 190, v -> nombreEmpresa(v.persona())),
                        ComponentesSica.columna("Tipo", 105, v -> tipoTexto(v.persona())),
                        ComponentesSica.columna("Hora de ingreso", 135,
                                v -> v.fechaEntrada() == null ? "—" : v.fechaEntrada().format(FECHA_HORA)),
                        ComponentesSica.columnaEstado(
                                "Tiempo registrado", 135,
                                v -> duracionDesde(v.fechaEntrada(), referencia),
                                v -> "status-success",
                                v -> "Tiempo transcurrido desde la entrada registrada.")),
                "persona con ingreso abierto",
                "personas con ingreso abierto");
        tabla.campoBusqueda().setPromptText("Nombre, documento o empresa…");
        tabla.configurarDetalleVisual(v -> FichasDetalleSica.fichaVisita(
                v,
                qrService,
                onAbrirExpediente == null ? null : () -> onAbrirExpediente.accept(v.persona()),
                null));
        if (onAbrirExpediente != null) {
            tabla.configurarDobleClic(v -> onAbrirExpediente.accept(v.persona()));
        }

        ComboBox<String> filtroTipo = new ComboBox<>();
        filtroTipo.getItems().addAll("Todos los tipos", "Trabajador", "Invitado");
        filtroTipo.setValue("Todos los tipos");

        ComboBox<String> filtroEmpresa = new ComboBox<>();
        filtroEmpresa.getItems().add("Todas las empresas");
        visitasDentro.stream()
                .map(v -> nombreEmpresa(v.persona()))
                .distinct().sorted()
                .forEach(filtroEmpresa.getItems()::add);
        filtroEmpresa.setValue("Todas las empresas");

        Runnable aplicar = () -> tabla.establecerFiltroExtra(v ->
                ("Todos los tipos".equals(filtroTipo.getValue()) || tipoTexto(v.persona()).equals(filtroTipo.getValue()))
                        && ("Todas las empresas".equals(filtroEmpresa.getValue())
                                || nombreEmpresa(v.persona()).equals(filtroEmpresa.getValue())));
        filtroTipo.valueProperty().addListener((obs, a, b) -> aplicar.run());
        filtroEmpresa.valueProperty().addListener((obs, a, b) -> aplicar.run());

        Button limpiar = new Button("Limpiar filtros");
        limpiar.getStyleClass().add("quick-action-button");
        limpiar.setOnAction(e -> {
            tabla.campoBusqueda().clear();
            filtroTipo.setValue("Todos los tipos");
            filtroEmpresa.setValue("Todas las empresas");
        });
        tabla.agregarFiltroControl(filtroTipo);
        tabla.agregarFiltroControl(filtroEmpresa);
        tabla.agregarFiltroControl(limpiar);

        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox raiz = new VBox(14, aviso, contadores, tabla);
        VBox.setVgrow(raiz, Priority.ALWAYS);
        return raiz;
    }

    private static VBox crearContador(String titulo, String valor, String chip) {
        Label l = new Label(titulo);
        l.getStyleClass().add("entity-kv-label");
        Label v = new Label(valor);
        v.getStyleClass().add("entity-hero-title");
        v.setStyle("-fx-font-size: 24px;");
        Label b = new Label("Registro SICA");
        b.getStyleClass().addAll("status-chip", chip);
        VBox card = new VBox(5, l, v, b);
        card.getStyleClass().add("entity-detail-card");
        card.setPadding(new Insets(12, 14, 12, 14));
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private static void mostrarVistaImpresion(
            Stage owner, List<Visita> dentro, LocalDateTime corte, ConfiguracionVisual config) {
        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Vista de impresión · Listado de emergencias");
        dialogo.setHeaderText("Personas con ingreso abierto (" + dentro.size() + ") · Corte " + corte.format(FECHA_HORA));
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox hoja = new VBox(8);
        hoja.setPadding(new Insets(14));
        hoja.getStyleClass().add("entity-detail-card");
        Label nota = new Label(
                "Documento de apoyo operativo basado en ingresos abiertos registrados en SICA. "
                        + "No reemplaza la verificación física en punto de encuentro.");
        nota.setWrapText(true);
        nota.getStyleClass().add("panel-subtitle");
        hoja.getChildren().add(nota);

        for (Visita v : dentro) {
            Label fila = new Label(String.format(
                    "• %s (%s) — %s — %s — Ingreso: %s",
                    v.persona().nombre(),
                    v.persona().documentoIdentidad(),
                    nombreEmpresa(v.persona()),
                    tipoTexto(v.persona()),
                    v.fechaEntrada() == null ? "—" : v.fechaEntrada().format(FECHA_HORA)));
            fila.setWrapText(true);
            fila.getStyleClass().add("entity-kv-value");
            hoja.getChildren().add(fila);
        }

        ScrollPane scroll = new ScrollPane(hoja);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(360);
        scroll.setPrefWidth(640);

        Label estado = new Label();
        estado.getStyleClass().add("panel-subtitle");
        Button imprimir = new Button("Enviar a impresora");
        imprimir.getStyleClass().add("login-submit");
        imprimir.setStyle("-fx-font-size: 12px; -fx-padding: 7 14;");
        imprimir.setOnAction(e -> {
            PrinterJob job = PrinterJob.createPrinterJob();
            if (job == null) {
                estado.setText("No se detectó impresora disponible en el equipo.");
                return;
            }
            if (job.showPrintDialog(owner) && job.printPage(hoja)) {
                job.endJob();
                estado.setText("Listado enviado correctamente a impresión.");
            }
        });

        HBox pie = new HBox(10, imprimir, estado);
        pie.setAlignment(Pos.CENTER_LEFT);
        dialogo.getDialogPane().setContent(new VBox(12, scroll, pie));
        dialogo.showAndWait();
    }

    private static String nombreEmpresa(Persona p) {
        return p.empresa() == null ? "Sin empresa" : p.empresa().nombre();
    }

    private static String tipoTexto(Persona p) {
        return p.tipoPersona() == Persona.TipoPersona.TRABAJADOR ? "Trabajador" : "Invitado";
    }

    private static String duracionDesde(LocalDateTime entrada, LocalDateTime corte) {
        if (entrada == null) {
            return "Sin hora";
        }
        Duration d = Duration.between(entrada, corte);
        if (d.isNegative()) {
            return "< 1 min";
        }
        long horas = d.toHours();
        long mins = d.toMinutesPart();
        return horas > 0 ? horas + " h " + mins + " min" : mins + " min";
    }
}
