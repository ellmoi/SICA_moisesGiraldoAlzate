package com.zona_acme.presentation.gui;

import com.zona_acme.domain.entity.Persona;
import java.io.InputStream;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.Rectangle;

/**
 * Carga segura de avatares sinteticos locales (sin peticiones externas ni lectura arbitraria
 * de rutas locales) con cache ligero en memoria y respaldo de monograma institucional.
 */
final class AvataresSica {
    static final String PREFIJO_LOCAL = "classpath:/avatars/";
    private static final Pattern PATRON_SEGURO =
            Pattern.compile("^classpath:/avatars/avatar-(0[1-9]|1[0-9]|2[0-4])\\.png$");
    private static final Map<String, Image> CACHE_LOCAL = new ConcurrentHashMap<>();

    private AvataresSica() {}

    static boolean esReferenciaLocalSegura(String urlFoto) {
        return urlFoto != null && PATRON_SEGURO.matcher(urlFoto.trim()).matches();
    }

    static Node crearAvatar(Persona persona, double tamano) {
        String nombre = persona == null ? "?" : persona.nombre();
        String urlFoto = persona == null ? null : persona.urlFoto();
        return crearAvatar(nombre, urlFoto, tamano);
    }

    static Node crearAvatar(String nombre, String urlFoto, double tamano) {
        if (esReferenciaLocalSegura(urlFoto)) {
            Image imagen = obtenerImagenLocal(urlFoto.trim());
            if (imagen != null && !imagen.isError()) {
                ImageView vista = new ImageView(imagen);
                vista.setFitWidth(tamano);
                vista.setFitHeight(tamano);
                vista.setPreserveRatio(true);
                vista.setSmooth(true);
                Rectangle clip = new Rectangle(tamano, tamano);
                double radio = Math.max(8, tamano * 0.22);
                clip.setArcWidth(radio);
                clip.setArcHeight(radio);
                vista.setClip(clip);
                StackPane marco = new StackPane(vista);
                marco.setMinSize(tamano, tamano);
                marco.setPrefSize(tamano, tamano);
                marco.setMaxSize(tamano, tamano);
                return marco;
            }
        }
        return crearMonograma(nombre, tamano);
    }

    static Node crearMiniaturaTabla(Persona persona) {
        return crearAvatar(persona, 26);
    }

    static StackPane crearMonograma(String nombre, double tamano) {
        Label lbl = new Label(iniciales(nombre));
        lbl.getStyleClass().add("id-avatar-text");
        if (tamano <= 34) {
            lbl.setStyle("-fx-font-size: 11px;");
        } else if (tamano <= 56) {
            lbl.setStyle("-fx-font-size: 16px;");
        }
        StackPane avatar = new StackPane(lbl);
        avatar.getStyleClass().add("id-avatar");
        avatar.setMinSize(tamano, tamano);
        avatar.setPrefSize(tamano, tamano);
        avatar.setMaxSize(tamano, tamano);
        return avatar;
    }

    private static Image obtenerImagenLocal(String referencia) {
        return CACHE_LOCAL.computeIfAbsent(referencia, ref -> {
            String ruta = ref.substring("classpath:".length());
            try (InputStream stream = AvataresSica.class.getResourceAsStream(ruta)) {
                return stream == null ? null : new Image(stream);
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
