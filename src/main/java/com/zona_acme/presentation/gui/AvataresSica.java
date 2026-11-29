package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import java.net.URL;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * Cargador seguro y optimizado de fotografías sintéticas corporativas locales.
 * Valida estrictamente referencias locales empaquetadas (lista blanca), utiliza
 * miniaturas de 80x80 para tablas y retratos de 320x320 para fichas con carga
 * asíncrona y caché acotada, con respaldo automático a avatar ilustrado y monograma.
 * Nunca abre URLs externas ni rutas arbitrarias del sistema de archivos.
 */
final class AvataresSica {
    private static final Pattern PATRON_RETRATO_LOCAL = Pattern.compile(
            "^classpath:/media/profiles/portrait-(0[1-9]|1[0-9]|2[0-4])\\.jpg$");
    private static final Pattern PATRON_AVATAR_LOCAL = Pattern.compile(
            "^classpath:/avatars/avatar-(0[1-9]|1[0-9]|2[0-4])\\.png$");
    private static final int[] RETRATOS_SEGURIDAD_M = {14, 18, 16};
    private static final int[] RETRATOS_SEGURIDAD_F = {17, 13, 15};
    private static final int[] RETRATOS_ADMIN_M = {16, 2, 6};
    private static final int[] RETRATOS_ADMIN_F = {15, 13, 5};
    private static final int[] RETRATOS_GENERAL_M = {2, 4, 6, 8, 10, 12, 14, 16, 18, 20, 22, 24};
    private static final int[] RETRATOS_GENERAL_F = {1, 3, 5, 7, 9, 11, 13, 15, 17, 19, 21, 23};
    private static final java.util.Set<String> NOMBRES_FEMENINOS = java.util.Set.of(
            "andrea", "adriana", "ana", "camila", "carolina", "claudia", "daniela", "diana",
            "elena", "gabriela", "isabella", "julia", "juliana", "laura", "lina", "lucia",
            "lucía", "manuela", "mariana", "monica", "mónica", "natalia", "nora", "patricia",
            "paula", "sara", "sofia", "sofía", "valentina", "valeria",
            "beatriz", "carmen", "isabel", "pilar", "raquel", "rocio", "rocío",
            "luz", "marisol", "ingrid", "astrid");
    private static final Map<String, Image> CACHE_LOCAL = new ConcurrentHashMap<>();

    private AvataresSica() {}

    static boolean esReferenciaLocalSegura(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            return false;
        }
        String limpia = referencia.trim();
        return PATRON_RETRATO_LOCAL.matcher(limpia).matches()
                || PATRON_AVATAR_LOCAL.matcher(limpia).matches();
    }

    /** Extrae el índice 01..24 de una referencia segura (portrait-XX.jpg o avatar-XX.png). */
    static String extraerIndiceSeguro(String referencia) {
        if (referencia == null || referencia.isBlank()) {
            return null;
        }
        String limpia = referencia.trim();
        Matcher mRetrato = PATRON_RETRATO_LOCAL.matcher(limpia);
        if (mRetrato.matches()) {
            return mRetrato.group(1);
        }
        Matcher mAvatar = PATRON_AVATAR_LOCAL.matcher(limpia);
        if (mAvatar.matches()) {
            return mAvatar.group(1);
        }
        return null;
    }

    static String referenciaRetratoPorIndice(int indice1a24) {
        int normalizado = Math.floorMod(indice1a24 - 1, 24) + 1;
        return String.format("classpath:/media/profiles/portrait-%02d.jpg", normalizado);
    }

    /**
     * Asigna de forma determinista un retrato sintético local a una cuenta de usuario,
     * sin mezclar ni vincular usuarios con fichas de personas por coincidencia de nombre.
     */
    static String referenciaRetratoUsuario(Usuario usuario) {
        if (usuario == null) {
            return null;
        }
        int semilla = usuario.id() != null
                ? Math.abs(usuario.id())
                : Math.abs(usuario.email() == null ? 0 : usuario.email().hashCode());
        boolean femenino = esNombreFemenino(usuario.nombre());
        String rol = usuario.rol() == null ? "" : usuario.rol().nombre();
        int[] grupo = switch (rol) {
            case "Guarda de Seguridad", "Supervisor de Seguridad" -> femenino ? RETRATOS_SEGURIDAD_F : RETRATOS_SEGURIDAD_M;
            case "Superusuario" -> femenino ? RETRATOS_ADMIN_F : RETRATOS_ADMIN_M;
            default -> femenino ? RETRATOS_GENERAL_F : RETRATOS_GENERAL_M;
        };
        return referenciaRetratoPorIndice(grupo[semilla % grupo.length]);
    }

    private static boolean esNombreFemenino(String nombreCompleto) {
        if (nombreCompleto == null || nombreCompleto.isBlank()) {
            return false;
        }
        String primer = nombreCompleto.trim().split("\\s+")[0].toLowerCase(Locale.ROOT);
        return NOMBRES_FEMENINOS.contains(primer);
    }

    static Node crearAvatar(Persona persona, double tamano) {
        String nombre = persona == null ? "?" : persona.nombre();
        String ref = persona == null ? null : persona.urlFoto();
        if (ref == null && persona != null && persona.documentoIdentidad() != null
                && persona.documentoIdentidad().startsWith("ACM-")) {
            int hash = Math.abs(persona.documentoIdentidad().hashCode());
            ref = referenciaRetratoPorIndice((hash % 24) + 1);
        }
        return crearAvatar(nombre, ref, tamano);
    }

    static Node crearAvatarUsuario(Usuario usuario, double tamano) {
        String nombre = usuario == null ? "?" : usuario.nombre();
        return crearAvatar(nombre, referenciaRetratoUsuario(usuario), tamano);
    }

    static Node crearMiniaturaTabla(Persona persona) {
        return crearAvatar(persona, 38);
    }

    static Node crearMiniaturaUsuario(Usuario usuario) {
        return crearAvatarUsuario(usuario, 38);
    }

    static Node crearAvatar(String nombre, String urlFoto, double tamano) {
        String indice = extraerIndiceSeguro(urlFoto);
        StackPane fallback = crearMonograma(nombre, tamano);
        if (indice == null) {
            return fallback;
        }

        int numero = Integer.parseInt(indice);
        boolean femenino = esNombreFemenino(nombre);
        if (femenino && numero % 2 == 0) {
            numero = numero == 24 ? 23 : numero - 1;
        } else if (!femenino && nombre != null && !nombre.isBlank() && numero % 2 == 1) {
            numero = numero == 1 ? 2 : numero + 1;
        }
        String indiceAjustado = String.format("%02d", numero);

        boolean usarMiniatura = tamano <= 56;
        String rutaPreferida = usarMiniatura
                ? "/media/thumbs/thumb-" + indiceAjustado + ".jpg"
                : "/media/profiles/portrait-" + indiceAjustado + ".jpg";
        String rutaRespaldo = "/avatars/avatar-" + indice + ".png";

        Image img = obtenerImagenLocal(rutaPreferida, tamano * 2, !usarMiniatura);
        if (img == null) {
            img = obtenerImagenLocal(rutaRespaldo, tamano * 2, !usarMiniatura);
        }
        if (img == null) {
            return fallback;
        }

        ImageView vista = new ImageView(img);
        vista.setFitWidth(tamano);
        vista.setFitHeight(tamano);
        vista.setPreserveRatio(true);
        vista.setSmooth(true);
        Rectangle recorte = new Rectangle(tamano, tamano);
        double radio = tamano >= 96 ? 18 : Math.max(10, tamano * 0.28);
        recorte.setArcWidth(radio);
        recorte.setArcHeight(radio);
        vista.setClip(recorte);

        StackPane marco = new StackPane(fallback, vista);
        marco.setMinSize(tamano, tamano);
        marco.setPrefSize(tamano, tamano);
        marco.setMaxSize(tamano, tamano);
        marco.setAlignment(Pos.CENTER);
        marco.getStyleClass().add("portrait-frame");
        return marco;
    }

    private static StackPane crearMonograma(String nombre, double tamano) {
        Label lbl = new Label(iniciales(nombre));
        lbl.getStyleClass().add("id-avatar-text");
        lbl.setStyle("-fx-font-size: " + Math.max(12, Math.round(tamano * 0.36)) + "px;");
        StackPane avatar = new StackPane(lbl);
        avatar.getStyleClass().add("id-avatar");
        avatar.setMinSize(tamano, tamano);
        avatar.setPrefSize(tamano, tamano);
        avatar.setMaxSize(tamano, tamano);
        return avatar;
    }

    private static Image obtenerImagenLocal(String ruta, double tamanoSolicitud, boolean asincrona) {
        String clave = ruta + "@" + Math.round(tamanoSolicitud);
        return CACHE_LOCAL.computeIfAbsent(clave, k -> {
            URL url = AvataresSica.class.getResource(ruta);
            if (url == null) {
                return null;
            }
            try {
                // Miniaturas 80x80 (~2 KB) cargan al instante sin parpadeo en tablas; retratos grandes en segundo plano
                Image img = new Image(url.toExternalForm(), tamanoSolicitud, tamanoSolicitud, true, true, asincrona);
                return img.isError() ? null : img;
            } catch (Exception exception) {
                return null;
            }
        });
    }

    static String iniciales(String nombre) {
        if (nombre == null || nombre.isBlank()) {
            return "?";
        }
        String[] partes = nombre.trim().split("\\s+");
        if (partes.length == 1) {
            return partes[0].substring(0, Math.min(2, partes[0].length())).toUpperCase(Locale.ROOT);
        }
        return (partes[0].substring(0, 1) + partes[partes.length - 1].substring(0, 1))
                .toUpperCase(Locale.ROOT);
    }
}
