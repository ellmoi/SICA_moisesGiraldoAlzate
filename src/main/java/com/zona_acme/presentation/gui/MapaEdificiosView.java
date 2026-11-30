package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Visita;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import javafx.animation.ScaleTransition;
import javafx.animation.TranslateTransition;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.effect.DropShadow;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Pane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Line;
import javafx.scene.shape.Polygon;
import javafx.scene.shape.Rectangle;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.util.Duration;

/**
 * Representación isométrica interactiva del complejo empresarial en JavaFX puro (sin motores 3D).
 * Agrupa las empresas persistidas en MySQL en cuatro edificios (A, B, C y D), muestra indicadores
 * reales calculados desde las relaciones existentes y permite navegar a cada ficha empresarial.
 */
final class MapaEdificiosView {

    record EdificioResumen(
            String codigo,
            String nombre,
            String descripcion,
            List<Empresa> empresas,
            long personasVinculadas,
            long ocupacionRegistrada) {}

    private static final String[][] DEFINICIONES = {
        {"A", "Edificio A", "Torre Norte · Tecnología e Innovación"},
        {"B", "Edificio B", "Torre Oriente · Consultoría y Gestión"},
        {"C", "Edificio C", "Torre Sur · Ingeniería y Logística"},
        {"D", "Edificio D", "Torre Occidente · Servicios y Formación"}
    };

    private final List<EdificioResumen> edificios;
    private final Map<Integer, Long> personasPorEmpresa;
    private final Map<Integer, List<Persona>> listaPersonasPorEmpresa;
    private final Map<Integer, Long> dentroPorEmpresa;
    private final boolean animacionesSuaves;
    private final Consumer<Empresa> onSeleccionarEmpresa;
    private final Consumer<Persona> onAbrirExpediente;
    private final Consumer<Empresa> onVerPersonasEmpresa;
    private final Consumer<Empresa> onRegistrarPersonaEmpresa;

    private final Map<String, Group> nodosEdificio = new LinkedHashMap<>();
    private final Map<String, Polygon> techos = new LinkedHashMap<>();
    private final Map<String, Polygon> bases = new LinkedHashMap<>();
    private final VBox panelDetalleEdificio = new VBox(12);
    private final StackPane slotDiagramaRelacion = new StackPane();
    private final StackPane slotFichaEmpresa = new StackPane();
    private final VBox raiz;
    private String codigoSeleccionado = "A";

    MapaEdificiosView(
            List<Empresa> empresas,
            List<Persona> personas,
            List<Visita> visitasDentro,
            boolean animacionesSuaves,
            Consumer<Empresa> onSeleccionarEmpresa) {
        this(empresas, personas, visitasDentro, animacionesSuaves, onSeleccionarEmpresa, null);
    }

    MapaEdificiosView(
            List<Empresa> empresas,
            List<Persona> personas,
            List<Visita> visitasDentro,
            boolean animacionesSuaves,
            Consumer<Empresa> onSeleccionarEmpresa,
            Consumer<Persona> onAbrirExpediente) {
        this(empresas, personas, visitasDentro, animacionesSuaves, onSeleccionarEmpresa,
                onAbrirExpediente, null, null);
    }

    MapaEdificiosView(
            List<Empresa> empresas,
            List<Persona> personas,
            List<Visita> visitasDentro,
            boolean animacionesSuaves,
            Consumer<Empresa> onSeleccionarEmpresa,
            Consumer<Persona> onAbrirExpediente,
            Consumer<Empresa> onVerPersonasEmpresa,
            Consumer<Empresa> onRegistrarPersonaEmpresa) {
        Objects.requireNonNull(empresas, "El listado de empresas es obligatorio.");
        this.animacionesSuaves = animacionesSuaves;
        this.onSeleccionarEmpresa = onSeleccionarEmpresa;
        this.onAbrirExpediente = onAbrirExpediente;
        this.onVerPersonasEmpresa = onVerPersonasEmpresa;
        this.onRegistrarPersonaEmpresa = onRegistrarPersonaEmpresa;

        this.personasPorEmpresa = new LinkedHashMap<>();
        this.listaPersonasPorEmpresa = new LinkedHashMap<>();
        if (personas != null) {
            for (Persona p : personas) {
                if (p.empresa() != null && p.empresa().id() != null) {
                    personasPorEmpresa.merge(p.empresa().id(), 1L, Long::sum);
                    listaPersonasPorEmpresa.computeIfAbsent(p.empresa().id(), k -> new ArrayList<>()).add(p);
                }
            }
        }
        this.dentroPorEmpresa = new LinkedHashMap<>();
        if (visitasDentro != null) {
            visitasDentro.stream()
                    .map(Visita::persona)
                    .filter(p -> p.empresa() != null && p.empresa().id() != null)
                    .collect(java.util.stream.Collectors.toMap(Persona::id, p -> p, (a, b) -> a))
                    .values()
                    .forEach(p -> dentroPorEmpresa.merge(p.empresa().id(), 1L, Long::sum));
        }

        this.edificios = construirEdificios(empresas);
        this.raiz = construirVista();
        seleccionarEdificio("A");
    }

    Node nodo() {
        return raiz;
    }

    List<EdificioResumen> edificios() {
        return edificios;
    }

    private List<EdificioResumen> construirEdificios(List<Empresa> empresas) {
        List<Empresa> ordenadas = empresas.stream()
                .sorted(Comparator.comparing(Empresa::id))
                .toList();
        List<List<Empresa>> grupos = List.of(
                new ArrayList<>(), new ArrayList<>(), new ArrayList<>(), new ArrayList<>());
        for (int i = 0; i < ordenadas.size(); i++) {
            grupos.get(i % 4).add(ordenadas.get(i));
        }
        List<EdificioResumen> res = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            List<Empresa> emps = List.copyOf(grupos.get(i));
            long pers = emps.stream()
                    .mapToLong(e -> personasPorEmpresa.getOrDefault(e.id(), 0L)).sum();
            long ocup = emps.stream()
                    .mapToLong(e -> dentroPorEmpresa.getOrDefault(e.id(), 0L)).sum();
            res.add(new EdificioResumen(
                    DEFINICIONES[i][0], DEFINICIONES[i][1], DEFINICIONES[i][2], emps, pers, ocup));
        }
        return List.copyOf(res);
    }

    private VBox construirVista() {
        // Encabezado con aclaración honesta sobre la relación administrativa
        HBox cabecera = new HBox(12);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        cabecera.getStyleClass().add("entity-detail-card");
        Node icono = IconosSica.crearInsignia(
                IconosSica.Tipo.EMPRESA, 40, "rgba(37, 99, 235, 0.14)", "#2563EB");
        Label titulo = new Label("Complejo Empresarial · Mapa Interactivo de Edificios");
        titulo.getStyleClass().add("section-title");
        Label nota = new Label(
                "Selecciona una torre isométrica para explorar su directorio de empresas y métricas reales de MySQL. "
                        + "Agrupación administrativa de demostración (Edificios A–D); la ocupación refleja ingresos abiertos registrados.");
        nota.getStyleClass().add("panel-subtitle");
        nota.setWrapText(true);
        VBox textos = new VBox(2, titulo, nota);
        HBox.setHgrow(textos, Priority.ALWAYS);
        cabecera.getChildren().addAll(icono, textos);

        // Escenario isométrico arquitectónico (inspiración Nexus) + leyenda + diagrama
        Pane lienzo = crearLienzoIsometrico();
        HBox barraBotones = new HBox(8);
        barraBotones.setAlignment(Pos.CENTER);
        for (EdificioResumen ed : edificios) {
            Button btn = new Button(ed.nombre() + " · " + ed.empresas().size());
            btn.getStyleClass().add("top-ghost-btn");
            btn.setOnAction(e -> seleccionarEdificio(ed.codigo()));
            barraBotones.getChildren().add(btn);
        }

        HBox leyenda = new HBox(16,
                itemLeyenda("#2563EB", "Edificio seleccionado"),
                itemLeyenda("#10B981", "Con ingresos abiertos"),
                itemLeyenda("#64748B", "Sin ingresos abiertos"));
        leyenda.setAlignment(Pos.CENTER);
        leyenda.getStyleClass().add("nexus-legend-bar");

        VBox panelMapa = new VBox(12, lienzo, barraBotones, leyenda, slotDiagramaRelacion);
        panelMapa.getStyleClass().add("surface-card");
        panelMapa.setAlignment(Pos.CENTER);
        panelMapa.setPrefWidth(600);
        panelMapa.setMinWidth(480);

        panelDetalleEdificio.getStyleClass().add("surface-card");
        HBox.setHgrow(panelDetalleEdificio, Priority.ALWAYS);

        HBox cuerpo = new HBox(16, panelMapa, panelDetalleEdificio);
        VBox.setVgrow(cuerpo, Priority.ALWAYS);

        VBox vista = new VBox(14, cabecera, cuerpo, slotFichaEmpresa);
        VBox.setVgrow(vista, Priority.ALWAYS);
        return vista;
    }

    private static HBox itemLeyenda(String hex, String texto) {
        javafx.scene.layout.Region dot = new javafx.scene.layout.Region();
        dot.setMinSize(8, 8);
        dot.setMaxSize(8, 8);
        dot.setStyle("-fx-background-color: " + hex + "; -fx-background-radius: 4;");
        Label l = new Label(texto);
        l.getStyleClass().add("card-subtitle-clean");
        HBox h = new HBox(6, dot, l);
        h.setAlignment(Pos.CENTER_LEFT);
        return h;
    }

    private Pane crearLienzoIsometrico() {
        Pane pane = new Pane();
        pane.setPrefSize(580, 385);
        pane.setMinSize(520, 355);
        pane.setMaxSize(600, 395);
        pane.getStyleClass().add("nexus-campus-canvas");

        // Plataforma base arquitectónica con bisel exterior
        Polygon bordeExterno = new Polygon(
                290.0, 48.0,
                560.0, 194.0,
                290.0, 348.0,
                20.0, 194.0);
        bordeExterno.setFill(Color.web("#E2E8F0", 0.55));
        bordeExterno.setStroke(Color.web("#CBD5E1"));
        bordeExterno.setStrokeWidth(1.2);

        Polygon suelo = new Polygon(
                290.0, 58.0,
                546.0, 194.0,
                290.0, 336.0,
                34.0, 194.0);
        suelo.setFill(Color.web("#F8FAFC"));
        suelo.setStroke(Color.web("#CBD5E1"));
        suelo.setStrokeWidth(1.2);

        pane.getChildren().addAll(bordeExterno, suelo);

        // Retícula arquitectónica isométrica sutil (estilo Nexus)
        for (int i = 1; i <= 5; i++) {
            double t = i / 6.0;
            Line g1 = new Line(
                    290 - 256 * t, 58 + 136 * t,
                    546 - 256 * t, 194 + 142 * t);
            g1.setStroke(Color.web("#94A3B8", 0.22));
            g1.setStrokeWidth(0.8);
            Line g2 = new Line(
                    290 + 256 * t, 58 + 136 * t,
                    34 + 256 * t, 194 + 142 * t);
            g2.setStroke(Color.web("#94A3B8", 0.22));
            g2.setStrokeWidth(0.8);
            pane.getChildren().addAll(g1, g2);
        }

        // Vías peatonales / plaza central ilustrativa
        Line via1 = new Line(162, 126, 418, 266);
        via1.setStroke(Color.web("#CBD5E1", 0.85));
        via1.setStrokeWidth(9);
        Line via2 = new Line(418, 126, 162, 266);
        via2.setStroke(Color.web("#CBD5E1", 0.85));
        via2.setStrokeWidth(9);
        pane.getChildren().addAll(via1, via2);

        // Coordenadas y alturas de las 4 torres isométricas (orden pintor: atrás -> adelante)
        double[][] posiciones = {
            {290, 140, 88}, // A (Norte - atrás)
            {415, 206, 74}, // B (Oriente - derecha)
            {165, 206, 78}, // D (Occidente - izquierda)
            {290, 274, 68}  // C (Sur - frente)
        };
        int[] ordenEdificios = {0, 1, 3, 2}; // A, B, D, C

        for (int k = 0; k < 4; k++) {
            EdificioResumen ed = edificios.get(ordenEdificios[k]);
            double cx = posiciones[k][0];
            double cy = posiciones[k][1];
            double altura = posiciones[k][2];
            Group torre = crearTorreIsometrica(ed, cx, cy, 56, 30, altura);
            nodosEdificio.put(ed.codigo(), torre);
            pane.getChildren().add(torre);
        }
        return pane;
    }

    private Group crearTorreIsometrica(
            EdificioResumen ed, double cx, double cy, double dx, double dy, double h) {
        Group g = new Group();
        g.setCursor(Cursor.HAND);

        // Sombra / halo de selección en la base
        Polygon base = new Polygon(
                cx, cy - dy - 4,
                cx + dx + 6, cy + 2,
                cx, cy + dy + 6,
                cx - dx - 6, cy + 2);
        base.setFill(Color.web("#94A3B8", 0.25));
        base.setStroke(Color.TRANSPARENT);
        base.setStrokeWidth(2.4);
        bases.put(ed.codigo(), base);

        // Cara izquierda (más iluminada)
        Polygon izq = new Polygon(
                cx - dx, cy - h,
                cx, cy + dy - h,
                cx, cy + dy,
                cx - dx, cy);
        izq.setFill(Color.web("#1E3A5F"));
        izq.setStroke(Color.web("#0F2038"));
        izq.setStrokeWidth(0.9);

        // Cara derecha (más sombreada)
        Polygon der = new Polygon(
                cx, cy + dy - h,
                cx + dx, cy - h,
                cx + dx, cy,
                cx, cy + dy);
        der.setFill(Color.web("#142B49"));
        der.setStroke(Color.web("#0F2038"));
        der.setStrokeWidth(0.9);

        // Techo superior isométrico
        Polygon techo = new Polygon(
                cx, cy - dy - h,
                cx + dx, cy - h,
                cx, cy + dy - h,
                cx - dx, cy - h);
        techo.setFill(Color.web("#3B82F6"));
        techo.setStroke(Color.web("#93C5FD"));
        techo.setStrokeWidth(1.2);
        techos.put(ed.codigo(), techo);

        g.getChildren().addAll(base, izq, der, techo);

        // Ventanas arquitectónicas discretas en ambas caras
        for (int piso = 1; piso <= 3; piso++) {
            double yOff = h - piso * (h / 4.2);
            for (int col = 0; col < 2; col++) {
                double f = 0.26 + col * 0.40;
                Rectangle vIzq = new Rectangle(cx - dx * (1 - f) - 3, cy - yOff + dy * f - 4, 9, 5);
                vIzq.setFill(Color.web("#BFDBFE", 0.78));
                vIzq.setArcWidth(2);
                vIzq.setArcHeight(2);
                Rectangle vDer = new Rectangle(cx + dx * f - 5, cy - yOff + dy * (1 - f) - 4, 9, 5);
                vDer.setFill(Color.web("#93C5FD", 0.55));
                vDer.setArcWidth(2);
                vDer.setArcHeight(2);
                g.getChildren().addAll(vIzq, vDer);
            }
        }

        // Etiqueta flotante limpia en el techo
        Text lbl = new Text(ed.nombre());
        lbl.setFont(Font.font("Segoe UI", FontWeight.BOLD, 12));
        lbl.setFill(Color.WHITE);
        lbl.setX(cx - 28);
        lbl.setY(cy - h + 4);

        Text sub = new Text(ed.ocupacionRegistrada() + " dentro");
        sub.setFont(Font.font("Segoe UI", FontWeight.SEMI_BOLD, 10));
        sub.setFill(Color.web("#DBEAFE"));
        sub.setX(cx - 22);
        sub.setY(cy - h + 16);

        g.getChildren().addAll(lbl, sub);
        g.setEffect(new DropShadow(12, 0, 5, Color.web("#0F172A", 0.22)));

        g.setOnMouseEntered(e -> {
            if (animacionesSuaves && !ed.codigo().equals(codigoSeleccionado)) {
                animarElevacion(g, -4, 1.03);
            }
        });
        g.setOnMouseExited(e -> {
            if (animacionesSuaves && !ed.codigo().equals(codigoSeleccionado)) {
                animarElevacion(g, 0, 1.0);
            }
        });
        g.setOnMouseClicked(e -> seleccionarEdificio(ed.codigo()));
        return g;
    }

    void seleccionarEdificio(String codigo) {
        this.codigoSeleccionado = codigo;
        EdificioResumen elegido = edificios.stream()
                .filter(e -> e.codigo().equals(codigo))
                .findFirst().orElse(edificios.getFirst());

        for (EdificioResumen ed : edificios) {
            boolean activo = ed.codigo().equals(elegido.codigo());
            Polygon techo = techos.get(ed.codigo());
            Polygon base = bases.get(ed.codigo());
            Group g = nodosEdificio.get(ed.codigo());
            if (techo != null) {
                boolean tieneOcup = ed.ocupacionRegistrada() > 0;
                String colorTecho = activo ? "#2563EB" : (tieneOcup ? "#10B981" : "#475569");
                techo.setFill(Color.web(colorTecho));
                techo.setStroke(Color.web(activo ? "#FFFFFF" : (tieneOcup ? "#A7F3D0" : "#94A3B8")));
                techo.setStrokeWidth(activo ? 2.2 : 1.1);
            }
            if (base != null) {
                boolean tieneOcup = ed.ocupacionRegistrada() > 0;
                base.setFill(Color.web(activo ? "#2563EB" : (tieneOcup ? "#10B981" : "#94A3B8"),
                        activo ? 0.24 : 0.14));
                base.setStroke(activo ? Color.web("#2563EB") : Color.TRANSPARENT);
            }
            if (g != null) {
                AnimacionesSica.resaltarSeleccionEdificio(g, activo, animacionesSuaves);
            }
        }
        slotDiagramaRelacion.getChildren().setAll(
                DiagramasSica.relacionEdificiosEmpresas(edificios, elegido.codigo(), this::seleccionarEdificio));
        renderizarDetalleEdificio(elegido);
    }

    private void renderizarDetalleEdificio(EdificioResumen ed) {
        Label titulo = new Label(ed.nombre() + " · Directorio");
        titulo.getStyleClass().add("entity-hero-title");
        Label desc = new Label(ed.descripcion());
        desc.getStyleClass().add("panel-subtitle");

        HBox metricas = new HBox(10,
                miniKpi("Empresas", Integer.toString(ed.empresas().size()), "status-info"),
                miniKpi("Personas vinculadas", Long.toString(ed.personasVinculadas()), "status-neutral"),
                miniKpi("Ingresos abiertos", Long.toString(ed.ocupacionRegistrada()), "status-success"));

        VBox listaEmpresas = new VBox(8);
        for (Empresa emp : ed.empresas()) {
            long pers = personasPorEmpresa.getOrDefault(emp.id(), 0L);
            long dentro = dentroPorEmpresa.getOrDefault(emp.id(), 0L);

            Node emblema = IconosSica.crearEmblemaEmpresa(emp.nombre(), 36);
            Label nombre = new Label(emp.nombre());
            nombre.getStyleClass().add("table-person-name");
            String contacto = emp.contactoPrincipal() == null || emp.contactoPrincipal().isBlank()
                    ? "Sin contacto" : emp.contactoPrincipal();
            Label sub = new Label("Contacto: " + contacto + " · " + pers + " personas");
            sub.getStyleClass().add("table-person-sub");
            VBox textos = new VBox(2, nombre, sub);
            HBox.setHgrow(textos, Priority.ALWAYS);

            Label badge = new Label(dentro > 0 ? dentro + " dentro" : "0 dentro");
            badge.getStyleClass().addAll("status-chip", dentro > 0 ? "status-success" : "status-neutral");

            HBox fila = new HBox(10, emblema, textos, badge);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add("timeline-item");
            fila.setOnMouseClicked(e -> mostrarFichaEmpresa(emp, pers));
            listaEmpresas.getChildren().add(fila);
        }

        ScrollPane scroll = new ScrollPane(listaEmpresas);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(255);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        VBox.setVgrow(scroll, Priority.ALWAYS);

        panelDetalleEdificio.getChildren().setAll(new VBox(2, titulo, desc), metricas, scroll);
        if (!ed.empresas().isEmpty()) {
            Empresa primera = ed.empresas().getFirst();
            mostrarFichaEmpresa(primera, personasPorEmpresa.getOrDefault(primera.id(), 0L));
        } else {
            slotFichaEmpresa.getChildren().clear();
        }
    }

    private void mostrarFichaEmpresa(Empresa emp, long personasVinculadas) {
        VBox ficha = FichasDetalleSica.fichaEmpresa(emp, personasVinculadas);

        List<Persona> vinculadas = listaPersonasPorEmpresa.getOrDefault(emp.id(), List.of());
        if (!vinculadas.isEmpty()) {
            Label titPers = new Label("Personas vinculadas a " + emp.nombre() + " (" + vinculadas.size() + ")");
            titPers.getStyleClass().add("section-title");
            Label notaPers = new Label("Afiliación empresarial registrada en SICA (no indica ubicación física actual).");
            notaPers.getStyleClass().add("panel-subtitle");

            javafx.scene.layout.FlowPane chipsPers = new javafx.scene.layout.FlowPane(8, 8);
            chipsPers.setAlignment(Pos.CENTER_LEFT);
            vinculadas.stream().limit(6).forEach(p -> {
                Button btnP = new Button(p.nombre());
                btnP.setGraphic(AvataresSica.crearMiniaturaTabla(p));
                btnP.getStyleClass().add("quick-action-button");
                btnP.setDisable(onAbrirExpediente == null);
                if (onAbrirExpediente != null) {
                    btnP.setOnAction(e -> onAbrirExpediente.accept(p));
                }
                chipsPers.getChildren().add(btnP);
            });
            ficha.getChildren().addAll(new VBox(2, titPers, notaPers), chipsPers);
        }

        javafx.scene.layout.FlowPane accionesEmpresa = new javafx.scene.layout.FlowPane(8, 6);
        if (onVerPersonasEmpresa != null) {
            Button btnVerPers = new Button("Ver personas (" + personasVinculadas + ")");
            btnVerPers.getStyleClass().add("btn-primary-cta");
            btnVerPers.setOnAction(e -> onVerPersonasEmpresa.accept(emp));
            accionesEmpresa.getChildren().add(btnVerPers);
        }
        if (onRegistrarPersonaEmpresa != null) {
            Button btnRegPers = new Button("+ Registrar trabajador en empresa");
            btnRegPers.getStyleClass().add("quick-action-button");
            btnRegPers.setOnAction(e -> onRegistrarPersonaEmpresa.accept(emp));
            accionesEmpresa.getChildren().add(btnRegPers);
        }
        if (onSeleccionarEmpresa != null) {
            Button btnIr = new Button("Abrir en módulo Empresas");
            btnIr.getStyleClass().add("quick-action-button");
            btnIr.setOnAction(e -> onSeleccionarEmpresa.accept(emp));
            accionesEmpresa.getChildren().add(btnIr);
        }
        if (!accionesEmpresa.getChildren().isEmpty()) {
            ficha.getChildren().add(accionesEmpresa);
        }
        slotFichaEmpresa.getChildren().setAll(ficha);
        AnimacionesSica.aparecerPanel(ficha, animacionesSuaves);
    }

    private VBox miniKpi(String etiqueta, String valor, String estilo) {
        Label l = new Label(etiqueta);
        l.getStyleClass().add("entity-kv-label");
        Label v = new Label(valor);
        v.setStyle("-fx-font-size: 18px; -fx-font-weight: bold;");
        v.getStyleClass().add("entity-kv-value");
        Label b = new Label(etiqueta);
        b.getStyleClass().addAll("status-chip", estilo);
        b.setVisible(false);
        b.setManaged(false);
        VBox box = new VBox(2, l, v);
        box.setPadding(new Insets(8, 12, 8, 12));
        box.getStyleClass().add("evidence-card");
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private static void animarElevacion(Group g, double y, double escala) {
        TranslateTransition tt = new TranslateTransition(Duration.millis(160), g);
        tt.setToY(y);
        tt.play();
        ScaleTransition st = new ScaleTransition(Duration.millis(160), g);
        st.setToX(escala);
        st.setToY(escala);
        st.play();
    }
}
