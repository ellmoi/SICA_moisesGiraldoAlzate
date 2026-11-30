package com.zona_acme.presentation.gui;

import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javafx.animation.PauseTransition;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.concurrent.Task;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Control;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ProgressIndicator;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import javafx.util.Duration;

/** Define tablas, selectores y formularios reutilizados por distintas pantallas. */
final class ComponentesSica {
    private static final int TAMANO_PAGINA_DEFECTO = 20;

    private ComponentesSica() {}

    static <T> TableColumn<T, String> columna(
            String titulo, double ancho, Function<T, String> valor) {
        TableColumn<T, String> columna = new TableColumn<>(titulo);
        columna.setPrefWidth(ancho);
        columna.setSortable(true);
        columna.setCellValueFactory(celda -> new ReadOnlyStringWrapper(
                valor.apply(celda.getValue()) == null ? "" : valor.apply(celda.getValue())));
        columna.setCellFactory(ignorada -> new TableCell<>() {
            private final Label etiqueta = new Label();

            {
                etiqueta.setWrapText(true);
                etiqueta.maxWidthProperty().bind(widthProperty().subtract(12));
            }

            @Override
            protected void updateItem(String texto, boolean vacia) {
                super.updateItem(texto, vacia);
                etiqueta.setText(texto);
                setGraphic(vacia ? null : etiqueta);
            }
        });
        return columna;
    }

    static <T> TableColumn<T, String> columnaNumerica(
            String titulo, double ancho, Function<T, String> valor) {
        TableColumn<T, String> columna = columna(titulo, ancho, valor);
        columna.setComparator((a, b) -> {
            Long na = intentarEntero(a);
            Long nb = intentarEntero(b);
            if (na != null && nb != null) {
                return Long.compare(na, nb);
            }
            return Comparator.nullsLast(String::compareToIgnoreCase).compare(a, b);
        });
        return columna;
    }

    static <T> TableColumn<T, String> columnaConFoto(
            String titulo,
            double ancho,
            Function<T, Node> proveedorFoto,
            Function<T, String> extractorNombre,
            Function<T, String> extractorSubtitulo) {
        TableColumn<T, String> columna = new TableColumn<>(titulo);
        columna.setPrefWidth(ancho);
        columna.setSortable(true);
        columna.setCellValueFactory(celda -> new ReadOnlyStringWrapper(
                extractorNombre.apply(celda.getValue()) == null ? "" : extractorNombre.apply(celda.getValue())));
        columna.setCellFactory(ignorada -> new TableCell<>() {
            private final Label lblNombre = new Label();
            private final Label lblSub = new Label();
            private final VBox textos = new VBox(2, lblNombre, lblSub);
            private final StackPane slotFoto = new StackPane();
            private final HBox fila = new HBox(10, slotFoto, textos);

            {
                lblNombre.getStyleClass().add("table-person-name");
                lblNombre.setWrapText(false);
                lblNombre.setMaxWidth(Double.MAX_VALUE);
                lblSub.getStyleClass().add("table-person-sub");
                lblSub.setWrapText(false);
                lblSub.setMaxWidth(Double.MAX_VALUE);
                textos.setAlignment(Pos.CENTER_LEFT);
                textos.setMinWidth(0);
                HBox.setHgrow(textos, Priority.ALWAYS);
                slotFoto.setMinSize(38, 38);
                slotFoto.setPrefSize(38, 38);
                slotFoto.setMaxSize(38, 38);
                fila.setAlignment(Pos.CENTER_LEFT);
                fila.setPrefHeight(46);
                fila.setMaxHeight(48);
                fila.getStyleClass().add("table-person-cell");
                setPrefHeight(54);
            }

            @Override
            protected void updateItem(String nombre, boolean vacia) {
                super.updateItem(nombre, vacia);
                if (vacia || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                T item = getTableRow().getItem();
                lblNombre.setText(nombre == null ? "" : nombre);
                String sub = extractorSubtitulo == null ? null : extractorSubtitulo.apply(item);
                boolean tieneSub = sub != null && !sub.isBlank();
                lblSub.setText(tieneSub ? sub : "");
                lblSub.setVisible(tieneSub);
                lblSub.setManaged(tieneSub);
                Node foto = proveedorFoto == null ? null : proveedorFoto.apply(item);
                if (foto != null) {
                    slotFoto.getChildren().setAll(foto);
                    slotFoto.setVisible(true);
                    slotFoto.setManaged(true);
                } else {
                    slotFoto.getChildren().clear();
                    slotFoto.setVisible(false);
                    slotFoto.setManaged(false);
                }
                setText(null);
                setGraphic(fila);
            }
        });
        return columna;
    }

    static <T> TableColumn<T, String> columnaEstado(
            String titulo,
            double ancho,
            Function<T, String> valor,
            Function<T, String> estiloChip,
            Function<T, String> descripcionTooltip) {
        TableColumn<T, String> columna = new TableColumn<>(titulo);
        columna.setPrefWidth(ancho);
        columna.setSortable(true);
        columna.setCellValueFactory(celda -> new ReadOnlyStringWrapper(valor.apply(celda.getValue())));
        columna.setCellFactory(ignorada -> new TableCell<>() {
            private final Label chip = new Label();
            private final HBox contenedor = new HBox(chip);

            {
                chip.setWrapText(true);
                chip.setMinHeight(Region.USE_PREF_SIZE);
                chip.setMaxWidth(Region.USE_PREF_SIZE);
                chip.maxWidthProperty().unbind();
                contenedor.setAlignment(Pos.CENTER_LEFT);
                contenedor.maxWidthProperty().bind(widthProperty().subtract(12));
            }

            @Override
            protected void updateItem(String texto, boolean vacia) {
                super.updateItem(texto, vacia);
                if (vacia || getTableRow() == null || getTableRow().getItem() == null) {
                    setGraphic(null);
                    setTooltip(null);
                    return;
                }
                T item = getTableRow().getItem();
                chip.setText(texto);
                chip.getStyleClass().setAll("status-chip", estiloChip.apply(item));
                String ayuda = descripcionTooltip == null ? null : descripcionTooltip.apply(item);
                chip.setTooltip(ayuda == null || ayuda.isBlank() ? null : new Tooltip(ayuda));
                setGraphic(contenedor);
            }
        });
        return columna;
    }

    private static Long intentarEntero(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(texto.trim());
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    static VBox crearEstadoError(String titulo, String detalle, Runnable reintentar) {
        Label icono = new Label("!");
        icono.getStyleClass().add("error-state-icon");
        Label cabecera = new Label(titulo);
        cabecera.getStyleClass().add("section-title");
        Label texto = new Label(detalle);
        texto.setWrapText(true);
        texto.getStyleClass().add("help-copy");
        VBox caja = new VBox(8, icono, cabecera, texto);
        caja.setAlignment(Pos.CENTER);
        caja.getStyleClass().add("error-state-card");
        if (reintentar != null) {
            Button boton = new Button("Reintentar");
            boton.getStyleClass().add("quick-action-button");
            boton.setOnAction(event -> reintentar.run());
            caja.getChildren().add(boton);
        }
        return caja;
    }

    static final class TablaPaginada<T> extends VBox {
        private final TableView<T> tabla = new TableView<>();
        private final ObservableList<T> origen = FXCollections.observableArrayList();
        private final FilteredList<T> filtrados = new FilteredList<>(origen);
        private final SortedList<T> ordenados = new SortedList<>(filtrados);
        private final ObservableList<T> paginaActual = FXCollections.observableArrayList();
        private final TextField busqueda = new TextField();
        private final FlowPane barraFiltros = new FlowPane(8, 8);
        private final Label contador = new Label();
        private final Label indicadorPagina = new Label();
        private final Button anterior = new Button("← Anterior");
        private final Button siguiente = new Button("Siguiente →");
        private final HBox barraPaginacion = new HBox(10);
        private final javafx.scene.layout.StackPane contenedorDetalle = new javafx.scene.layout.StackPane();
        private final VBox cajaDetalle = new VBox(8);
        private final FlowPane accionesContextuales = new FlowPane(8, 8);
        private final Function<T, String> describir;
        private Function<T, Node> proveedorDetalleVisual;
        private Consumer<T> accionDobleClic;
        private final Function<T, Object> claveExtractor;
        private final String etiquetaSingular;
        private final String etiquetaPlural;
        private final int tamanoPagina;
        private Predicate<T> filtroExtra = item -> true;
        private Supplier<String> mensajeVacioPersonalizado;
        private int indicePagina = 0;
        private Object claveResaltada;
        private boolean actualizandoPagina = false;

        TablaPaginada(
                List<T> registros,
                Function<T, String> describir,
                Function<T, Object> claveExtractor,
                List<TableColumn<T, String>> columnas,
                String etiquetaSingular,
                String etiquetaPlural) {
            this(registros, describir, claveExtractor, columnas,
                    etiquetaSingular, etiquetaPlural, TAMANO_PAGINA_DEFECTO);
        }

        TablaPaginada(
                List<T> registros,
                Function<T, String> describir,
                Function<T, Object> claveExtractor,
                List<TableColumn<T, String>> columnas,
                String etiquetaSingular,
                String etiquetaPlural,
                int tamanoPagina) {
            super(10);
            this.describir = Objects.requireNonNull(describir);
            this.claveExtractor = claveExtractor;
            this.etiquetaSingular = etiquetaSingular;
            this.etiquetaPlural = etiquetaPlural;
            this.tamanoPagina = Math.max(5, tamanoPagina);

            tabla.getStyleClass().add("records-table");
            tabla.setFixedCellSize(54);
            tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
            tabla.getColumns().setAll(columnas);
            tabla.setItems(paginaActual);
            tabla.setSortPolicy(tv -> {
                ordenados.setComparator(tv.getComparator());
                indicePagina = 0;
                refrescarPagina();
                return true;
            });
            tabla.setRowFactory(tv -> new TableRow<>() {
                @Override
                protected void updateItem(T item, boolean vacia) {
                    super.updateItem(item, vacia);
                    getStyleClass().remove("row-highlighted");
                    if (!vacia && item != null && claveResaltada != null && claveExtractor != null
                            && Objects.equals(claveResaltada, claveExtractor.apply(item))) {
                        getStyleClass().add("row-highlighted");
                    }
                }
            });
            tabla.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && accionDobleClic != null) {
                    T seleccionado = tabla.getSelectionModel().getSelectedItem();
                    if (seleccionado != null) {
                        accionDobleClic.accept(seleccionado);
                    }
                }
            });
            tabla.setOnKeyPressed(event -> {
                if (event.getCode() == javafx.scene.input.KeyCode.ENTER && accionDobleClic != null) {
                    T seleccionado = tabla.getSelectionModel().getSelectedItem();
                    if (seleccionado != null) {
                        accionDobleClic.accept(seleccionado);
                    }
                }
            });

            busqueda.setPromptText("Buscar en la consulta…");
            busqueda.setPrefWidth(210);
            busqueda.setAccessibleText("Buscar en los registros de la tabla");
            busqueda.textProperty().addListener((obs, ant, val) -> aplicarFiltros());

            barraFiltros.setAlignment(Pos.CENTER_LEFT);
            barraFiltros.getStyleClass().add("visit-filters");
            barraFiltros.getChildren().add(busqueda);

            contador.getStyleClass().add("table-counter");
            indicadorPagina.getStyleClass().add("panel-subtitle");
            anterior.getStyleClass().add("quick-action-button");
            siguiente.getStyleClass().add("quick-action-button");
            anterior.setOnAction(event -> {
                if (indicePagina > 0) {
                    indicePagina--;
                    refrescarPagina();
                }
            });
            siguiente.setOnAction(event -> {
                if (indicePagina + 1 < totalPaginas()) {
                    indicePagina++;
                    refrescarPagina();
                }
            });
            Region espaciador = new Region();
            HBox.setHgrow(espaciador, Priority.ALWAYS);
            barraPaginacion.setAlignment(Pos.CENTER_LEFT);
            barraPaginacion.getStyleClass().add("pagination-bar");
            barraPaginacion.getChildren().addAll(contador, espaciador, anterior, indicadorPagina, siguiente);

            cajaDetalle.getStyleClass().add("detail-card-modern");
            cajaDetalle.getChildren().add(contenedorDetalle);
            cajaDetalle.setVisible(false);
            cajaDetalle.managedProperty().bind(cajaDetalle.visibleProperty());

            accionesContextuales.setAlignment(Pos.CENTER_LEFT);
            accionesContextuales.getStyleClass().add("table-actions-bar");
            accionesContextuales.setVisible(false);
            accionesContextuales.managedProperty().bind(accionesContextuales.visibleProperty());

            tabla.getSelectionModel().selectedItemProperty().addListener((obs, ant, registro) -> actualizarDetalleSeleccionado(registro));

            ordenados.addListener((ListChangeListener<T>) cambio -> {
                if (!actualizandoPagina) {
                    refrescarPagina();
                }
            });

            VBox.setVgrow(tabla, Priority.ALWAYS);
            getChildren().addAll(barraFiltros, barraPaginacion, tabla, accionesContextuales, cajaDetalle);
            origen.setAll(registros);
            aplicarFiltros();
        }

        TableView<T> tabla() {
            return tabla;
        }

        ObservableList<T> origen() {
            return origen;
        }

        TextField campoBusqueda() {
            return busqueda;
        }

        FlowPane barraFiltros() {
            return barraFiltros;
        }

        void configurarPlaceholder(Supplier<String> proveedor) {
            this.mensajeVacioPersonalizado = proveedor;
            actualizarPlaceholder();
        }

        void agregarFiltroControl(Node control) {
            barraFiltros.getChildren().add(control);
        }

        void establecerFiltroExtra(Predicate<T> predicado) {
            this.filtroExtra = predicado == null ? item -> true : predicado;
            aplicarFiltros();
        }

        void agregarAccionContextual(Node control) {
            accionesContextuales.getChildren().add(control);
            accionesContextuales.setVisible(true);
        }

        void configurarDetalleVisual(Function<T, Node> proveedorDetalle) {
            this.proveedorDetalleVisual = proveedorDetalle;
            actualizarDetalleSeleccionado(tabla.getSelectionModel().getSelectedItem());
        }

        void configurarDobleClic(Consumer<T> accion) {
            this.accionDobleClic = accion;
        }

        private void actualizarDetalleSeleccionado(T registro) {
            cajaDetalle.setVisible(registro != null);
            if (registro == null) {
                contenedorDetalle.getChildren().clear();
                return;
            }
            Node nodo = proveedorDetalleVisual != null
                    ? proveedorDetalleVisual.apply(registro)
                    : FichasDetalleSica.fichaTextoEstructurado("Detalle del registro seleccionado", describir.apply(registro));
            contenedorDetalle.getChildren().setAll(nodo);
        }

        void aplicarFiltros() {
            String termino = CatalogoOperacionesSica.normalizar(busqueda.getText());
            String[] tokens = termino.isBlank() ? new String[0] : termino.split("\\s+");
            filtrados.setPredicate(item -> {
                if (!filtroExtra.test(item)) {
                    return false;
                }
                if (tokens.length == 0) {
                    return true;
                }
                String texto = CatalogoOperacionesSica.normalizar(describir.apply(item));
                for (String token : tokens) {
                    if (!texto.contains(token)) {
                        return false;
                    }
                }
                return true;
            });
            indicePagina = 0;
            refrescarPagina();
        }

        void actualizarDatos(List<T> nuevosRegistros) {
            T seleccionado = tabla.getSelectionModel().getSelectedItem();
            Object claveSeleccion = seleccionado != null && claveExtractor != null
                    ? claveExtractor.apply(seleccionado) : null;
            origen.setAll(nuevosRegistros);
            aplicarFiltros();
            if (claveSeleccion != null) {
                seleccionarPorClave(claveSeleccion);
            }
        }

        void seleccionarPorClave(Object clave) {
            if (clave == null || claveExtractor == null) {
                return;
            }
            for (int i = 0; i < ordenados.size(); i++) {
                if (Objects.equals(clave, claveExtractor.apply(ordenados.get(i)))) {
                    indicePagina = i / tamanoPagina;
                    refrescarPagina();
                    T objetivo = ordenados.get(i);
                    tabla.getSelectionModel().select(objetivo);
                    tabla.scrollTo(objetivo);
                    return;
                }
            }
        }

        void resaltarClave(Object clave, boolean animacionesSuaves) {
            claveResaltada = clave;
            seleccionarPorClave(clave);
            tabla.refresh();
            if (animacionesSuaves && clave != null) {
                PauseTransition pausa = new PauseTransition(Duration.seconds(4));
                pausa.setOnFinished(event -> {
                    if (Objects.equals(claveResaltada, clave)) {
                        claveResaltada = null;
                        tabla.refresh();
                    }
                });
                pausa.play();
            }
        }

        Object claveSeleccionada() {
            T item = tabla.getSelectionModel().getSelectedItem();
            return item != null && claveExtractor != null ? claveExtractor.apply(item) : null;
        }

        int paginaActual() {
            return indicePagina;
        }

        void irAPagina(int pagina) {
            indicePagina = Math.max(0, Math.min(pagina, Math.max(0, totalPaginas() - 1)));
            refrescarPagina();
        }

        private int totalPaginas() {
            return Math.max(1, (int) Math.ceil((double) ordenados.size() / tamanoPagina));
        }

        private void refrescarPagina() {
            actualizandoPagina = true;
            try {
                int total = ordenados.size();
                int paginas = totalPaginas();
                if (indicePagina >= paginas) {
                    indicePagina = Math.max(0, paginas - 1);
                }
                int inicio = indicePagina * tamanoPagina;
                int fin = Math.min(inicio + tamanoPagina, total);
                paginaActual.setAll(inicio < fin ? ordenados.subList(inicio, fin) : List.of());

                boolean paginar = total > tamanoPagina;
                anterior.setVisible(paginar);
                anterior.setManaged(paginar);
                siguiente.setVisible(paginar);
                siguiente.setManaged(paginar);
                indicadorPagina.setVisible(paginar);
                indicadorPagina.setManaged(paginar);
                anterior.setDisable(indicePagina <= 0);
                siguiente.setDisable(indicePagina + 1 >= paginas);
                indicadorPagina.setText("Página " + (indicePagina + 1) + " de " + paginas);

                if (total == 0) {
                    contador.setText("0 " + etiquetaPlural);
                } else if (paginar) {
                    contador.setText("Mostrando " + (inicio + 1) + "–" + fin + " de " + total + " "
                            + (total == 1 ? etiquetaSingular : etiquetaPlural));
                } else if (total < origen.size()) {
                    contador.setText(total + " de " + origen.size() + " " + etiquetaPlural);
                } else {
                    contador.setText(total + " " + (total == 1 ? etiquetaSingular : etiquetaPlural));
                }
                actualizarPlaceholder();
            } finally {
                actualizandoPagina = false;
            }
        }

        private void actualizarPlaceholder() {
            String texto;
            if (mensajeVacioPersonalizado != null) {
                texto = mensajeVacioPersonalizado.get();
            } else if (origen.isEmpty()) {
                texto = "No hay " + etiquetaPlural + " para mostrar.";
            } else {
                texto = "Ningún registro coincide con los filtros aplicados.";
            }
            Label etiqueta = new Label(texto);
            etiqueta.getStyleClass().add("empty-state-table");
            etiqueta.setWrapText(true);
            tabla.setPlaceholder(etiqueta);
        }
    }

    static final class SelectorBuscable<T> extends VBox {
        private final TextField filtro = new TextField();
        private final ComboBox<T> combo = new ComboBox<>();
        private final List<T> todos;
        private final Function<T, String> etiqueta;

        SelectorBuscable(
                List<T> elementos,
                Function<T, String> etiqueta,
                String placeholderFiltro,
                String placeholderCombo) {
            super(5);
            this.todos = List.copyOf(elementos);
            this.etiqueta = Objects.requireNonNull(etiqueta);

            filtro.setPromptText(placeholderFiltro);
            filtro.setAccessibleText(placeholderFiltro);
            filtro.getStyleClass().add("selector-filter");
            combo.setPromptText(placeholderCombo);
            combo.setMaxWidth(Double.MAX_VALUE);
            combo.setAccessibleText(placeholderCombo);
            combo.setCellFactory(list -> crearCelda());
            combo.setButtonCell(crearCelda());
            combo.getItems().setAll(todos);

            filtro.textProperty().addListener((obs, ant, val) -> {
                String termino = CatalogoOperacionesSica.normalizar(val);
                T seleccionadoAntes = combo.getValue();
                List<T> filtrados = todos.stream()
                        .filter(item -> termino.isBlank()
                                || CatalogoOperacionesSica.normalizar(etiqueta.apply(item)).contains(termino))
                        .toList();
                combo.getItems().setAll(filtrados);
                if (seleccionadoAntes != null && filtrados.contains(seleccionadoAntes)) {
                    combo.setValue(seleccionadoAntes);
                } else if (filtrados.size() == 1 && !termino.isBlank()) {
                    combo.setValue(filtrados.getFirst());
                } else {
                    combo.setValue(null);
                }
            });

            getChildren().addAll(filtro, combo);
        }

        private ListCell<T> crearCelda() {
            return new ListCell<>() {
                @Override
                protected void updateItem(T item, boolean vacia) {
                    super.updateItem(item, vacia);
                    setText(vacia || item == null ? null : etiqueta.apply(item));
                }
            };
        }

        T valorSeleccionado() {
            return combo.getValue();
        }

        void seleccionar(T valor) {
            combo.setValue(valor);
        }

        ComboBox<T> combo() {
            return combo;
        }

        TextField filtro() {
            return filtro;
        }
    }

    static final class SelectorFechaHora extends HBox {
        private final DatePicker fecha = new DatePicker();
        private final Spinner<Integer> hora;
        private final Spinner<Integer> minuto;

        SelectorFechaHora(LocalDateTime inicial, String descripcion) {
            super(8);
            setAlignment(Pos.CENTER_LEFT);
            LocalDateTime base = inicial == null ? LocalDateTime.now().withSecond(0).withNano(0) : inicial;
            fecha.setValue(base.toLocalDate());
            fecha.setPrefWidth(148);
            fecha.setEditable(false);
            fecha.setAccessibleText(descripcion + " (fecha)");

            hora = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 23, base.getHour()));
            hora.setEditable(true);
            hora.setPrefWidth(72);
            hora.setAccessibleText(descripcion + " (hora)");
            minuto = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 59, base.getMinute()));
            minuto.setEditable(true);
            minuto.setPrefWidth(72);
            minuto.setAccessibleText(descripcion + " (minuto)");

            Label dosPuntos = new Label(":");
            dosPuntos.getStyleClass().add("form-time-sep");
            getChildren().addAll(fecha, hora, dosPuntos, minuto);
        }

        LocalDateTime valor() {
            LocalDate d = fecha.getValue();
            if (d == null) {
                return null;
            }
            hora.increment(0);
            minuto.increment(0);
            return LocalDateTime.of(d, LocalTime.of(hora.getValue(), minuto.getValue()));
        }

        void establecer(LocalDateTime valor) {
            if (valor == null) {
                return;
            }
            fecha.setValue(valor.toLocalDate());
            hora.getValueFactory().setValue(valor.getHour());
            minuto.getValueFactory().setValue(valor.getMinute());
        }

        DatePicker campoFecha() {
            return fecha;
        }
    }

    record ResultadoValidacion(String mensaje, Control foco) {
        static ResultadoValidacion ok() {
            return new ResultadoValidacion(null, null);
        }

        static ResultadoValidacion error(String mensaje, Control foco) {
            return new ResultadoValidacion(mensaje, foco);
        }

        boolean esValido() {
            return mensaje == null || mensaje.isBlank();
        }
    }

    static final class FormularioDialogo<R> {
        private final Stage owner;
        private final PreferenciasAprendizaje.ConfiguracionVisual configuracionVisual;
        private final String titulo;
        private final String subtitulo;
        private final String textoBotonGuardar;
        private final GridPane rejilla = new GridPane();
        private final List<Control> controlesObservados = new ArrayList<>();
        private final AtomicBoolean modificado = new AtomicBoolean(false);
        private final List<Node> encabezados = new ArrayList<>();
        private int filaActual = 0;
        private Control primerFoco;

        FormularioDialogo(
                Stage owner,
                PreferenciasAprendizaje.ConfiguracionVisual configuracionVisual,
                String titulo,
                String subtitulo,
                String textoBotonGuardar) {
            this.owner = Objects.requireNonNull(owner);
            this.configuracionVisual = configuracionVisual;
            this.titulo = Objects.requireNonNull(titulo);
            this.subtitulo = subtitulo;
            this.textoBotonGuardar = textoBotonGuardar;

            rejilla.setHgap(12);
            rejilla.setVgap(10);
            rejilla.getStyleClass().add("form-grid");
            ColumnConstraints colEtiqueta = new ColumnConstraints();
            colEtiqueta.setMinWidth(145);
            colEtiqueta.setPrefWidth(160);
            ColumnConstraints colCampo = new ColumnConstraints();
            colCampo.setHgrow(Priority.ALWAYS);
            colCampo.setPrefWidth(320);
            rejilla.getColumnConstraints().addAll(colEtiqueta, colCampo);
        }

        FormularioDialogo<R> agregarCampo(String etiqueta, boolean obligatorio, Node control) {
            Label lbl = new Label(obligatorio ? etiqueta + " *" : etiqueta);
            lbl.getStyleClass().add("form-label");
            lbl.setWrapText(true);
            if (control instanceof Control c) {
                lbl.setLabelFor(c);
                if (primerFoco == null) {
                    primerFoco = c;
                }
                observarCambios(c);
            } else if (control instanceof SelectorBuscable<?> sb) {
                lbl.setLabelFor(sb.filtro());
                if (primerFoco == null) {
                    primerFoco = sb.filtro();
                }
                observarCambios(sb.filtro());
                observarCambios(sb.combo());
            } else if (control instanceof SelectorFechaHora sfh) {
                lbl.setLabelFor(sfh.campoFecha());
                if (primerFoco == null) {
                    primerFoco = sfh.campoFecha();
                }
                observarCambios(sfh.campoFecha());
            }
            GridPane.setHgrow(control, Priority.ALWAYS);
            rejilla.add(lbl, 0, filaActual);
            rejilla.add(control, 1, filaActual);
            filaActual++;
            return this;
        }

        FormularioDialogo<R> agregarEncabezado(Node nodo) {
            if (nodo != null) {
                encabezados.add(nodo);
            }
            return this;
        }

        FormularioDialogo<R> agregarNota(String texto) {
            Label nota = new Label(texto);
            nota.setWrapText(true);
            nota.getStyleClass().add("form-hint");
            rejilla.add(nota, 0, filaActual, 2, 1);
            filaActual++;
            return this;
        }

        private void observarCambios(Control control) {
            controlesObservados.add(control);
            if (control instanceof TextInputControl texto) {
                texto.textProperty().addListener((obs, ant, val) -> modificado.set(true));
            } else if (control instanceof ComboBox<?> combo) {
                combo.valueProperty().addListener((obs, ant, val) -> modificado.set(true));
            } else if (control instanceof DatePicker dp) {
                dp.valueProperty().addListener((obs, ant, val) -> modificado.set(true));
            }
        }

        void mostrarYEjecutar(
                Supplier<ResultadoValidacion> validador,
                Supplier<R> operacionSegundoPlano,
                Consumer<R> alCompletar,
                Consumer<String> alNotificarActividad) {
            Dialog<R> dialogo = new Dialog<>();
            dialogo.initOwner(owner);
            TemaSica.aplicar(dialogo.getDialogPane(), configuracionVisual);
            dialogo.getDialogPane().getStyleClass().add("sica-dialog");
            dialogo.getDialogPane().setMinWidth(520);
            dialogo.setTitle(titulo);
            dialogo.setHeaderText(titulo);
            dialogo.setResizable(true);

            Label ayudaObligatorios = new Label(
                    (subtitulo == null || subtitulo.isBlank() ? "" : subtitulo + " · ")
                            + "Los campos marcados con * son obligatorios.");
            ayudaObligatorios.setWrapText(true);
            ayudaObligatorios.getStyleClass().add("form-hint");

            Label errorLabel = new Label();
            errorLabel.setWrapText(true);
            errorLabel.getStyleClass().add("form-error-banner");
            errorLabel.visibleProperty().bind(errorLabel.textProperty().isNotEmpty());
            errorLabel.managedProperty().bind(errorLabel.visibleProperty());

            ProgressIndicator spinner = new ProgressIndicator();
            spinner.setMaxSize(18, 18);
            Label textoEstado = new Label("Procesando solicitud…");
            textoEstado.getStyleClass().add("panel-subtitle");
            HBox filaProgreso = new HBox(8, spinner, textoEstado);
            filaProgreso.setAlignment(Pos.CENTER_LEFT);
            filaProgreso.setVisible(false);
            filaProgreso.managedProperty().bind(filaProgreso.visibleProperty());

            VBox cuerpo = new VBox(12);
            cuerpo.getChildren().addAll(encabezados);
            cuerpo.getChildren().addAll(ayudaObligatorios, rejilla, errorLabel, filaProgreso);
            cuerpo.getStyleClass().add("dialog-fields");
            dialogo.getDialogPane().setContent(cuerpo);
            AnimacionesSica.aparecerPanel(cuerpo,
                    configuracionVisual != null && configuracionVisual.animacionesSuaves());

            ButtonType botonGuardar = new ButtonType(textoBotonGuardar, ButtonBar.ButtonData.OK_DONE);
            dialogo.getDialogPane().getButtonTypes().addAll(botonGuardar, ButtonType.CANCEL);

            Button btnGuardar = (Button) dialogo.getDialogPane().lookupButton(botonGuardar);
            Button btnCancelar = (Button) dialogo.getDialogPane().lookupButton(ButtonType.CANCEL);
            btnGuardar.setDefaultButton(true);

            AtomicBoolean enviando = new AtomicBoolean(false);
            AtomicBoolean completado = new AtomicBoolean(false);

            btnGuardar.addEventFilter(ActionEvent.ACTION, evento -> {
                evento.consume();
                if (enviando.get()) {
                    return;
                }
                errorLabel.setText("");
                ResultadoValidacion validacion = validador.get();
                if (!validacion.esValido()) {
                    errorLabel.setText(validacion.mensaje());
                    if (validacion.foco() != null) {
                        validacion.foco().requestFocus();
                    }
                    return;
                }

                enviando.set(true);
                rejilla.setDisable(true);
                btnGuardar.setDisable(true);
                btnCancelar.setDisable(true);
                filaProgreso.setVisible(true);
                if (alNotificarActividad != null) {
                    alNotificarActividad.accept(titulo + "…");
                }

                Task<R> tarea = new Task<>() {
                    @Override
                    protected R call() {
                        return operacionSegundoPlano.get();
                    }
                };
                tarea.setOnSucceeded(ev -> {
                    enviando.set(false);
                    completado.set(true);
                    if (alNotificarActividad != null) {
                        alNotificarActividad.accept(null);
                    }
                    R resultado = tarea.getValue();
                    dialogo.setResult(resultado);
                    dialogo.close();
                    alCompletar.accept(resultado);
                });
                tarea.setOnFailed(ev -> {
                    enviando.set(false);
                    rejilla.setDisable(false);
                    btnGuardar.setDisable(false);
                    btnCancelar.setDisable(false);
                    filaProgreso.setVisible(false);
                    if (alNotificarActividad != null) {
                        alNotificarActividad.accept(null);
                    }
                    Throwable causa = tarea.getException();
                    if (causa instanceof IllegalArgumentException
                            || causa instanceof IllegalStateException
                            || causa instanceof SecurityException
                            || causa instanceof PersistenciaException) {
                        errorLabel.setText(MensajesSica.clasificar(causa, titulo).textoCompleto());
                    } else {
                        System.getLogger(FormularioDialogo.class.getName()).log(
                                System.Logger.Level.ERROR, "Error inesperado en formulario", causa);
                        errorLabel.setText(MensajesSica.clasificar(causa, titulo).textoCompleto());
                    }
                });
                Thread hilo = new Thread(tarea, "sica-formulario");
                hilo.setDaemon(true);
                hilo.start();
            });

            btnCancelar.addEventFilter(ActionEvent.ACTION, evento -> {
                if (enviando.get()) {
                    evento.consume();
                    return;
                }
                if (modificado.get() && !confirmarDescarte(owner, configuracionVisual)) {
                    evento.consume();
                }
            });

            dialogo.setOnCloseRequest(evento -> {
                if (enviando.get()) {
                    evento.consume();
                    return;
                }
                if (!completado.get() && modificado.get()
                        && !confirmarDescarte(owner, configuracionVisual)) {
                    evento.consume();
                }
            });

            dialogo.setOnShown(event -> {
                modificado.set(false);
                if (primerFoco != null) {
                    primerFoco.requestFocus();
                }
            });

            dialogo.showAndWait();
        }

        private static boolean confirmarDescarte(
                Stage owner, PreferenciasAprendizaje.ConfiguracionVisual configuracionVisual) {
            Alert alerta = new Alert(
                    Alert.AlertType.CONFIRMATION,
                    "Tienes cambios sin guardar. ¿Deseas descartarlos y cerrar este formulario?",
                    ButtonType.OK,
                    ButtonType.CANCEL);
            alerta.initOwner(owner);
            TemaSica.aplicar(alerta.getDialogPane(), configuracionVisual);
            alerta.getDialogPane().getStyleClass().addAll("sica-dialog", "dialog-confirm");
            alerta.setTitle("Cambios sin guardar");
            alerta.setHeaderText("¿Descartar cambios sin guardar?");
            alerta.setGraphic(null);
            return alerta.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
        }
    }
}
