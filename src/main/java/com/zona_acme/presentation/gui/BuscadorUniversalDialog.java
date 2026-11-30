package com.zona_acme.presentation.gui;

import com.zona_acme.application.BusquedaSicaService;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Categoria;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Resultado;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import javafx.animation.PauseTransition;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/**
 * Paleta de búsqueda global (Ctrl + K) conectada exclusivamente a {@link BusquedaSicaService}.
 * Muestra únicamente las categorías permitidas para el usuario autenticado, aplica debounce de 240 ms,
 * cancela respuestas obsoletas y soporta navegación completa por teclado (flechas, Enter y Escape).
 */
final class BuscadorUniversalDialog {
    private static final ExecutorService EJECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "sica-buscador-universal");
        t.setDaemon(true);
        return t;
    });

    private BuscadorUniversalDialog() {}

    static List<Categoria> categoriasAutorizadas(Set<String> permisos) {
        List<Categoria> permitidas = new ArrayList<>();
        if (permisos.contains("consultar_persona")) {
            permitidas.add(Categoria.PERSONAS);
            permitidas.add(Categoria.TRABAJADORES);
            permitidas.add(Categoria.INVITADOS);
        }
        if (permisos.contains("consultar_empresa")) {
            permitidas.add(Categoria.EMPRESAS);
        }
        if (permisos.contains("consultar_usuario")) {
            permitidas.add(Categoria.USUARIOS);
        }
        if (permisos.contains("consultar_visita")) {
            permitidas.add(Categoria.VISITAS);
            permitidas.add(Categoria.VEHICULOS);
        }
        if (permisos.contains("aprobar_visita")) {
            permitidas.add(Categoria.SOLICITUDES);
        }
        if (permisos.contains("consultar_incidente")) {
            permitidas.add(Categoria.INCIDENTES);
        }
        return List.copyOf(permitidas);
    }

    static String etiquetaCategoria(Categoria cat) {
        return switch (cat) {
            case PERSONAS -> "Personas";
            case TRABAJADORES -> "Trabajadores";
            case INVITADOS -> "Invitados";
            case EMPRESAS -> "Empresas";
            case USUARIOS -> "Usuarios";
            case VISITAS -> "Visitas";
            case SOLICITUDES -> "Solicitudes";
            case VEHICULOS -> "Vehículos";
            case INCIDENTES -> "Incidentes";
        };
    }

    static IconosSica.Tipo iconoCategoria(Categoria cat) {
        return switch (cat) {
            case PERSONAS, TRABAJADORES -> IconosSica.Tipo.PERSONA;
            case INVITADOS -> IconosSica.Tipo.VISITANTE;
            case EMPRESAS -> IconosSica.Tipo.EMPRESA;
            case USUARIOS -> IconosSica.Tipo.USUARIO;
            case VISITAS, SOLICITUDES -> IconosSica.Tipo.RELOJ;
            case VEHICULOS -> IconosSica.Tipo.VEHICULO;
            case INCIDENTES -> IconosSica.Tipo.INCIDENTE;
        };
    }

    /** Construye el nodo reutilizable de la paleta (útil tanto en diálogo como en verificación visual). */
    record ContenidoBusqueda(VBox nodo, Runnable cancelar) {}

    static ContenidoBusqueda construirContenido(
            Usuario actor,
            Set<String> permisos,
            BusquedaSicaService servicio,
            Consumer<Resultado> onAbrirResultado,
            Runnable onCerrar) {
        Objects.requireNonNull(actor);
        Objects.requireNonNull(servicio);

        List<Categoria> disponibles = categoriasAutorizadas(permisos);
        var consultaEnCurso = new AtomicReference<Task<?>>();
        PauseTransition debounce = new PauseTransition(Duration.millis(240));

        TextField campo = new TextField();
        campo.getStyleClass().add("login-input");
        campo.setPrefHeight(44);
        campo.setPromptText("Buscar personas, empresas, visitas, vehículos o incidentes… (↑↓ Enter Esc)");
        HBox.setHgrow(campo, Priority.ALWAYS);

        HBox barraBusqueda = new HBox(10,
                IconosSica.crearInsignia(IconosSica.Tipo.EXPEDIENTE, 40, "rgba(37,99,235,0.14)", "#2563EB"),
                campo);
        barraBusqueda.setAlignment(Pos.CENTER_LEFT);

        Label estado = new Label(disponibles.isEmpty()
                ? "Tu cuenta no dispone de categorías de búsqueda consultables."
                : "Escribe al menos un carácter para buscar en " + etiquetaCategoria(disponibles.getFirst()) + ".");
        estado.getStyleClass().add("panel-subtitle");

        ListView<Resultado> lista = new ListView<>();
        lista.setPrefHeight(330);
        lista.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Resultado r, boolean empty) {
                super.updateItem(r, empty);
                if (empty || r == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Node icono = IconosSica.crearInsignia(
                        iconoCategoria(r.categoria()), 34, "rgba(37,99,235,0.12)", "#2563EB");
                Label t = new Label(r.titulo());
                t.getStyleClass().add("table-person-name");
                Label d = new Label(r.detalle() == null ? "" : r.detalle());
                d.getStyleClass().add("table-person-sub");
                VBox tx = new VBox(2, t, d);
                HBox.setHgrow(tx, Priority.ALWAYS);
                Label catChip = new Label(etiquetaCategoria(r.categoria()) + " #" + r.id());
                catChip.getStyleClass().addAll("status-chip", "status-info");
                catChip.setStyle("-fx-font-size: 10.5px;");
                HBox fila = new HBox(10, icono, tx, catChip);
                fila.setAlignment(Pos.CENTER_LEFT);
                fila.setPadding(new Insets(4, 2, 4, 2));
                setGraphic(fila);
                setText(null);
            }
        });

        ToggleGroup grupoCat = new ToggleGroup();
        FlowPane categoriasBar = new FlowPane(6, 6);
        final Categoria[] catSeleccionada = {disponibles.isEmpty() ? null : disponibles.getFirst()};

        Runnable invalidarResultados = () -> {
            debounce.stop();
            Task<?> previa = consultaEnCurso.getAndSet(null);
            if (previa != null) {
                previa.cancel();
            }
            lista.getSelectionModel().clearSelection();
            lista.getItems().clear();
        };

        Runnable lanzarBusqueda = () -> {
            invalidarResultados.run();
            if (catSeleccionada[0] == null) {
                return;
            }
            String q = campo.getText() == null ? "" : campo.getText().strip();
            if (q.isEmpty()) {
                lista.getItems().clear();
                estado.setText("Escribe un término para buscar en " + etiquetaCategoria(catSeleccionada[0]) + ".");
                return;
            }
            estado.setText("Buscando en " + etiquetaCategoria(catSeleccionada[0]) + "…");
            Categoria objetivo = catSeleccionada[0];
            Task<List<Resultado>> tarea = new Task<>() {
                @Override
                protected List<Resultado> call() {
                    return servicio.buscar(actor, objetivo, q, 0, 20);
                }
            };
            consultaEnCurso.set(tarea);
            tarea.setOnSucceeded(event -> {
                if (!consultaEnCurso.compareAndSet(tarea, null)) {
                    return;
                }
                var resultados = tarea.getValue();
                lista.getItems().setAll(resultados);
                if (resultados.isEmpty()) {
                    estado.setText("Sin resultados para \"" + q + "\" en " + etiquetaCategoria(objetivo) + ".");
                } else {
                    estado.setText(resultados.size() + " resultado(s) disponibles en " + etiquetaCategoria(objetivo) + ".");
                    lista.getSelectionModel().selectFirst();
                }
            });
            tarea.setOnFailed(event -> {
                if (consultaEnCurso.compareAndSet(tarea, null)) {
                    estado.setText(tarea.getException() instanceof SecurityException
                            ? "Tu cuenta ya no tiene permiso para esta búsqueda."
                            : "No se pudo consultar " + etiquetaCategoria(objetivo) + ". Intenta de nuevo.");
                }
            });
            EJECUTOR.execute(tarea);
        };
        debounce.setOnFinished(e -> lanzarBusqueda.run());

        for (Categoria c : disponibles) {
            ToggleButton tb = new ToggleButton(etiquetaCategoria(c));
            tb.setToggleGroup(grupoCat);
            tb.getStyleClass().add("entry-option");
            tb.setStyle("-fx-padding: 5 12; -fx-font-size: 11.5px;");
            tb.setSelected(c == catSeleccionada[0]);
            tb.setOnAction(e -> {
                catSeleccionada[0] = c;
                debounce.stop();
                lanzarBusqueda.run();
                campo.requestFocus();
            });
            categoriasBar.getChildren().add(tb);
        }

        campo.textProperty().addListener((obs, a, b) -> {
            invalidarResultados.run();
            estado.setText("Escribiendo…");
            debounce.playFromStart();
        });

        Runnable abrirSeleccion = () -> {
            Resultado sel = lista.getSelectionModel().getSelectedItem();
            if (sel != null && onAbrirResultado != null) {
                onAbrirResultado.accept(sel);
                if (onCerrar != null) {
                    onCerrar.run();
                }
            }
        };

        campo.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.DOWN && !lista.getItems().isEmpty()) {
                lista.requestFocus();
                lista.getSelectionModel().selectFirst();
            } else if (e.getCode() == KeyCode.ENTER) {
                abrirSeleccion.run();
            } else if (e.getCode() == KeyCode.ESCAPE && onCerrar != null) {
                onCerrar.run();
            }
        });
        lista.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) {
                abrirSeleccion.run();
            } else if (e.getCode() == KeyCode.ESCAPE && onCerrar != null) {
                onCerrar.run();
            }
        });
        lista.setOnMouseClicked(e -> {
            if (e.getClickCount() == 2) {
                abrirSeleccion.run();
            }
        });

        Button btnAbrir = new Button("Abrir selección");
        btnAbrir.getStyleClass().add("login-submit");
        btnAbrir.setStyle("-fx-font-size: 12px; -fx-padding: 7 14;");
        btnAbrir.disableProperty().bind(lista.getSelectionModel().selectedItemProperty().isNull());
        btnAbrir.setOnAction(e -> abrirSeleccion.run());

        HBox pie = new HBox(10, estado, new javafx.scene.layout.Region(), btnAbrir);
        HBox.setHgrow(pie.getChildren().get(1), Priority.ALWAYS);
        pie.setAlignment(Pos.CENTER_LEFT);

        VBox contenedor = new VBox(12, barraBusqueda, categoriasBar, lista, pie);
        contenedor.getStyleClass().add("entity-detail-card");
        contenedor.setPrefWidth(720);
        Platform.runLater(campo::requestFocus);
        return new ContenidoBusqueda(contenedor, invalidarResultados);
    }

    static void mostrar(
            Stage owner,
            Usuario actor,
            Set<String> permisos,
            BusquedaSicaService servicio,
            ConfiguracionVisual config,
            Consumer<Resultado> onAbrirResultado) {
        mostrar(owner, actor, permisos, servicio, config, onAbrirResultado, null, null);
    }

    static void mostrar(
            Stage owner,
            Usuario actor,
            Set<String> permisos,
            BusquedaSicaService servicio,
            ConfiguracionVisual config,
            Consumer<Resultado> onAbrirResultado,
            Consumer<String> onAbrirEdificio,
            Runnable onAbrirComandos) {
        Dialog<Void> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.setTitle("Buscador universal · Ctrl + K");
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        var busqueda = construirContenido(actor, permisos, servicio, onAbrirResultado, dialogo::close);
        VBox contenido = busqueda.nodo();
        dialogo.setOnHidden(event -> busqueda.cancelar().run());

        // Accesos directos a Edificios y Operaciones autorizadas (§13)
        FlowPane accesosDirectos = new FlowPane(8, 6);
        accesosDirectos.setAlignment(Pos.CENTER_LEFT);
        if (onAbrirEdificio != null && permisos.contains("consultar_empresa")) {
            for (String codigo : List.of("A", "B", "C", "D")) {
                Button bEd = new Button("Edificio " + codigo);
                bEd.getStyleClass().add("quick-action-button");
                bEd.setOnAction(e -> {
                    dialogo.close();
                    onAbrirEdificio.accept(codigo);
                });
                accesosDirectos.getChildren().add(bEd);
            }
        }
        if (onAbrirComandos != null) {
            Button bCmd = new Button("Operaciones autorizadas (Ctrl+Shift+K)");
            bCmd.getStyleClass().add("quick-action-button");
            bCmd.setOnAction(e -> {
                dialogo.close();
                onAbrirComandos.run();
            });
            accesosDirectos.getChildren().add(bCmd);
        }
        if (!accesosDirectos.getChildren().isEmpty()) {
            Label lblAcc = new Label("Accesos rápidos de navegación");
            lblAcc.getStyleClass().add("panel-subtitle");
            contenido.getChildren().add(new VBox(6, lblAcc, accesosDirectos));
        }

        dialogo.getDialogPane().setContent(contenido);
        AnimacionesSica.aparecerPanel(contenido, config != null && config.animacionesSuaves());
        dialogo.showAndWait();
    }
}
