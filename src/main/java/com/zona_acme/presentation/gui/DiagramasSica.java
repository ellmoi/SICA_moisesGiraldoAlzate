package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.util.List;
import java.util.function.Consumer;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

/**
 * Diagramas funcionales basados exclusivamente en estados y métricas reales de SICA.
 * Nunca genera datos ficticios ni decorativos: cada nodo refleja conteos persistidos en MySQL
 * o la etapa vigente de una visita/proceso real.
 */
final class DiagramasSica {

    private DiagramasSica() {}

    /**
     * Diagrama horizontal del ciclo de vida de visitas usando los estados oficiales del dominio:
     * Pendiente (Solicitud / Olvido) -> Aprobado / Rechazado -> Dentro -> Fuera / Regularizada.
     */
    static VBox cicloDeVidaVisitas(List<Visita> visitas, String tituloSeccion, Consumer<String> alFiltrarEstado) {
        List<Visita> lista = visitas == null ? List.of() : visitas;
        long pendientes = lista.stream()
                .filter(v -> v.estado() == EstadoVisita.PENDIENTE_APROBACION
                        || v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                .count();
        long aprobadas = lista.stream().filter(v -> v.estado() == EstadoVisita.APROBADO).count();
        long dentro = lista.stream().filter(v -> v.estado() == EstadoVisita.DENTRO).count();
        long fuera = lista.stream().filter(v -> v.estado() == EstadoVisita.FUERA).count();
        long regularizadas = lista.stream()
                .filter(v -> v.estado() == EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA).count();
        long rechazadas = lista.stream().filter(v -> v.estado() == EstadoVisita.RECHAZADO).count();

        HBox flujo = new HBox(8);
        flujo.setAlignment(Pos.CENTER_LEFT);
        flujo.getChildren().addAll(
                etapaFlujo("1. Solicitudes", Long.toString(pendientes), "Pendiente / Olvido",
                        "diagram-stage-warning", pendientes > 0,
                        alFiltrarEstado == null ? null : () -> alFiltrarEstado.accept("Todas las pendientes")),
                flecha(),
                etapaFlujo("2. Autorizadas", Long.toString(aprobadas),
                        rechazadas > 0 ? rechazadas + " rechazadas" : "Listas para ingreso",
                        "diagram-stage-info", aprobadas > 0,
                        alFiltrarEstado == null ? null : () -> alFiltrarEstado.accept(EstadoVisita.APROBADO.nombreEnCatalogo())),
                flecha(),
                etapaFlujo("3. En complejo", Long.toString(dentro), "Ingreso abierto (Dentro)",
                        "diagram-stage-success", dentro > 0,
                        alFiltrarEstado == null ? null : () -> alFiltrarEstado.accept(EstadoVisita.DENTRO.nombreEnCatalogo())),
                flecha(),
                etapaFlujo("4. Finalizadas", Long.toString(fuera + regularizadas),
                        regularizadas > 0 ? fuera + " normales · " + regularizadas + " reg." : "Salidas registradas",
                        "diagram-stage-neutral", (fuera + regularizadas) > 0,
                        alFiltrarEstado == null ? null : () -> alFiltrarEstado.accept(EstadoVisita.FUERA.nombreEnCatalogo())));

        Label titulo = new Label(tituloSeccion == null ? "Ciclo de vida de visitas (estados reales)" : tituloSeccion);
        titulo.getStyleClass().add("section-title");
        Label sub = new Label("Distribución real desde MySQL por etapa operativa"
                + (alFiltrarEstado != null ? " · Haz clic en cualquier etapa para consultar." : "."));
        sub.getStyleClass().add("panel-subtitle");
        sub.setWrapText(true);

        VBox tarjeta = new VBox(10, new VBox(2, titulo, sub), flujo);
        tarjeta.getStyleClass().add("diagram-card");
        return tarjeta;
    }

    /**
     * Diagrama compacto de etapa actual para una sola visita (reutilizable en expedientes y fichas).
     */
    static VBox diagramaEstadoVisitaIndividual(Visita visita) {
        EstadoVisita estado = visita.estado();
        int fase = switch (estado) {
            case PENDIENTE_APROBACION, PENDIENTE_APROBACION_POR_OLVIDO -> 1;
            case APROBADO, RECHAZADO, EXPIRADO -> 2;
            case DENTRO -> 3;
            case FUERA, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> 4;
        };
        boolean rechazada = estado == EstadoVisita.RECHAZADO || estado == EstadoVisita.EXPIRADO;
        boolean regularizada = estado == EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA;

        HBox linea = new HBox(6);
        linea.setAlignment(Pos.CENTER_LEFT);
        linea.getChildren().addAll(
                chipEtapa("1. Solicitud", fase >= 1, fase == 1, false),
                flechaPequena(),
                chipEtapa(estado == EstadoVisita.EXPIRADO ? "2. Expirada"
                        : (estado == EstadoVisita.RECHAZADO ? "2. Rechazada" : "2. Aprobada"),
                        fase >= 2, fase == 2, rechazada),
                flechaPequena(),
                chipEtapa("3. En complejo", !rechazada && fase >= 3, fase == 3, false),
                flechaPequena(),
                chipEtapa(regularizada ? "4. Regularizada" : "4. Salida", !rechazada && fase >= 4, fase == 4, false));

        Label lbl = new Label("Estado actual en el ciclo de vida: " + estado.nombreEnCatalogo());
        lbl.getStyleClass().add("panel-subtitle");
        VBox box = new VBox(6, lbl, linea);
        box.getStyleClass().add("diagram-inline-box");
        return box;
    }

    /**
     * Diagrama proporcional de relación Edificios <-> Empresas / Personas / Ingresos abiertos.
     */
    static VBox relacionEdificiosEmpresas(
            List<MapaEdificiosView.EdificioResumen> edificios,
            String codigoSeleccionado,
            Consumer<String> onSeleccionar) {
        long maxPersonas = Math.max(1L, edificios.stream()
                .mapToLong(MapaEdificiosView.EdificioResumen::personasVinculadas).max().orElse(1L));

        VBox filas = new VBox(8);
        for (MapaEdificiosView.EdificioResumen ed : edificios) {
            boolean activo = ed.codigo().equals(codigoSeleccionado);
            double proporcion = Math.max(0.08, (double) ed.personasVinculadas() / maxPersonas);

            Label nombre = new Label(ed.nombre());
            nombre.getStyleClass().add("entity-kv-value");
            nombre.setMinWidth(82);

            Region barra = new Region();
            barra.getStyleClass().add(activo ? "diagram-bar-fill-active" : "diagram-bar-fill");
            barra.setPrefHeight(10);
            barra.setMaxHeight(10);
            barra.setMinWidth(18);
            barra.setPrefWidth(220 * proporcion);

            Region fondo = new Region();
            HBox.setHgrow(fondo, Priority.ALWAYS);
            HBox pista = new HBox(barra, fondo);
            pista.getStyleClass().add("diagram-bar-track");
            pista.setAlignment(Pos.CENTER_LEFT);
            HBox.setHgrow(pista, Priority.ALWAYS);

            Label cifras = new Label(ed.empresas().size() + " emp · "
                    + ed.personasVinculadas() + " pers · "
                    + ed.ocupacionRegistrada() + " dentro");
            cifras.getStyleClass().add("panel-subtitle");
            cifras.setMinWidth(Region.USE_PREF_SIZE);

            HBox fila = new HBox(10, nombre, pista, cifras);
            fila.setAlignment(Pos.CENTER_LEFT);
            fila.getStyleClass().add(activo ? "diagram-row-active" : "diagram-row");
            if (onSeleccionar != null) {
                fila.setOnMouseClicked(e -> onSeleccionar.accept(ed.codigo()));
            }
            filas.getChildren().add(fila);
        }

        Label titulo = new Label("Relación complejos ↔ empresas y actividad registrada");
        titulo.getStyleClass().add("section-title");
        Label nota = new Label("Haz clic en cualquier edificio para alternar su directorio y métricas.");
        nota.getStyleClass().add("panel-subtitle");

        VBox tarjeta = new VBox(8, new VBox(2, titulo, nota), filas);
        tarjeta.getStyleClass().add("diagram-card");
        return tarjeta;
    }

    /**
     * Diagrama de flujo del proceso de relevo de turno de vigilancia.
     */
    static VBox flujoRelevoTurno(int abiertas, int pendientes, int incidentes, int alertas) {
        FlowPane etapas = new FlowPane(8, 8);
        etapas.setAlignment(Pos.CENTER_LEFT);
        etapas.getChildren().addAll(
                etapaFlujo("1. Ingresos abiertos", Integer.toString(abiertas), "Corte verificado",
                        "diagram-stage-info", true, null),
                flecha(),
                etapaFlujo("2. Pendientes y alertas", Integer.toString(pendientes + alertas),
                        pendientes + " sol. · " + alertas + " alertas",
                        (pendientes + alertas) > 0 ? "diagram-stage-warning" : "diagram-stage-neutral", true, null),
                flecha(),
                etapaFlujo("3. Novedades", Integer.toString(incidentes), "Incidentes 48 h",
                        incidentes > 0 ? "diagram-stage-danger" : "diagram-stage-neutral", true, null),
                flecha(),
                etapaFlujo("4. Entrega", "Acta", "Impresión e inicio personal",
                        "diagram-stage-success", true, null));

        Label titulo = new Label("Secuencia operativa de relevo de turno");
        titulo.getStyleClass().add("section-title");
        VBox tarjeta = new VBox(8, titulo, etapas);
        tarjeta.getStyleClass().add("diagram-card");
        return tarjeta;
    }

    private static VBox etapaFlujo(
            String titulo,
            String valor,
            String detalle,
            String claseEstado,
            boolean activa,
            Runnable accion) {
        Label lblTit = new Label(titulo);
        lblTit.getStyleClass().add("diagram-stage-title");
        Label lblVal = new Label(valor);
        lblVal.getStyleClass().add("diagram-stage-value");
        Label lblDet = new Label(detalle);
        lblDet.getStyleClass().add("diagram-stage-detail");
        lblDet.setWrapText(true);

        VBox box = new VBox(3, lblTit, lblVal, lblDet);
        box.getStyleClass().addAll("diagram-stage", claseEstado);
        if (activa) {
            box.getStyleClass().add("diagram-stage-populated");
        }
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMinWidth(138);
        if (accion != null) {
            box.getStyleClass().add("diagram-stage-clickable");
            box.setOnMouseClicked(e -> accion.run());
        }
        return box;
    }

    private static Label chipEtapa(String texto, boolean alcanzada, boolean actual, boolean rechazada) {
        Label chip = new Label(texto);
        chip.getStyleClass().add("status-chip");
        if (rechazada) {
            chip.getStyleClass().add("status-danger");
        } else if (actual) {
            chip.getStyleClass().add("status-info");
        } else if (alcanzada) {
            chip.getStyleClass().add("status-success");
        } else {
            chip.getStyleClass().add("status-neutral");
        }
        return chip;
    }

    private static Node flecha() {
        Label f = new Label("→");
        f.getStyleClass().add("diagram-arrow");
        return f;
    }

    private static Node flechaPequena() {
        Label f = new Label("›");
        f.getStyleClass().add("diagram-arrow-small");
        return f;
    }
}
