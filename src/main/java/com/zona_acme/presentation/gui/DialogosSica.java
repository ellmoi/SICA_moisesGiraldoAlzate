package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.Modulo;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.Operacion;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.DensidadVisual;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.TamanoTexto;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.TemaVisual;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Supplier;
import javafx.event.ActionEvent;
import javafx.geometry.Bounds;
import javafx.geometry.Pos;
import javafx.geometry.Rectangle2D;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Centraliza las ventanas de confirmación, ayuda, preferencias y selección de fechas. */
final class DialogosSica {
    private DialogosSica() {}

    record RangoFechas(LocalDateTime desde, LocalDateTime hasta) {}

    record PasoTutorial(String titulo, String descripcion, Node objetivo) {}

    static void mostrarCentroComandos(
            Stage owner,
            Usuario actor,
            Map<Integer, String> opcionesMenu,
            Supplier<PreferenciasAprendizaje> proveedorPreferencias,
            ConfiguracionVisual configVisual,
            IntConsumer alNavegar,
            Runnable alCambiarFavoritos,
            Consumer<String> alError) {
        try {
            Dialog<Void> dialogo = crearDialogoBase(
                    owner, configVisual, "Centro de comandos y accesos rápidos",
                    "Busca operaciones autorizadas por nombre, módulo o palabra clave (Ctrl+Shift+K)");
            dialogo.setResizable(true);
            dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

            TextField busqueda = new TextField();
            busqueda.setPromptText("Ej. entrada, documento, aprobar, auditoría, empresa… (Enter abre el primero)");
            busqueda.setAccessibleText("Buscar operaciones por nombre, módulo o palabras relacionadas");

            VBox resultadosBusqueda = new VBox(8);
            resultadosBusqueda.getStyleClass().add("access-results");
            ScrollPane desplazamientoBusqueda = crearScroll(resultadosBusqueda);

            VBox panelBusqueda = new VBox(10, busqueda, desplazamientoBusqueda);
            VBox.setVgrow(desplazamientoBusqueda, Priority.ALWAYS);

            Tab busquedaTab = new Tab("Buscar", panelBusqueda);
            Tab favoritosTab = new Tab("Favoritos");
            Tab recientesTab = new Tab("Recientes");
            TabPane pestanas = new TabPane(busquedaTab, favoritosTab, recientesTab);
            pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            pestanas.getStyleClass().add("report-tabs");
            pestanas.setPrefSize(640, 420);

            List<Operacion> visibles = new ArrayList<>();

            Runnable actualizarBusqueda = () -> {
                resultadosBusqueda.getChildren().clear();
                visibles.clear();
                PreferenciasAprendizaje prefs = proveedorPreferencias.get();
                List<Integer> favs = prefs.favoritos(actor.id());
                List<Integer> recs = prefs.accesosRecientes(actor.id());
                List<Operacion> encontradas = CatalogoOperacionesSica.buscar(
                        opcionesMenu, busqueda.getText(), favs, recs);
                visibles.addAll(encontradas);
                if (encontradas.isEmpty()) {
                    if (busqueda.getText().isBlank()) {
                        resultadosBusqueda.getChildren().add(crearEstadoVacio(
                                "Tu cuenta no tiene operaciones disponibles."));
                    } else {
                        Button limpiar = new Button("Limpiar búsqueda");
                        limpiar.getStyleClass().add("quick-action-button");
                        limpiar.setOnAction(event -> {
                            busqueda.clear();
                            busqueda.requestFocus();
                        });
                        resultadosBusqueda.getChildren().add(new VBox(8, crearEstadoVacio(
                                "Ninguna operación coincide con la búsqueda actual."), limpiar));
                    }
                    return;
                }
                if (busqueda.getText().isBlank()) {
                    Label encabezado = new Label("Accesos frecuentes, favoritos y operaciones autorizadas");
                    encabezado.getStyleClass().add("panel-subtitle");
                    resultadosBusqueda.getChildren().add(encabezado);
                }
                for (Operacion op : encontradas) {
                    resultadosBusqueda.getChildren().add(crearFilaAcceso(
                            op, actor, proveedorPreferencias, dialogo, resultadosBusqueda,
                            false, alNavegar, alCambiarFavoritos, alError));
                }
            };

            Runnable actualizarFavoritos = () -> favoritosTab.setContent(crearListaAccesos(
                    proveedorPreferencias.get().favoritos(actor.id()), opcionesMenu, actor,
                    proveedorPreferencias, dialogo, true, alNavegar, alCambiarFavoritos, alError));

            Runnable actualizarRecientes = () -> recientesTab.setContent(crearListaAccesos(
                    proveedorPreferencias.get().accesosRecientes(actor.id()), opcionesMenu, actor,
                    proveedorPreferencias, dialogo, false, alNavegar, alCambiarFavoritos, alError));

            busqueda.textProperty().addListener((obs, ant, val) -> actualizarBusqueda.run());
            busqueda.setOnAction(event -> {
                if (!visibles.isEmpty()) {
                    int primera = visibles.getFirst().opcion();
                    dialogo.close();
                    alNavegar.accept(primera);
                }
            });
            favoritosTab.setOnSelectionChanged(event -> {
                if (favoritosTab.isSelected()) {
                    actualizarFavoritos.run();
                }
            });
            recientesTab.setOnSelectionChanged(event -> {
                if (recientesTab.isSelected()) {
                    actualizarRecientes.run();
                }
            });

            actualizarBusqueda.run();
            actualizarFavoritos.run();
            actualizarRecientes.run();

            dialogo.getDialogPane().setContent(pestanas);
            dialogo.setOnShown(event -> busqueda.requestFocus());
            dialogo.showAndWait();
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            alError.accept("No se pudieron cargar los accesos rápidos guardados en este equipo.");
        }
    }

    private static ScrollPane crearListaAccesos(
            List<Integer> opciones,
            Map<Integer, String> opcionesMenu,
            Usuario actor,
            Supplier<PreferenciasAprendizaje> proveedorPreferencias,
            Dialog<?> dialogo,
            boolean listaFavoritos,
            IntConsumer alNavegar,
            Runnable alCambiarFavoritos,
            Consumer<String> alError) {
        VBox lista = new VBox(8);
        lista.getStyleClass().add("access-results");
        List<Operacion> autorizadas = opciones.stream()
                .filter(opcionesMenu::containsKey)
                .map(op -> CatalogoOperacionesSica.construirOperacion(op, opcionesMenu.get(op)))
                .toList();
        if (autorizadas.isEmpty()) {
            lista.getChildren().add(crearEstadoVacio(listaFavoritos
                    ? "Todavía no tienes operaciones favoritas. Marca una estrella para fijarla aquí."
                    : "Las operaciones autorizadas que utilices aparecerán aquí."));
        } else {
            for (Operacion op : autorizadas) {
                lista.getChildren().add(crearFilaAcceso(
                        op, actor, proveedorPreferencias, dialogo, lista,
                        listaFavoritos, alNavegar, alCambiarFavoritos, alError));
            }
        }
        return crearScroll(lista);
    }

    private static HBox crearFilaAcceso(
            Operacion op,
            Usuario actor,
            Supplier<PreferenciasAprendizaje> proveedorPreferencias,
            Dialog<?> dialogo,
            VBox lista,
            boolean listaFavoritos,
            IntConsumer alNavegar,
            Runnable alCambiarFavoritos,
            Consumer<String> alError) {
        Label icono = new Label(op.tipo().icono);
        icono.getStyleClass().add("action-icon");
        Label nombreModulo = new Label(op.modulo().titulo);
        nombreModulo.getStyleClass().add("panel-subtitle");
        Button abrir = new Button(op.nombre(), icono);
        abrir.getStyleClass().addAll("module-link", "access-result-action");
        abrir.setAccessibleText(op.nombre() + ", módulo " + op.modulo().titulo);
        abrir.setTooltip(new Tooltip("Abrir " + op.nombre()));
        abrir.setWrapText(true);
        abrir.setMaxWidth(Double.MAX_VALUE);
        abrir.setOnAction(event -> {
            dialogo.close();
            alNavegar.accept(op.opcion());
        });
        VBox detalle = new VBox(4, nombreModulo, abrir);
        HBox.setHgrow(detalle, Priority.ALWAYS);

        Button favorito = new Button();
        favorito.getStyleClass().add("favorite-toggle");
        actualizarControlFavorito(favorito, actor, op, proveedorPreferencias);
        HBox fila = new HBox(10, detalle, favorito);
        fila.getStyleClass().add("access-result");
        fila.setAlignment(Pos.CENTER_LEFT);
        favorito.setOnAction(event -> {
            try {
                PreferenciasAprendizaje prefs = proveedorPreferencias.get();
                boolean quitar = prefs.esFavorito(actor.id(), op.opcion());
                if (quitar) {
                    prefs.quitarFavorito(actor.id(), op.opcion());
                } else {
                    prefs.agregarFavorito(actor.id(), op.opcion());
                }
                actualizarControlFavorito(favorito, actor, op, proveedorPreferencias);
                alCambiarFavoritos.run();
                if (listaFavoritos && quitar) {
                    lista.getChildren().remove(fila);
                    if (lista.getChildren().isEmpty()) {
                        lista.getChildren().add(crearEstadoVacio(
                                "Todavía no tienes operaciones favoritas."));
                    }
                }
            } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
                alError.accept("No se pudo actualizar la lista de favoritos.");
            }
        });
        return fila;
    }

    private static void actualizarControlFavorito(
            Button boton,
            Usuario actor,
            Operacion op,
            Supplier<PreferenciasAprendizaje> proveedorPreferencias) {
        boolean favorito = proveedorPreferencias.get().esFavorito(actor.id(), op.opcion());
        boton.setText(favorito ? "★" : "☆");
        boton.setAccessibleText(favorito
                ? "Quitar de favoritos: " + op.nombre()
                : "Agregar a favoritos: " + op.nombre());
        boton.setTooltip(new Tooltip(favorito ? "Quitar de favoritos" : "Agregar a favoritos"));
    }

    static void mostrarPreferenciasVisuales(
            Stage owner,
            Usuario actor,
            ConfiguracionVisual actual,
            Consumer<ConfiguracionVisual> alAplicarYGuardar,
            Runnable alRestaurar) {
        Dialog<Void> dialogo = crearDialogoBase(
                owner, actual, "Preferencias visuales",
                "Personaliza la apariencia para tu cuenta en este equipo");
        dialogo.setResizable(true);
        dialogo.getDialogPane().setMinWidth(480);

        ComboBox<String> tema = new ComboBox<>();
        tema.getItems().addAll("Claro institucional", "Oscuro institucional");
        tema.setValue(actual.tema() == TemaVisual.OSCURO
                ? "Oscuro institucional" : "Claro institucional");
        tema.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> densidad = new ComboBox<>();
        densidad.getItems().addAll("Cómoda", "Compacta");
        densidad.setValue(actual.densidad() == DensidadVisual.COMPACTA ? "Compacta" : "Cómoda");
        densidad.setMaxWidth(Double.MAX_VALUE);

        ComboBox<String> texto = new ComboBox<>();
        texto.getItems().addAll("Normal", "Grande");
        texto.setValue(actual.tamanoTexto() == TamanoTexto.GRANDE ? "Grande" : "Normal");
        texto.setMaxWidth(Double.MAX_VALUE);

        CheckBox animaciones = new CheckBox("Activar transiciones y resaltados suaves");
        animaciones.setSelected(actual.animacionesSuaves());

        Label nota = new Label(
                "Las preferencias se guardan localmente para " + actor.nombre()
                        + " sin modificar la base de datos ni los permisos de acceso.");
        nota.setWrapText(true);
        nota.getStyleClass().add("form-hint");

        GridPane rejilla = new GridPane();
        rejilla.setHgap(14);
        rejilla.setVgap(12);
        rejilla.getStyleClass().add("dialog-fields");
        rejilla.add(etiquetaFormulario("Tema", tema), 0, 0);
        rejilla.add(tema, 1, 0);
        rejilla.add(etiquetaFormulario("Densidad", densidad), 0, 1);
        rejilla.add(densidad, 1, 1);
        rejilla.add(etiquetaFormulario("Tamaño de texto", texto), 0, 2);
        rejilla.add(texto, 1, 2);
        rejilla.add(animaciones, 0, 3, 2, 1);
        rejilla.add(nota, 0, 4, 2, 1);
        GridPane.setHgrow(tema, Priority.ALWAYS);
        GridPane.setHgrow(densidad, Priority.ALWAYS);
        GridPane.setHgrow(texto, Priority.ALWAYS);

        var restaurando = new javafx.beans.property.SimpleBooleanProperty();
        Runnable aplicarEnVivo = () -> {
            if (restaurando.get()) {
                return;
            }
            ConfiguracionVisual nueva = new ConfiguracionVisual(
                    "Oscuro institucional".equals(tema.getValue()) ? TemaVisual.OSCURO : TemaVisual.CLARO,
                    "Compacta".equals(densidad.getValue()) ? DensidadVisual.COMPACTA : DensidadVisual.COMODA,
                    "Grande".equals(texto.getValue()) ? TamanoTexto.GRANDE : TamanoTexto.NORMAL,
                    animaciones.isSelected());
            TemaSica.aplicar(dialogo.getDialogPane(), nueva);
            alAplicarYGuardar.accept(nueva);
        };
        tema.valueProperty().addListener((obs, a, b) -> aplicarEnVivo.run());
        densidad.valueProperty().addListener((obs, a, b) -> aplicarEnVivo.run());
        texto.valueProperty().addListener((obs, a, b) -> aplicarEnVivo.run());
        animaciones.selectedProperty().addListener((obs, a, b) -> aplicarEnVivo.run());

        ButtonType restaurar = new ButtonType("Restaurar predeterminados", ButtonBar.ButtonData.LEFT);
        dialogo.getDialogPane().getButtonTypes().addAll(restaurar, ButtonType.CLOSE);
        dialogo.getDialogPane().setContent(rejilla);

        Button btnRestaurar = (Button) dialogo.getDialogPane().lookupButton(restaurar);
        btnRestaurar.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            alRestaurar.run();
            restaurando.set(true);
            try {
                tema.setValue("Claro institucional");
                densidad.setValue("Cómoda");
                texto.setValue("Normal");
                animaciones.setSelected(true);
                TemaSica.aplicar(dialogo.getDialogPane(), ConfiguracionVisual.POR_DEFECTO);
            } finally {
                restaurando.set(false);
            }
        });

        dialogo.setOnShown(event -> tema.requestFocus());
        dialogo.showAndWait();
    }

    static void mostrarCentroAyuda(
            Stage owner,
            Usuario actor,
            Set<String> permisos,
            Map<Integer, String> opcionesMenu,
            ConfiguracionVisual configVisual,
            Runnable alIniciarTutorial) {
        Dialog<ButtonType> dialogo = crearDialogoBase(
                owner, configVisual, "Centro de ayuda",
                "Guía operativa adaptada a tus permisos (" + actor.rol().nombre() + ")");
        dialogo.setResizable(true);

        TabPane pestanas = new TabPane(
                new Tab("Primeros pasos", crearPanelAyudaScroll(
                        "Cómo orientarte en SICA",
                        "• Panel de control (Inicio): muestra únicamente los indicadores, accesos rápidos y "
                                + "pendientes que tu cuenta tiene permiso para consultar.\n\n"
                                + "• Navegación superior: al abrir un módulo aparece la barra superior de módulos y "
                                + "la ruta de navegación con el botón «Volver».\n\n"
                                + "• Centro de comandos (Ctrl+Shift+K): busca operaciones autorizadas por nombre, "
                                + "módulo o palabra clave, y fija tus favoritos con la estrella.\n\n"
                                + "• Preferencias visuales: ajusta tema claro u oscuro, densidad y tamaño de texto "
                                + "desde el botón Preferencias en la cabecera.\n\n"
                                + "• Barra de estado inferior: muestra si MySQL está conectado, la hora de última "
                                + "actualización y si hay consultas en curso.")),
                new Tab("Mis funciones", crearPanelAyudaScroll(
                        "Operaciones disponibles para tu cuenta",
                        resumenModulosAutorizados(opcionesMenu))),
                new Tab("Procedimientos", crearPanelAyudaScroll(
                        "Procedimientos habituales autorizados",
                        procedimientosAutorizados(opcionesMenu))),
                new Tab("Identificación y QR", crearPanelAyudaScroll(
                        "Centro unificado de identificación, carnés, QR y privacidad biométrica",
                        "IDENTIFICACIÓN vs. AUTORIZACIÓN\n"
                                + "• Identificar a una persona (por rostro 1:1, carné, código QR o documento) "
                                + "NUNCA concede ingreso automáticamente.\n"
                                + "• Antes de registrar cualquier entrada, SICA vuelve a validar en MySQL el estado "
                                + "de acceso (Activo vs. Ingreso prohibido), la visita aprobada vigente, la presencia "
                                + "actual y los permisos del operador responsable.\n\n"
                                + "CUATRO MÉTODOS EN EL CENTRO DE IDENTIFICACIÓN\n"
                                + "• Búsqueda por documento: alternativa manual permanente.\n"
                                + "• Escaneo de carné empresarial: admite lectores de barras/QR tipo teclado "
                                + "(envían Enter al finalizar) o ingreso manual del código SICACARNE:V1:<documento>. "
                                + "Desde Personas puedes visualizar el carné digital.\n"
                                + "• Escaneo de código QR de visita (Escenario A): los visitantes con visita Aprobada "
                                + "reciben un QR opaco firmado (HMAC-SHA256) sin datos personales sensibles. SICA "
                                + "detecta manipulación, expiración, rechazo o reutilización indebida.\n"
                                + "• Verificación facial asistida (1:1): requiere consentimiento explícito del titular "
                                + "(datos sensibles, Ley 1581 de 2012), no usa biometría masiva, no almacena imágenes "
                                + "y señala con transparencia si no existe cámara nativa o motor biométrico autorizado.\n\n"
                                + "ERRORES FRECUENTES\n"
                                + "• «Código QR inválido o manipulado»: la firma HMAC no coincide; solicita generar un QR nuevo "
                                + "o verifica manualmente por documento.\n"
                                + "• «Credencial QR ya utilizada o cerrada»: la visita ya pasó a Dentro, Fuera o Rechazado.\n"
                                + "• «Acceso denegado (prohibición de ingreso)»: bloquea el registro sin importar la credencial.")),
                new Tab("Estados y avisos", crearPanelAyudaScroll(
                        "Significado de estados y tipos de notificaciones",
                        "ESTADOS DE VISITA Y PERSONA\n"
                                + "• Pendiente de Aprobacion: espera decisión del funcionario anfitrión asignado.\n"
                                + "• Pendiente de Aprobacion por Olvido: pase temporal por olvido de carné; solo "
                                + "puede aprobarse el mismo día de la solicitud.\n"
                                + "• Aprobado: autorizada por el anfitrión, pendiente de verificación en portería.\n"
                                + "• Dentro: ingreso activo en el complejo.\n"
                                + "• Fuera: visita finalizada con salida registrada.\n"
                                + "• Cerrada por Sistema (Salida Olvidada): cierre automático al registrar un nuevo "
                                + "ingreso cuando quedó una visita previa abierta.\n"
                                + "• Rechazado / Expirado: no habilitan el ingreso.\n"
                                + "• Con Prohibicion de Ingreso: bloquea aprobaciones y entradas de esa persona.\n\n"
                                + "TIPOS DE NOTIFICACIONES\n"
                                + "• Educativa: consejos de primer uso; aparecen una sola vez por módulo.\n"
                                + "• Informativa: confirma acciones guardadas y desaparece suavemente.\n"
                                + "• Operativa: eventos reales autorizados (nuevas solicitudes o decisiones); "
                                + "quedan disponibles en el menú «Avisos» de la cabecera.\n"
                                + "• Crítica: fallos de conexión o sincronización; permanecen visibles hasta atenderse.\n\n"
                                + "La lectura de avisos nunca modifica el estado real de una visita ni sustituye "
                                + "la bitácora de auditoría inmutable.")),
                new Tab("Atajos y FAQ", crearPanelAyudaScroll(
                        "Atajos de teclado y preguntas frecuentes",
                        "ATAJOS DE TECLADO\n"
                                + "• Ctrl + K: abrir el buscador universal de funcionalidades.\n"
                                + "• F11: alternar modo pantalla completa.\n"
                                + "• Enter: confirmar búsqueda o enviar el formulario activo.\n"
                                + "• Escape: cerrar diálogos o cancelar (con confirmación si hay cambios sin guardar).\n"
                                + "• Tab / Shift + Tab: recorrer controles con foco visible.\n\n"
                                + "PREGUNTAS FRECUENTES\n"
                                + "• ¿Por qué no veo un módulo o botón?\n"
                                + "  SICA aplica control de acceso basado en permisos (RBAC) almacenados en MySQL. "
                                + "Solo aparecen las operaciones autorizadas para tu rol vigente.\n\n"
                                + "• ¿Cómo solicita ingreso un visitante?\n"
                                + "  Los visitantes no crean cuentas ni solicitan visitas directamente en SICA; "
                                + "presentan su documento en portería para que el guarda registre la solicitud.\n\n"
                                + "• ¿Qué hago si aparece un error de conexión a MySQL?\n"
                                + "  Verifica que el servicio MySQL esté activo y usa «Reintentar». SICA nunca "
                                + "permite omitir validaciones ni confirma operaciones no guardadas.")));
        pestanas.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        pestanas.getStyleClass().add("report-tabs");
        pestanas.setPrefSize(660, 390);

        ButtonType iniciar = new ButtonType("Repetir tutorial", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(iniciar, ButtonType.CLOSE);
        dialogo.getDialogPane().setContent(pestanas);
        dialogo.setResultConverter(tipo -> tipo);
        dialogo.showAndWait()
                .filter(iniciar::equals)
                .ifPresent(tipo -> alIniciarTutorial.run());
    }

    static void mostrarTutorial(
            Stage owner,
            Usuario actor,
            Supplier<PreferenciasAprendizaje> proveedorPreferencias,
            ConfiguracionVisual configVisual,
            List<PasoTutorial> pasos,
            HBox barraModulos,
            Consumer<String> alError) {
        if (pasos.isEmpty()) {
            return;
        }
        try {
            proveedorPreferencias.get().iniciarTutorial(actor.id());
        } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
            alError.accept("No se pudo guardar el estado del tutorial en este equipo.");
            return;
        }

        boolean modulosVisiblesAntes = barraModulos.isVisible();
        barraModulos.setVisible(true);

        Dialog<Void> dialogo = crearDialogoBase(owner, configVisual, "Guía interactiva de SICA", null);
        dialogo.setResizable(true);
        dialogo.getDialogPane().getStyleClass().add("learning-dialog");
        dialogo.getDialogPane().getButtonTypes().add(
                new ButtonType("Cerrar", ButtonBar.ButtonData.CANCEL_CLOSE));

        Label categoria = new Label("RECORRIDO GUIADO · FLECHAS ←/→ O ENTER");
        categoria.getStyleClass().add("learning-eyebrow");
        Label contador = new Label();
        contador.getStyleClass().add("learning-counter");
        HBox lineaSuperior = new HBox(categoria, new Region(), contador);
        HBox.setHgrow(lineaSuperior.getChildren().get(1), Priority.ALWAYS);
        lineaSuperior.setAlignment(Pos.CENTER_LEFT);

        Label titulo = new Label();
        titulo.getStyleClass().add("learning-title");
        titulo.setWrapText(true);
        Label descripcion = new Label();
        descripcion.getStyleClass().add("learning-copy");
        descripcion.setWrapText(true);
        ProgressBar progreso = new ProgressBar();
        progreso.setMaxWidth(Double.MAX_VALUE);
        progreso.setAccessibleText("Progreso del tutorial");

        Button anterior = new Button("← Atrás");
        anterior.getStyleClass().add("quick-action-button");
        Button omitir = new Button("Omitir tutorial");
        omitir.getStyleClass().add("button-quiet-light");
        Button siguiente = new Button();
        siguiente.getStyleClass().add("login-submit");
        HBox acciones = new HBox(8, anterior, new Region(), omitir, siguiente);
        HBox.setHgrow(acciones.getChildren().get(1), Priority.ALWAYS);
        acciones.setAlignment(Pos.CENTER_RIGHT);

        VBox contenidoTutorial = new VBox(13, lineaSuperior, titulo, descripcion, progreso, acciones);
        contenidoTutorial.getStyleClass().add("learning-card");
        dialogo.getDialogPane().setContent(contenidoTutorial);

        int[] pasoActual = {0};
        Node[] objetivoActual = {null};
        Runnable actualizarPaso = () -> {
            if (objetivoActual[0] != null) {
                objetivoActual[0].getStyleClass().remove("tutorial-highlight");
            }
            PasoTutorial paso = pasos.get(pasoActual[0]);
            objetivoActual[0] = paso.objetivo();
            if (objetivoActual[0] != null
                    && !objetivoActual[0].getStyleClass().contains("tutorial-highlight")) {
                objetivoActual[0].getStyleClass().add("tutorial-highlight");
            }
            titulo.setText(paso.titulo());
            descripcion.setText(paso.descripcion());
            contador.setText((pasoActual[0] + 1) + " de " + pasos.size());
            progreso.setProgress((pasoActual[0] + 1.0) / pasos.size());
            anterior.setDisable(pasoActual[0] == 0);
            siguiente.setText(pasoActual[0] == pasos.size() - 1 ? "Finalizar" : "Siguiente →");
            posicionarCercaDeObjetivo(dialogo, owner, objetivoActual[0]);
        };

        Runnable irAnterior = () -> {
            if (pasoActual[0] > 0) {
                pasoActual[0]--;
                actualizarPaso.run();
            }
        };
        Runnable irSiguiente = () -> {
            if (pasoActual[0] < pasos.size() - 1) {
                pasoActual[0]++;
                actualizarPaso.run();
                return;
            }
            try {
                proveedorPreferencias.get().completarTutorial(actor.id());
                dialogo.close();
            } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
                alError.accept("No se pudo guardar que el tutorial fue completado.");
            }
        };

        anterior.setOnAction(event -> irAnterior.run());
        siguiente.setDefaultButton(true);
        siguiente.setOnAction(event -> irSiguiente.run());
        omitir.setOnAction(event -> {
            try {
                proveedorPreferencias.get().omitirTutorial(actor.id());
                dialogo.close();
            } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
                alError.accept("No se pudo guardar que el tutorial fue omitido.");
            }
        });

        dialogo.getDialogPane().addEventFilter(KeyEvent.KEY_PRESSED, event -> {
            if (event.getCode() == KeyCode.RIGHT) {
                irSiguiente.run();
                event.consume();
            } else if (event.getCode() == KeyCode.LEFT) {
                irAnterior.run();
                event.consume();
            }
        });

        dialogo.setOnCloseRequest(event -> {
            try {
                if (proveedorPreferencias.get().estadoTutorial(actor.id())
                        == PreferenciasAprendizaje.EstadoTutorial.EN_PROGRESO) {
                    proveedorPreferencias.get().omitirTutorial(actor.id());
                }
            } catch (IllegalArgumentException | IllegalStateException | SecurityException exception) {
                System.getLogger(DialogosSica.class.getName()).log(
                        System.Logger.Level.ERROR, "No se pudo guardar el cierre del tutorial", exception);
            }
        });
        dialogo.setOnHidden(event -> {
            if (objetivoActual[0] != null) {
                objetivoActual[0].getStyleClass().remove("tutorial-highlight");
            }
            barraModulos.setVisible(modulosVisiblesAntes);
        });
        dialogo.setOnShown(event -> {
            actualizarPaso.run();
            siguiente.requestFocus();
        });
        actualizarPaso.run();
        dialogo.showAndWait();
    }

    private static void posicionarCercaDeObjetivo(Dialog<?> dialogo, Stage owner, Node objetivo) {
        Window ventana = dialogo.getDialogPane().getScene() == null
                ? null : dialogo.getDialogPane().getScene().getWindow();
        if (ventana == null || !ventana.isShowing() || objetivo == null || objetivo.getScene() == null) {
            return;
        }
        Bounds limites = objetivo.localToScreen(objetivo.getBoundsInLocal());
        if (limites == null) {
            return;
        }
        Rectangle2D pantalla = Screen.getScreensForRectangle(limites.getMinX(), limites.getMinY(),
                        limites.getWidth(), limites.getHeight()).stream()
                .findFirst().orElseGet(Screen::getPrimary).getVisualBounds();
        double anchoDialogo = ventana.getWidth();
        double altoDialogo = ventana.getHeight();
        double x = ajustarCoordenada(limites.getMinX(), pantalla.getMinX(), pantalla.getMaxX(), anchoDialogo);
        double yDebajo = limites.getMaxY() + 14;
        double yArriba = limites.getMinY() - altoDialogo - 14;
        double y;
        if (yDebajo + altoDialogo <= pantalla.getMaxY() - 12) {
            y = yDebajo;
        } else if (yArriba >= pantalla.getMinY() + 12) {
            y = yArriba;
        } else {
            y = owner.getY() + Math.max(80, (owner.getHeight() - altoDialogo) / 2);
        }
        ventana.setX(x);
        ventana.setY(ajustarCoordenada(y, pantalla.getMinY(), pantalla.getMaxY(), altoDialogo));
    }

    static double ajustarCoordenada(double deseada, double inicio, double fin, double tamano) {
        return Math.clamp(deseada, inicio, Math.max(inicio, fin - tamano));
    }

    static RangoFechas pedirRangoFechas(
            Stage owner, ConfiguracionVisual configVisual, String titulo) {
        Dialog<RangoFechas> dialogo = crearDialogoBase(owner, configVisual, titulo, titulo);
        dialogo.getDialogPane().setMinWidth(520);

        LocalDate hoy = LocalDate.now();
        ComponentesSica.SelectorFechaHora desde = new ComponentesSica.SelectorFechaHora(
                LocalDateTime.of(hoy.minusDays(7), LocalTime.of(0, 0)), "Fecha inicial");
        ComponentesSica.SelectorFechaHora hasta = new ComponentesSica.SelectorFechaHora(
                LocalDateTime.of(hoy.plusDays(1), LocalTime.of(23, 59)), "Fecha final");

        FlowPane atajos = new FlowPane(8, 8);
        atajos.getChildren().addAll(
                crearChipRango("Hoy", () -> {
                    desde.establecer(LocalDateTime.of(hoy, LocalTime.of(0, 0)));
                    hasta.establecer(LocalDateTime.of(hoy, LocalTime.of(23, 59)));
                }),
                crearChipRango("Últimos 7 días", () -> {
                    desde.establecer(LocalDateTime.of(hoy.minusDays(7), LocalTime.of(0, 0)));
                    hasta.establecer(LocalDateTime.of(hoy.plusDays(1), LocalTime.of(23, 59)));
                }),
                crearChipRango("Últimos 30 días", () -> {
                    desde.establecer(LocalDateTime.of(hoy.minusDays(30), LocalTime.of(0, 0)));
                    hasta.establecer(LocalDateTime.of(hoy.plusDays(1), LocalTime.of(23, 59)));
                }),
                crearChipRango("Últimas 8 semanas", () -> {
                    desde.establecer(LocalDateTime.of(hoy.minusDays(56), LocalTime.of(0, 0)));
                    hasta.establecer(LocalDateTime.of(hoy.plusDays(7), LocalTime.of(23, 59)));
                }));

        Label ayuda = new Label("Selecciona el periodo del reporte o utiliza un rango rápido:");
        ayuda.getStyleClass().add("report-range-help");

        Label error = new Label();
        error.getStyleClass().add("form-error-banner");
        error.setWrapText(true);
        error.visibleProperty().bind(error.textProperty().isNotEmpty());
        error.managedProperty().bind(error.visibleProperty());

        GridPane rejilla = new GridPane();
        rejilla.setHgap(12);
        rejilla.setVgap(10);
        rejilla.add(etiquetaFormulario("Desde *", desde.campoFecha()), 0, 0);
        rejilla.add(desde, 1, 0);
        rejilla.add(etiquetaFormulario("Hasta *", hasta.campoFecha()), 0, 1);
        rejilla.add(hasta, 1, 1);

        VBox campos = new VBox(10, ayuda, atajos, rejilla, error);
        campos.getStyleClass().add("report-range-fields");
        dialogo.getDialogPane().setContent(campos);

        ButtonType generar = new ButtonType("Generar reporte", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(generar, ButtonType.CANCEL);
        dialogo.getDialogPane().lookupButton(generar).addEventFilter(ActionEvent.ACTION, evento -> {
            LocalDateTime inicio = desde.valor();
            LocalDateTime fin = hasta.valor();
            if (inicio == null || fin == null) {
                error.setText("Selecciona ambas fechas para generar el reporte.");
                (inicio == null ? desde : hasta).campoFecha().requestFocus();
                evento.consume();
                return;
            }
            if (fin.isBefore(inicio)) {
                error.setText("La fecha final debe ser igual o posterior a la inicial.");
                hasta.campoFecha().requestFocus();
                evento.consume();
            }
        });
        dialogo.setResultConverter(boton -> boton == generar
                ? new RangoFechas(desde.valor(), hasta.valor()) : null);
        dialogo.setOnShown(event -> desde.campoFecha().requestFocus());
        return dialogo.showAndWait().orElse(null);
    }

    private static Button crearChipRango(String etiqueta, Runnable accion) {
        Button chip = new Button(etiqueta);
        chip.getStyleClass().add("preset-chip");
        chip.setOnAction(event -> accion.run());
        return chip;
    }

    private static <T> Dialog<T> crearDialogoBase(
            Stage owner, ConfiguracionVisual configVisual, String titulo, String header) {
        Dialog<T> dialogo = new Dialog<>();
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), configVisual);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");
        dialogo.getDialogPane().setMinWidth(420);
        dialogo.setTitle(titulo);
        dialogo.setHeaderText(header);
        return dialogo;
    }

    private static Label etiquetaFormulario(String texto, Node destino) {
        Label lbl = new Label(texto);
        lbl.getStyleClass().add("form-label");
        lbl.setLabelFor(destino);
        return lbl;
    }

    private static ScrollPane crearPanelAyudaScroll(String titulo, String contenido) {
        Label encabezado = new Label(titulo);
        encabezado.getStyleClass().add("section-title");
        Label texto = new Label(contenido);
        texto.setWrapText(true);
        texto.getStyleClass().add("help-copy");
        VBox panel = new VBox(12, encabezado, texto);
        panel.getStyleClass().add("help-panel");
        return crearScroll(panel);
    }

    private static ScrollPane crearScroll(Node contenido) {
        ScrollPane scroll = new ScrollPane(contenido);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.getStyleClass().add("home-scroll");
        return scroll;
    }

    private static Label crearEstadoVacio(String texto) {
        Label etiqueta = new Label(texto);
        etiqueta.setWrapText(true);
        etiqueta.getStyleClass().add("empty-state");
        return etiqueta;
    }

    private static String resumenModulosAutorizados(Map<Integer, String> opcionesMenu) {
        StringBuilder resumen = new StringBuilder();
        for (Modulo modulo : Modulo.values()) {
            List<String> acciones = opcionesMenu.entrySet().stream()
                    .filter(entrada -> Modulo.deOpcion(entrada.getKey()) == modulo)
                    .map(Map.Entry::getValue)
                    .toList();
            if (!acciones.isEmpty()) {
                resumen.append(modulo.titulo)
                        .append(":\n  • ")
                        .append(String.join("\n  • ", acciones))
                        .append("\n\n");
            }
        }
        return resumen.isEmpty()
                ? "Tu cuenta no tiene módulos operativos disponibles."
                : resumen.toString().stripTrailing();
    }

    private static String procedimientosAutorizados(Map<Integer, String> opcionesMenu) {
        List<String> guias = new ArrayList<>();
        if (opcionesMenu.containsKey(3)) {
            guias.add("Prerregistrar un invitado:\n"
                    + "  Abre Control de acceso → Prerregistrar invitado, completa los datos del visitante, "
                    + "elige la fecha y hora programada y guarda. La visita queda en estado Aprobado.");
        }
        if (opcionesMenu.containsKey(4) || opcionesMenu.containsKey(5)) {
            guias.add("Aprobar o rechazar solicitudes asignadas:\n"
                    + "  Abre Solicitudes pendientes, selecciona una fila para revisar los detalles y utiliza "
                    + "«Aprobar selección» o «Rechazar selección» tras confirmar.");
        }
        if (opcionesMenu.containsKey(7)) {
            guias.add("Verificar y registrar una entrada en portería:\n"
                    + "  Escribe el documento en «Verificar acceso por documento» o abre Registrar entrada. "
                    + "Comprueba el estado de acceso, la foto y la visita aprobada antes de confirmar el ingreso.");
        }
        if (opcionesMenu.containsKey(8)) {
            guias.add("Registrar una salida:\n"
                    + "  Desde Visitas (seleccionando una visita Dentro) o desde Registrar salida, elige la "
                    + "visita activa y confirma la salida.");
        }
        if (opcionesMenu.containsKey(9)) {
            guias.add("Pase temporal por olvido de carné:\n"
                    + "  Selecciona al trabajador activo y al funcionario anfitrión. La solicitud queda pendiente "
                    + "y solo puede aprobarse el mismo día.");
        }
        if (opcionesMenu.containsKey(10)) {
            guias.add("Invitado no anunciado en portería:\n"
                    + "  Registra los datos del visitante y asigna al funcionario anfitrión; SICA te avisará "
                    + "cuando el anfitrión tome una decisión.");
        }
        if (opcionesMenu.containsKey(11)) {
            guias.add("Reportar un incidente de seguridad:\n"
                    + "  Selecciona la visita relacionada, describe lo ocurrido y guarda; el evento queda "
                    + "registrado en la bitácora de auditoría.");
        }
        if (opcionesMenu.containsKey(13) || opcionesMenu.containsKey(14)) {
            guias.add("Generar reportes operativos o de auditoría:\n"
                    + "  Elige el rango de fechas con los selectores o accesos rápidos (Hoy, 7 días, 8 semanas). "
                    + "El reporte operativo muestra resumen gráfico y tablas detalladas.");
        }
        if (opcionesMenu.containsKey(15) || opcionesMenu.containsKey(19) || opcionesMenu.containsKey(23)) {
            guias.add("Administración de empresas, usuarios y personas:\n"
                    + "  Usa las consultas para filtrar y ordenar registros; selecciona una fila para editar, "
                    + "cambiar estado de acceso o eliminar según tus permisos.");
        }
        return guias.isEmpty()
                ? "No hay procedimientos operativos habilitados para tu cuenta."
                : String.join("\n\n", guias);
    }
}
