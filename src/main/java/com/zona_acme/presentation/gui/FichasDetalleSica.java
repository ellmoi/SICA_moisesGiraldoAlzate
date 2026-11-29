package com.zona_acme.presentation.gui;

import com.zona_acme.application.CredencialQrService;
import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Incidente;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.presentation.gui.PreferenciasAprendizaje.ConfiguracionVisual;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * Fábrica centralizada de fichas visuales estructuradas para todas las entidades de SICA.
 * Sustituye cuadros de texto planos (TextArea) por encabezados fotográficos, insignias
 * semánticas con icono + texto, cuadrículas de atributos, líneas de tiempo y vistas previas QR.
 */
final class FichasDetalleSica {
    private static final DateTimeFormatter FECHA_HORA =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private FichasDetalleSica() {}

    // =========================================================================
    // 1. FICHA DE USUARIO (sin contraseñas ni hashes)
    // =========================================================================

    static VBox fichaUsuario(
            Usuario usuario,
            Set<String> permisosRol,
            Runnable onAbrirFichaCompleta) {
        Node foto = AvataresSica.crearAvatarUsuario(usuario, 108);

        Label nombre = new Label(usuario.nombre());
        nombre.getStyleClass().add("entity-hero-title");
        nombre.setWrapText(true);

        Label idChip = crearChipConIcono(IconosSica.Tipo.USUARIO, "ID #" + usuario.id(), "status-neutral");
        Label rolChip = crearChipConIcono(IconosSica.Tipo.SEGURIDAD, usuario.rol().nombre(), "status-info");
        Label estadoChip = crearChipConIcono(
                usuario.estaActivo() ? IconosSica.Tipo.EXITO : IconosSica.Tipo.ERROR,
                usuario.estaActivo() ? "Activo" : "Inactivo",
                usuario.estaActivo() ? "status-success" : "status-neutral");

        FlowPane chips = new FlowPane(8, 6, idChip, rolChip, estadoChip);
        chips.setAlignment(Pos.CENTER_LEFT);

        HBox filaCorreo = crearMetaLinea(IconosSica.Tipo.CORREO, usuario.email());

        VBox identidad = new VBox(6, nombre, filaCorreo, chips);
        HBox.setHgrow(identidad, Priority.ALWAYS);

        HBox cabecera = new HBox(16, foto, identidad);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        if (onAbrirFichaCompleta != null) {
            Button btnFicha = new Button("Ver ficha completa");
            btnFicha.getStyleClass().add("quick-action-button");
            btnFicha.setGraphic(IconosSica.crear(IconosSica.Tipo.EXPEDIENTE, 15, "#2563EB"));
            btnFicha.setOnAction(e -> onAbrirFichaCompleta.run());
            cabecera.getChildren().add(btnFicha);
        }

        GridPane grid = crearGridMetadatos();
        agregarDato(grid, 0, 0, "Identificador interno", "USR-" + usuario.id());
        agregarDato(grid, 1, 0, "Correo institucional", usuario.email());
        agregarDato(grid, 0, 1, "Rol asignado", usuario.rol().nombre());
        agregarDato(grid, 1, 1, "Estado de cuenta",
                usuario.estaActivo() ? "Activa (habilitada para iniciar sesión)" : "Inactiva (acceso bloqueado)");

        VBox tarjeta = new VBox(12, cabecera, new Separator(), grid);
        tarjeta.getStyleClass().add("entity-detail-card");

        if (permisosRol != null && !permisosRol.isEmpty()) {
            Label lblPerm = new Label("Permisos efectivos del rol (" + permisosRol.size() + ")");
            lblPerm.getStyleClass().add("entity-kv-label");
            FlowPane tags = new FlowPane(6, 6);
            permisosRol.stream().sorted().limit(10).forEach(p -> {
                Label tag = new Label(p.replace('_', ' '));
                tag.getStyleClass().add("perm-tag");
                tags.getChildren().add(tag);
            });
            if (permisosRol.size() > 10) {
                Label mas = new Label("+" + (permisosRol.size() - 10) + " más");
                mas.getStyleClass().add("perm-tag");
                tags.getChildren().add(mas);
            }
            tarjeta.getChildren().addAll(new Separator(), lblPerm, tags);
        }
        return tarjeta;
    }

    static void mostrarDialogoFichaUsuario(
            Stage owner,
            Usuario usuario,
            Set<String> permisos,
            ConfiguracionVisual config) {
        Dialog<Void> dialogo = new Dialog<>();
        dialogo.setTitle("Ficha de usuario · " + usuario.nombre());
        dialogo.setHeaderText(null);
        dialogo.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialogo.initOwner(owner);
        TemaSica.aplicar(dialogo.getDialogPane(), config);
        dialogo.getDialogPane().getStyleClass().add("sica-dialog");

        Node foto = AvataresSica.crearAvatarUsuario(usuario, 132);
        Label nombre = new Label(usuario.nombre());
        nombre.getStyleClass().add("entity-hero-title");
        nombre.setWrapText(true);
        HBox correo = crearMetaLinea(IconosSica.Tipo.CORREO, usuario.email());
        FlowPane chips = new FlowPane(8, 6,
                crearChipConIcono(IconosSica.Tipo.USUARIO, "Usuario #" + usuario.id(), "status-neutral"),
                crearChipConIcono(IconosSica.Tipo.SEGURIDAD, usuario.rol().nombre(), "status-info"),
                crearChipConIcono(
                        usuario.estaActivo() ? IconosSica.Tipo.EXITO : IconosSica.Tipo.ERROR,
                        usuario.estaActivo() ? "Cuenta activa" : "Cuenta inactiva",
                        usuario.estaActivo() ? "status-success" : "status-neutral"));
        VBox info = new VBox(8, nombre, correo, chips);
        HBox.setHgrow(info, Priority.ALWAYS);
        HBox hero = new HBox(18, foto, info);
        hero.setAlignment(Pos.CENTER_LEFT);
        hero.getStyleClass().add("expediente-header");

        GridPane datos = crearGridMetadatos();
        agregarDato(datos, 0, 0, "Identificador interno", "USR-" + usuario.id());
        agregarDato(datos, 1, 0, "Correo institucional", usuario.email());
        agregarDato(datos, 0, 1, "Rol en el sistema", usuario.rol().nombre());
        agregarDato(datos, 1, 1, "Estado operativo",
                usuario.estaActivo() ? "Habilitado para autenticación BCrypt" : "Inactivo");
        agregarDato(datos, 0, 2, "Credenciales", "Protegidas con hash BCrypt (no visibles)");
        agregarDato(datos, 1, 2, "Fotografía de perfil", "Retrato sintético local de demostración");

        VBox cajaDatos = new VBox(8, crearSubtituloConIcono(IconosSica.Tipo.EXPEDIENTE, "Información de la cuenta"), datos);
        cajaDatos.getStyleClass().add("entity-detail-card");

        VBox cajaPermisos = new VBox(8, crearSubtituloConIcono(IconosSica.Tipo.LLAVE,
                "Permisos granulares asignados (" + (permisos == null ? 0 : permisos.size()) + ")"));
        cajaPermisos.getStyleClass().add("entity-detail-card");
        FlowPane tags = new FlowPane(6, 6);
        if (permisos != null && !permisos.isEmpty()) {
            permisos.stream().sorted().forEach(p -> {
                Label t = new Label(p.replace('_', ' '));
                t.getStyleClass().add("perm-tag");
                tags.getChildren().add(t);
            });
        } else {
            Label vacio = new Label("No hay permisos consultables para esta cuenta.");
            vacio.getStyleClass().add("panel-subtitle");
            tags.getChildren().add(vacio);
        }
        cajaPermisos.getChildren().add(tags);

        VBox cuerpo = new VBox(14, hero, cajaDatos, cajaPermisos);
        cuerpo.setPrefWidth(680);
        ScrollPane scroll = new ScrollPane(cuerpo);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(470);
        scroll.setStyle("-fx-background-color: transparent; -fx-background: transparent;");
        dialogo.getDialogPane().setContent(scroll);
        dialogo.showAndWait();
    }

    // =========================================================================
    // 2. FICHA DE PERSONA (TRABAJADOR / VISITANTE)
    // =========================================================================

    static VBox fichaPersona(
            Persona persona,
            Runnable onAbrirExpediente,
            Runnable onAbrirCarne) {
        Node foto = AvataresSica.crearAvatar(persona, 108);
        boolean activo = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;
        boolean trabajador = persona.tipoPersona() == Persona.TipoPersona.TRABAJADOR;

        Label nombre = new Label(persona.nombre());
        nombre.getStyleClass().add("entity-hero-title");
        nombre.setWrapText(true);

        HBox filaDoc = crearMetaLinea(IconosSica.Tipo.CARNE,
                "Documento: " + persona.documentoIdentidad()
                        + (persona.empresa() != null ? "  ·  " + persona.empresa().nombre() : "  ·  Sin empresa asociada"));

        FlowPane chips = new FlowPane(8, 6,
                crearChipConIcono(trabajador ? IconosSica.Tipo.PERSONA : IconosSica.Tipo.VISITANTE,
                        trabajador ? "Trabajador" : "Invitado",
                        trabajador ? "status-info" : "status-neutral"),
                crearChipConIcono(activo ? IconosSica.Tipo.EXITO : IconosSica.Tipo.ERROR,
                        activo ? "Acceso activo" : "Con prohibición de ingreso",
                        activo ? "status-success" : "status-danger"));
        chips.setAlignment(Pos.CENTER_LEFT);

        VBox identidad = new VBox(6, nombre, filaDoc, chips);
        HBox.setHgrow(identidad, Priority.ALWAYS);

        VBox botones = new VBox(8);
        botones.setAlignment(Pos.CENTER_RIGHT);
        if (onAbrirExpediente != null) {
            Button btnExp = new Button("Abrir expediente");
            btnExp.getStyleClass().add("login-submit");
            btnExp.setStyle("-fx-font-size: 12px; -fx-padding: 7 14;");
            btnExp.setGraphic(IconosSica.crear(IconosSica.Tipo.EXPEDIENTE, 14, "#FFFFFF"));
            btnExp.setOnAction(e -> onAbrirExpediente.run());
            botones.getChildren().add(btnExp);
        }
        if (onAbrirCarne != null) {
            Button btnCarne = new Button("Carné imprimible");
            btnCarne.getStyleClass().add("quick-action-button");
            btnCarne.setGraphic(IconosSica.crear(IconosSica.Tipo.CARNE, 14, "#2563EB"));
            btnCarne.setOnAction(e -> onAbrirCarne.run());
            botones.getChildren().add(btnCarne);
        }

        HBox cabecera = new HBox(16, foto, identidad, botones);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        GridPane grid = crearGridMetadatos();
        agregarDato(grid, 0, 0, "Identificador", "PER-" + persona.id());
        agregarDato(grid, 1, 0, "Documento de identidad", persona.documentoIdentidad());
        agregarDato(grid, 0, 1, "Empresa vinculada",
                persona.empresa() == null ? "Sin empresa vinculada" : persona.empresa().nombre());
        agregarDato(grid, 1, 1, "Fotografía de perfil",
                AvataresSica.esReferenciaLocalSegura(persona.urlFoto())
                        ? "Retrato corporativo sintético local"
                        : "Sin fotografía registrada");

        VBox tarjeta = new VBox(12, cabecera, new Separator(), grid);
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    // =========================================================================
    // 3. FICHA INDIVIDUAL DE VISITA CON LÍNEA DE TIEMPO Y QR
    // =========================================================================

    static VBox fichaVisita(
            Visita visita,
            CredencialQrService qrService,
            Runnable onAbrirExpediente,
            Runnable onVerPase) {
        Persona persona = visita.persona();
        Node foto = AvataresSica.crearAvatar(persona, 102);

        Label titulo = new Label(persona.nombre());
        titulo.getStyleClass().add("entity-hero-title");
        titulo.setWrapText(true);

        HBox sub = crearMetaLinea(IconosSica.Tipo.VISITANTE,
                "Visita #" + visita.id() + "  ·  Doc. " + persona.documentoIdentidad()
                        + (persona.empresa() != null ? "  ·  " + persona.empresa().nombre() : ""));

        String claseEstado = estiloEstadoVisita(visita.estado());
        IconosSica.Tipo iconoEstado = iconoEstadoVisita(visita.estado());
        FlowPane chips = new FlowPane(8, 6,
                crearChipConIcono(iconoEstado, visita.estado().nombreEnCatalogo(), claseEstado),
                crearChipConIcono(IconosSica.Tipo.RELOJ,
                        "Programada: " + formatear(visita.fechaVisitaProgramada()), "status-neutral"));
        if (visita.vehiculoPlaca() != null && !visita.vehiculoPlaca().isBlank()) {
            chips.getChildren().add(crearChipConIcono(
                    IconosSica.Tipo.VEHICULO, "Placa " + visita.vehiculoPlaca(), "status-neutral"));
        }

        VBox info = new VBox(6, titulo, sub, chips);
        HBox.setHgrow(info, Priority.ALWAYS);

        VBox acciones = new VBox(8);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        if (onAbrirExpediente != null) {
            Button btnExp = new Button("Ver expediente");
            btnExp.getStyleClass().add("quick-action-button");
            btnExp.setGraphic(IconosSica.crear(IconosSica.Tipo.EXPEDIENTE, 14, "#2563EB"));
            btnExp.setOnAction(e -> onAbrirExpediente.run());
            acciones.getChildren().add(btnExp);
        }
        if (onVerPase != null && visita.estado() == Visita.EstadoVisita.APROBADO) {
            Button btnPase = new Button("Pase y QR");
            btnPase.getStyleClass().add("login-submit");
            btnPase.setStyle("-fx-font-size: 12px; -fx-padding: 7 14;");
            btnPase.setGraphic(IconosSica.crear(IconosSica.Tipo.QR, 14, "#FFFFFF"));
            btnPase.setOnAction(e -> onVerPase.run());
            acciones.getChildren().add(btnPase);
        }

        HBox cabecera = new HBox(16, foto, info);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        if (visita.estado() == Visita.EstadoVisita.APROBADO && qrService != null) {
            CredencialQrService.CredencialQr cred = qrService.generarParaVisita(visita);
            Canvas qr = GeneradorQrSica.renderizarEnCanvas(cred.token(), 96);
            StackPane marcoQr = new StackPane(qr);
            marcoQr.getStyleClass().add("qr-frame");
            cabecera.getChildren().add(marcoQr);
        }
        if (!acciones.getChildren().isEmpty()) {
            cabecera.getChildren().add(acciones);
        }

        // Mini línea de tiempo real del recorrido de la visita
        HBox timeline = construirLineaTiempoVisita(visita);

        GridPane grid = crearGridMetadatos();
        agregarDato(grid, 0, 0, "Anfitrión responsable", nombreUsuario(visita.funcionarioAnfitrion()));
        agregarDato(grid, 1, 0, "Aprobado por", nombreUsuario(visita.visitaAprobadaPor()));
        agregarDato(grid, 0, 1, "Registro de entrada", formatear(visita.fechaEntrada()));
        agregarDato(grid, 1, 1, "Registro de salida", formatear(visita.fechaSalida()));

        VBox tarjeta = new VBox(12, cabecera, timeline, new Separator(), grid);
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    private static HBox construirLineaTiempoVisita(Visita visita) {
        boolean aprobada = visita.visitaAprobadaPor() != null
                || visita.estado() == Visita.EstadoVisita.APROBADO
                || visita.estado() == Visita.EstadoVisita.DENTRO
                || visita.estado() == Visita.EstadoVisita.FUERA
                || visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA;
        boolean rechazada = visita.estado() == Visita.EstadoVisita.RECHAZADO;
        boolean expirada = visita.estado() == Visita.EstadoVisita.EXPIRADO;
        boolean entro = visita.fechaEntrada() != null;
        boolean salio = visita.fechaSalida() != null;
        boolean cierreAuto = visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA;

        Node p1 = crearPasoMini("Programada", formatear(visita.fechaVisitaProgramada()), true, "mini-step-done");
        Node p2 = crearPasoMini(
                rechazada ? "Rechazada" : expirada ? "Expirada" : aprobada ? "Aprobada" : "Pendiente",
                rechazada ? "Sin ingreso" : expirada ? "Vencida" : aprobada ? nombreUsuario(visita.visitaAprobadaPor()) : "En espera",
                aprobada || rechazada || expirada,
                rechazada ? "mini-step-danger" : expirada ? "mini-step-warn" : aprobada ? "mini-step-done" : "mini-step-pending");
        Node p3 = crearPasoMini("Entrada", entro ? formatear(visita.fechaEntrada()) : "Sin ingreso",
                entro, entro ? "mini-step-done" : "mini-step-pending");
        Node p4 = crearPasoMini(
                cierreAuto ? "Cierre sistema" : "Salida",
                salio ? formatear(visita.fechaSalida()) : (entro ? "Dentro ahora" : "Pendiente"),
                salio,
                cierreAuto ? "mini-step-warn" : salio ? "mini-step-done" : "mini-step-pending");

        HBox.setHgrow(p1, Priority.ALWAYS);
        HBox.setHgrow(p2, Priority.ALWAYS);
        HBox.setHgrow(p3, Priority.ALWAYS);
        HBox.setHgrow(p4, Priority.ALWAYS);
        HBox fila = new HBox(10, p1, p2, p3, p4);
        fila.getStyleClass().add("mini-timeline");
        return fila;
    }

    private static VBox crearPasoMini(String titulo, String detalle, boolean activo, String clase) {
        Label t = new Label(titulo);
        t.getStyleClass().add("mini-step-title");
        Label d = new Label(detalle);
        d.getStyleClass().add("mini-step-detail");
        d.setWrapText(true);
        VBox box = new VBox(2, t, d);
        box.getStyleClass().addAll("mini-step", clase);
        if (!activo) {
            box.setOpacity(0.75);
        }
        return box;
    }

    // =========================================================================
    // 4. FICHA DE EMPRESA (emblema geométrico sin marcas reales)
    // =========================================================================

    static VBox fichaEmpresa(Empresa empresa, Long personasVinculadas) {
        Node emblema = IconosSica.crearEmblemaEmpresa(empresa.nombre(), 76);

        Label nombre = new Label(empresa.nombre());
        nombre.getStyleClass().add("entity-hero-title");
        nombre.setWrapText(true);

        FlowPane chips = new FlowPane(8, 6,
                crearChipConIcono(IconosSica.Tipo.EMPRESA, "Empresa #" + empresa.id(), "status-info"));
        if (personasVinculadas != null) {
            chips.getChildren().add(crearChipConIcono(
                    IconosSica.Tipo.PERSONA, personasVinculadas + " registros vinculados", "status-neutral"));
        }

        VBox info = new VBox(6, nombre, chips);
        HBox.setHgrow(info, Priority.ALWAYS);

        HBox cabecera = new HBox(16, emblema, info);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        GridPane grid = crearGridMetadatos();
        agregarDato(grid, 0, 0, "Identificador", "EMP-" + empresa.id());
        agregarDato(grid, 1, 0, "Contacto principal",
                empresa.contactoPrincipal() == null || empresa.contactoPrincipal().isBlank()
                        ? "Sin contacto registrado" : empresa.contactoPrincipal());

        VBox tarjeta = new VBox(12, cabecera, new Separator(), grid);
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    // =========================================================================
    // 5. FICHA DE INCIDENTE (sin inventar gravedad ni categorías)
    // =========================================================================

    static VBox fichaIncidente(Incidente incidente, Runnable onAbrirExpediente) {
        Persona persona = incidente.visita().persona();
        Node foto = AvataresSica.crearAvatar(persona, 96);

        Label titulo = new Label("Incidente #" + incidente.id() + " · " + persona.nombre());
        titulo.getStyleClass().add("entity-hero-title");
        titulo.setWrapText(true);

        FlowPane chips = new FlowPane(8, 6,
                crearChipConIcono(IconosSica.Tipo.INCIDENTE, "Reporte de seguridad", "status-danger"),
                crearChipConIcono(IconosSica.Tipo.RELOJ, formatear(incidente.fecha()), "status-neutral"),
                crearChipConIcono(IconosSica.Tipo.VISITANTE, "Visita #" + incidente.visita().id(), "status-info"));

        VBox info = new VBox(6, titulo, chips);
        HBox.setHgrow(info, Priority.ALWAYS);

        HBox cabecera = new HBox(16, foto, info);
        cabecera.setAlignment(Pos.CENTER_LEFT);
        if (onAbrirExpediente != null) {
            Button btnExp = new Button("Ver expediente");
            btnExp.getStyleClass().add("quick-action-button");
            btnExp.setGraphic(IconosSica.crear(IconosSica.Tipo.EXPEDIENTE, 14, "#2563EB"));
            btnExp.setOnAction(e -> onAbrirExpediente.run());
            cabecera.getChildren().add(btnExp);
        }

        GridPane grid = crearGridMetadatos();
        agregarDato(grid, 0, 0, "Reportado por", nombreUsuario(incidente.reportadoPor()));
        agregarDato(grid, 1, 0, "Persona relacionada", persona.nombre() + " (" + persona.documentoIdentidad() + ")");
        agregarDato(grid, 0, 1, "Empresa",
                persona.empresa() == null ? "Sin empresa" : persona.empresa().nombre());
        agregarDato(grid, 1, 1, "Estado de la visita", incidente.visita().estado().nombreEnCatalogo());

        Label lblDesc = new Label("Descripción registrada");
        lblDesc.getStyleClass().add("entity-kv-label");
        Label cuerpoDesc = new Label(incidente.descripcion());
        cuerpoDesc.setWrapText(true);
        cuerpoDesc.getStyleClass().add("incident-description-box");
        cuerpoDesc.setMaxWidth(Double.MAX_VALUE);

        VBox tarjeta = new VBox(12, cabecera, new Separator(), grid, lblDesc, cuerpoDesc);
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    // =========================================================================
    // 6. FICHA DE AUDITORÍA INMUTABLE
    // =========================================================================

    static VBox fichaAuditoria(BitacoraAuditoria evento) {
        Node icono = IconosSica.crearInsignia(IconosSica.Tipo.AUDITORIA, 52, "rgba(37, 99, 235, 0.14)", "#2563EB");

        Label titulo = new Label(evento.accionRealizada().replace('_', ' '));
        titulo.getStyleClass().add("entity-hero-title");
        titulo.setWrapText(true);

        FlowPane chips = new FlowPane(8, 6,
                crearChipConIcono(IconosSica.Tipo.AUDITORIA, "Evento #" + evento.id(), "status-info"),
                crearChipConIcono(IconosSica.Tipo.RELOJ, formatear(evento.fechaHora()), "status-neutral"));
        if (evento.tablaAfectada() != null && !evento.tablaAfectada().isBlank()) {
            chips.getChildren().add(crearChipConIcono(IconosSica.Tipo.SEGURIDAD,
                    evento.tablaAfectada() + (evento.registroIdAfectado() != null ? " #" + evento.registroIdAfectado() : ""),
                    "status-neutral"));
        }

        VBox info = new VBox(6, titulo, chips);
        HBox.setHgrow(info, Priority.ALWAYS);
        HBox cabecera = new HBox(14, icono, info);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        GridPane grid = crearGridMetadatos();
        agregarDato(grid, 0, 0, "Usuario responsable", nombreUsuario(evento.usuario()));
        agregarDato(grid, 1, 0, "Tabla / registro",
                (evento.tablaAfectada() == null ? "—" : evento.tablaAfectada())
                        + (evento.registroIdAfectado() != null ? " · ID " + evento.registroIdAfectado() : ""));

        VBox tarjeta = new VBox(10, cabecera, new Separator(), grid);
        if (evento.detalles() != null && !evento.detalles().isBlank()) {
            Label lblDet = new Label("Detalle de auditoría");
            lblDet.getStyleClass().add("entity-kv-label");
            Label det = new Label(evento.detalles());
            det.setWrapText(true);
            det.getStyleClass().add("incident-description-box");
            det.setMaxWidth(Double.MAX_VALUE);
            tarjeta.getChildren().addAll(lblDet, det);
        }
        tarjeta.getStyleClass().add("entity-detail-card");
        return tarjeta;
    }

    // =========================================================================
    // 7. RESPALDO VISUAL ESTRUCTURADO (reemplaza TextArea para textos clave-valor)
    // =========================================================================

    static VBox fichaTextoEstructurado(String tituloSeccion, String textoMultilinea) {
        VBox tarjeta = new VBox(8);
        tarjeta.getStyleClass().add("entity-detail-card");
        if (tituloSeccion != null && !tituloSeccion.isBlank()) {
            tarjeta.getChildren().add(crearSubtituloConIcono(IconosSica.Tipo.EXPEDIENTE, tituloSeccion));
        }
        if (textoMultilinea == null || textoMultilinea.isBlank()) {
            Label vacio = new Label("Sin información adicional.");
            vacio.getStyleClass().add("panel-subtitle");
            tarjeta.getChildren().add(vacio);
            return tarjeta;
        }
        String[] lineas = textoMultilinea.split("\\R");
        GridPane grid = crearGridMetadatos();
        int fila = 0;
        int col = 0;
        for (int i = 0; i < lineas.length; i++) {
            String l = lineas[i].trim();
            if (l.isEmpty()) {
                continue;
            }
            if (i == 0 && !l.contains(":")) {
                Label cab = new Label(l);
                cab.getStyleClass().add("section-title");
                cab.setWrapText(true);
                tarjeta.getChildren().add(cab);
                continue;
            }
            int sep = l.indexOf(':');
            if (sep > 0 && sep < 40) {
                String k = l.substring(0, sep).trim();
                String v = l.substring(sep + 1).trim();
                agregarDato(grid, col, fila, k, v.isEmpty() ? "—" : v);
                col++;
                if (col > 1) {
                    col = 0;
                    fila++;
                }
            } else {
                Label extra = new Label(l);
                extra.setWrapText(true);
                extra.getStyleClass().add("help-copy");
                tarjeta.getChildren().add(extra);
            }
        }
        if (!grid.getChildren().isEmpty()) {
            tarjeta.getChildren().add(grid);
        }
        return tarjeta;
    }

    // =========================================================================
    // AUXILIARES COMPARTIDOS
    // =========================================================================

    private static Label crearChipConIcono(IconosSica.Tipo icono, String texto, String estilo) {
        String color = switch (estilo) {
            case "status-success" -> "#15803D";
            case "status-danger" -> "#DC2626";
            case "status-warning" -> "#B45309";
            case "status-info" -> "#1D4ED8";
            default -> "#475569";
        };
        Label chip = new Label(texto, IconosSica.crear(icono, 13, color));
        chip.setGraphicTextGap(6);
        chip.getStyleClass().addAll("status-chip", estilo);
        chip.setMaxWidth(Region.USE_PREF_SIZE);
        return chip;
    }

    private static HBox crearMetaLinea(IconosSica.Tipo icono, String texto) {
        Label lbl = new Label(texto);
        lbl.getStyleClass().add("panel-subtitle");
        lbl.setWrapText(true);
        HBox box = new HBox(6, IconosSica.crear(icono, 14, "#64748B"), lbl);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static HBox crearSubtituloConIcono(IconosSica.Tipo icono, String texto) {
        Label lbl = new Label(texto);
        lbl.getStyleClass().add("section-title");
        HBox box = new HBox(8, IconosSica.crear(icono, 16, "#2563EB"), lbl);
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    private static GridPane crearGridMetadatos() {
        GridPane grid = new GridPane();
        grid.setHgap(18);
        grid.setVgap(10);
        grid.getStyleClass().add("entity-kv-grid");
        ColumnConstraints c1 = new ColumnConstraints();
        c1.setPercentWidth(50);
        ColumnConstraints c2 = new ColumnConstraints();
        c2.setPercentWidth(50);
        grid.getColumnConstraints().addAll(c1, c2);
        return grid;
    }

    private static void agregarDato(GridPane grid, int col, int fila, String clave, String valor) {
        Label k = new Label(clave);
        k.getStyleClass().add("entity-kv-label");
        Label v = new Label(valor == null || valor.isBlank() ? "—" : valor);
        v.getStyleClass().add("entity-kv-value");
        v.setWrapText(true);
        grid.add(new VBox(2, k, v), col, fila);
    }

    private static String estiloEstadoVisita(Visita.EstadoVisita estado) {
        return switch (estado) {
            case DENTRO -> "status-success";
            case APROBADO -> "status-info";
            case RECHAZADO -> "status-danger";
            case PENDIENTE_APROBACION, PENDIENTE_APROBACION_POR_OLVIDO,
                    EXPIRADO, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> "status-warning";
            case FUERA -> "status-neutral";
        };
    }

    private static IconosSica.Tipo iconoEstadoVisita(Visita.EstadoVisita estado) {
        return switch (estado) {
            case DENTRO -> IconosSica.Tipo.ENTRADA;
            case FUERA -> IconosSica.Tipo.SALIDA;
            case APROBADO -> IconosSica.Tipo.EXITO;
            case RECHAZADO -> IconosSica.Tipo.ERROR;
            case PENDIENTE_APROBACION, PENDIENTE_APROBACION_POR_OLVIDO -> IconosSica.Tipo.RELOJ;
            case EXPIRADO, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> IconosSica.Tipo.INCIDENTE;
        };
    }

    private static String nombreUsuario(UsuarioReferencia u) {
        return u == null ? "Sin asignar" : u.nombre();
    }

    private static String formatear(LocalDateTime fecha) {
        return fecha == null ? "Sin registro" : fecha.format(FECHA_HORA);
    }
}
