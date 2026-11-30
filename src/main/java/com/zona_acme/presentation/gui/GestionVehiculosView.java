package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.ComponentesSica.TablaPaginada;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.Separator;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Gestión visual de vehículos asociados a visitas reales en MySQL.
 * Presenta únicamente atributos persistidos (placa, persona, empresa, entrada, salida y estado),
 * sin inventar marca, modelo, color, propietario, rastreo GPS ni fotografías aleatorias.
 */
final class GestionVehiculosView {
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private GestionVehiculosView() {}

    static VBox construir(List<Visita> todasVisitas, Consumer<Persona> onAbrirExpediente) {
        Objects.requireNonNull(todasVisitas, "El listado de visitas es obligatorio.");
        List<Visita> conPlaca = todasVisitas.stream()
                .filter(v -> v.vehiculoPlaca() != null && !v.vehiculoPlaca().isBlank())
                .sorted(Comparator.comparing(Visita::fechaVisitaProgramada).reversed())
                .toList();

        long placasDistintas = conPlaca.stream()
                .map(v -> v.vehiculoPlaca().trim().toUpperCase(Locale.ROOT))
                .distinct().count();
        long dentro = conPlaca.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.DENTRO)
                .count();
        long conEntrada = conPlaca.stream()
                .filter(v -> v.fechaEntrada() != null)
                .count();

        HBox cabecera = new HBox(12);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().add("entity-detail-card");
        cabecera.getChildren().addAll(
                IconosSica.crearInsignia(IconosSica.Tipo.VEHICULO, 40, "rgba(37, 99, 235, 0.14)", "#2563EB"),
                new VBox(2,
                        etiquetaSeccion("Gestión Visual de Vehículos"),
                        etiquetaSub("Registro de placas vinculadas a visitas en SICA. "
                                + "La presencia refleja ingresos abiertos registrados y no constituye rastreo GPS.")));

        HBox kpis = new HBox(12,
                crearKpi("Movimientos con placa", Integer.toString(conPlaca.size()), "status-info"),
                crearKpi("Placas distintas", Long.toString(placasDistintas), "status-neutral"),
                crearKpi("Ingresos abiertos (Dentro)", Long.toString(dentro), "status-success"),
                crearKpi("Entradas registradas", Long.toString(conEntrada), "status-neutral"));
        kpis.setMaxHeight(Region.USE_PREF_SIZE);

        TablaPaginada<Visita> tabla = new TablaPaginada<>(
                conPlaca,
                v -> v.vehiculoPlaca() + " " + v.persona().nombre() + " "
                        + v.persona().documentoIdentidad() + " " + nombreEmpresa(v.persona()),
                Visita::id,
                List.of(
                        ComponentesSica.columnaConFoto(
                                "Placa / Vehículo", 170,
                                v -> IconosSica.crearInsignia(IconosSica.Tipo.VEHICULO, 36, "rgba(20, 43, 73, 0.12)", "#142B49"),
                                v -> v.vehiculoPlaca().toUpperCase(Locale.ROOT),
                                v -> "Visita #" + v.id()),
                        ComponentesSica.columnaConFoto(
                                "Persona vinculada", 215,
                                v -> AvataresSica.crearMiniaturaTabla(v.persona()),
                                v -> v.persona().nombre(),
                                v -> v.persona().documentoIdentidad()),
                        ComponentesSica.columna("Empresa", 170, v -> nombreEmpresa(v.persona())),
                        ComponentesSica.columna("Entrada", 128,
                                v -> v.fechaEntrada() == null ? "—" : v.fechaEntrada().format(FECHA_HORA)),
                        ComponentesSica.columna("Salida", 128,
                                v -> v.fechaSalida() == null ? "—" : v.fechaSalida().format(FECHA_HORA)),
                        ComponentesSica.columnaEstado(
                                "Estado", 155,
                                v -> v.estado().nombreEnCatalogo(),
                                v -> v.estado() == Visita.EstadoVisita.DENTRO ? "status-success"
                                        : v.estado() == Visita.EstadoVisita.APROBADO ? "status-info"
                                        : v.estado() == Visita.EstadoVisita.RECHAZADO ? "status-danger"
                                        : v.estado() == Visita.EstadoVisita.FUERA ? "status-neutral"
                                        : "status-warning",
                                null)),
                "registro vehicular",
                "registros vehiculares");
        tabla.campoBusqueda().setPromptText("Buscar por placa, persona o empresa…");
        tabla.configurarDetalleVisual(v -> crearFichaVehicular(v, conPlaca, onAbrirExpediente));
        if (onAbrirExpediente != null) {
            tabla.configurarDobleClic(v -> onAbrirExpediente.accept(v.persona()));
        }

        ComboBox<String> filtroEstado = new ComboBox<>();
        filtroEstado.getItems().addAll("Todos los estados", "Dentro", "Fuera", "Aprobado", "Rechazado",
                "Cerrada por Sistema (Salida Olvidada)");
        filtroEstado.setValue("Todos los estados");
        filtroEstado.valueProperty().addListener((obs, a, b) -> tabla.establecerFiltroExtra(v ->
                "Todos los estados".equals(b) || v.estado().nombreEnCatalogo().equals(b)));
        tabla.agregarFiltroControl(filtroEstado);

        if (!conPlaca.isEmpty()) {
            tabla.seleccionarPorClave(conPlaca.getFirst().id());
        }

        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox raiz = new VBox(14, cabecera, kpis, tabla);
        VBox.setVgrow(raiz, Priority.ALWAYS);
        return raiz;
    }

    static VBox crearFichaVehicular(
            Visita visita, List<Visita> historialGlobal, Consumer<Persona> onAbrirExpediente) {
        String placa = visita.vehiculoPlaca() == null ? "—" : visita.vehiculoPlaca().trim().toUpperCase(Locale.ROOT);
        Persona persona = visita.persona();

        // Insignia neutra tipo placa institucional (sin imágenes aleatorias de autos)
        Label placaLbl = new Label(placa);
        placaLbl.getStyleClass().add("plate-badge");
        Node vehIcon = IconosSica.crearInsignia(
                IconosSica.Tipo.VEHICULO, 68, "rgba(20, 43, 73, 0.12)", "#142B49");

        List<Visita> historialPlaca = historialGlobal.stream()
                .filter(v -> v.vehiculoPlaca() != null
                        && v.vehiculoPlaca().trim().equalsIgnoreCase(placa))
                .sorted(Comparator.comparing(Visita::fechaVisitaProgramada).reversed())
                .toList();

        FlowPane chips = new FlowPane(8, 6,
                placaLbl,
                crearChip(visita.estado().nombreEnCatalogo(),
                        visita.estado() == Visita.EstadoVisita.DENTRO ? "status-success" : "status-info"),
                crearChip(historialPlaca.size() + " registro(s) de esta placa", "status-neutral"));

        VBox info = new VBox(6,
                etiquetaHero("Vehículo · Placa " + placa),
                etiquetaSub("Persona asociada: " + persona.nombre() + " (" + persona.documentoIdentidad() + ") · "
                        + nombreEmpresa(persona)),
                chips);
        HBox.setHgrow(info, Priority.ALWAYS);

        Node fotoPersona = AvataresSica.crearAvatar(persona, 68);
        HBox top = new HBox(16, vehIcon, info, fotoPersona);
        top.setAlignment(Pos.CENTER_LEFT);
        if (onAbrirExpediente != null) {
            Button btnExp = new Button("Ver expediente");
            btnExp.getStyleClass().add("quick-action-button");
            btnExp.setGraphic(IconosSica.crear(IconosSica.Tipo.EXPEDIENTE, 14, "#2563EB"));
            btnExp.setOnAction(e -> onAbrirExpediente.accept(persona));
            top.getChildren().add(btnExp);
        }

        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(8);
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(c1, c2);
        dato(grid, 0, 0, "Visita relacionada", "Visita #" + visita.id());
        dato(grid, 1, 0, "Entrada registrada",
                visita.fechaEntrada() == null ? "Sin registro" : visita.fechaEntrada().format(FECHA_HORA));
        dato(grid, 0, 1, "Salida registrada",
                visita.fechaSalida() == null ? "Sin registro" : visita.fechaSalida().format(FECHA_HORA));
        dato(grid, 1, 1, "Evidencia fotográfica vehicular",
                "Sin fotografía vehicular almacenada en el esquema actual.");

        VBox tarjeta = new VBox(12, top, new Separator(), grid);
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    private static VBox crearKpi(String titulo, String valor, String estilo) {
        Label l = new Label(titulo);
        l.getStyleClass().add("entity-kv-label");
        Label v = new Label(valor);
        v.getStyleClass().add("entity-hero-title");
        v.setStyle("-fx-font-size: 22px;");
        Label b = new Label("MySQL");
        b.getStyleClass().addAll("status-chip", estilo);
        VBox card = new VBox(5, l, v, b);
        card.getStyleClass().add("entity-detail-card");
        card.setPadding(new Insets(10, 14, 10, 14));
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private static Label etiquetaSeccion(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("section-title");
        return l;
    }

    private static Label etiquetaHero(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("entity-hero-title");
        return l;
    }

    private static Label etiquetaSub(String t) {
        Label l = new Label(t);
        l.getStyleClass().add("panel-subtitle");
        l.setWrapText(true);
        return l;
    }

    private static Label crearChip(String t, String estilo) {
        Label l = new Label(t);
        l.getStyleClass().addAll("status-chip", estilo);
        return l;
    }

    private static void dato(GridPane g, int col, int row, String k, String v) {
        Label lk = new Label(k);
        lk.getStyleClass().add("entity-kv-label");
        Label lv = new Label(v);
        lv.getStyleClass().add("entity-kv-value");
        lv.setWrapText(true);
        g.add(new VBox(2, lk, lv), col, row);
    }

    private static String nombreEmpresa(Persona p) {
        return p.empresa() == null ? "Sin empresa" : p.empresa().nombre();
    }
}
