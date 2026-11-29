package com.zona_acme.presentation.gui;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;
import java.util.prefs.BackingStoreException;
import java.util.prefs.Preferences;

/** Conserva los ajustes visuales y el avance de la ayuda guiada. */
final class PreferenciasAprendizaje {
    private static final int MAX_ACCESOS_RECIENTES = 8;

    enum EstadoTutorial {
        EN_PROGRESO,
        COMPLETADO,
        OMITIDO
    }

    enum TemaVisual {
        CLARO,
        OSCURO
    }

    enum DensidadVisual {
        COMODA,
        COMPACTA
    }

    enum TamanoTexto {
        NORMAL,
        GRANDE
    }

    record ConfiguracionVisual(
            TemaVisual tema,
            DensidadVisual densidad,
            TamanoTexto tamanoTexto,
            boolean animacionesSuaves) {
        static final ConfiguracionVisual POR_DEFECTO =
                new ConfiguracionVisual(TemaVisual.CLARO, DensidadVisual.COMODA, TamanoTexto.NORMAL, true);

        ConfiguracionVisual {
            Objects.requireNonNull(tema, "El tema visual es obligatorio.");
            Objects.requireNonNull(densidad, "La densidad visual es obligatoria.");
            Objects.requireNonNull(tamanoTexto, "El tamano de texto es obligatorio.");
        }
    }

    private final Preferences preferencias;

    PreferenciasAprendizaje() {
        this(Preferences.userNodeForPackage(PreferenciasAprendizaje.class));
    }

    PreferenciasAprendizaje(Preferences preferencias) {
        this.preferencias = Objects.requireNonNull(preferencias);
    }

    EstadoTutorial estadoTutorial(int usuarioId) {
        validarUsuario(usuarioId);
        String estadoGuardado = preferencias.get(claveTutorial(usuarioId), null);
        if (estadoGuardado == null) {
            return null;
        }
        try {
            return EstadoTutorial.valueOf(estadoGuardado);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "El estado guardado del tutorial no es valido.", exception);
        }
    }

    boolean debeIniciarTutorial(int usuarioId) {
        EstadoTutorial estado = estadoTutorial(usuarioId);
        return estado == null || estado == EstadoTutorial.EN_PROGRESO;
    }

    void iniciarTutorial(int usuarioId) {
        guardar(claveTutorial(usuarioId), EstadoTutorial.EN_PROGRESO.name());
    }

    void completarTutorial(int usuarioId) {
        guardar(claveTutorial(usuarioId), EstadoTutorial.COMPLETADO.name());
    }

    void omitirTutorial(int usuarioId) {
        guardar(claveTutorial(usuarioId), EstadoTutorial.OMITIDO.name());
    }

    boolean moduloVisitado(int usuarioId, String modulo) {
        validarUsuario(usuarioId);
        return preferencias.getBoolean(claveModulo(usuarioId, modulo), false);
    }

    void registrarModuloVisitado(int usuarioId, String modulo) {
        guardar(claveModulo(usuarioId, modulo), "true");
    }

    List<Integer> accesosRecientes(int usuarioId) {
        validarUsuario(usuarioId);
        return leerOpciones("accesos.recientes." + usuarioId);
    }

    void registrarAccesoReciente(int usuarioId, int opcion) {
        validarOpcion(opcion);
        List<Integer> recientes = new ArrayList<>(accesosRecientes(usuarioId));
        recientes.remove(Integer.valueOf(opcion));
        recientes.addFirst(opcion);
        if (recientes.size() > MAX_ACCESOS_RECIENTES) {
            recientes.subList(MAX_ACCESOS_RECIENTES, recientes.size()).clear();
        }
        guardar("accesos.recientes." + usuarioId, serializarOpciones(recientes));
    }

    List<Integer> favoritos(int usuarioId) {
        validarUsuario(usuarioId);
        return leerOpciones("accesos.favoritos." + usuarioId);
    }

    void agregarFavorito(int usuarioId, int opcion) {
        validarOpcion(opcion);
        List<Integer> favoritos = new ArrayList<>(favoritos(usuarioId));
        if (!favoritos.contains(opcion)) {
            favoritos.add(opcion);
            guardar("accesos.favoritos." + usuarioId, serializarOpciones(favoritos));
        }
    }

    void quitarFavorito(int usuarioId, int opcion) {
        validarOpcion(opcion);
        List<Integer> favoritos = new ArrayList<>(favoritos(usuarioId));
        if (favoritos.remove(Integer.valueOf(opcion))) {
            guardar("accesos.favoritos." + usuarioId, serializarOpciones(favoritos));
        }
    }

    boolean esFavorito(int usuarioId, int opcion) {
        validarOpcion(opcion);
        return favoritos(usuarioId).contains(opcion);
    }

    ConfiguracionVisual configuracionVisual(int usuarioId) {
        validarUsuario(usuarioId);
        TemaVisual tema = leerEnum(
                "visual.tema." + usuarioId, TemaVisual.class, TemaVisual.CLARO);
        DensidadVisual densidad = leerEnum(
                "visual.densidad." + usuarioId, DensidadVisual.class, DensidadVisual.COMODA);
        TamanoTexto tamano = leerEnum(
                "visual.texto." + usuarioId, TamanoTexto.class, TamanoTexto.NORMAL);
        boolean animaciones = preferencias.getBoolean("visual.animaciones." + usuarioId, true);
        return new ConfiguracionVisual(tema, densidad, tamano, animaciones);
    }

    void guardarConfiguracionVisual(int usuarioId, ConfiguracionVisual configuracion) {
        validarUsuario(usuarioId);
        Objects.requireNonNull(configuracion, "La configuracion visual es obligatoria.");
        try {
            preferencias.put("visual.tema." + usuarioId, configuracion.tema().name());
            preferencias.put("visual.densidad." + usuarioId, configuracion.densidad().name());
            preferencias.put("visual.texto." + usuarioId, configuracion.tamanoTexto().name());
            preferencias.putBoolean(
                    "visual.animaciones." + usuarioId, configuracion.animacionesSuaves());
            preferencias.flush();
        } catch (BackingStoreException exception) {
            throw new IllegalStateException(
                    "No se pudo guardar la configuracion visual local.", exception);
        }
    }

    void restaurarConfiguracionVisual(int usuarioId) {
        guardarConfiguracionVisual(usuarioId, ConfiguracionVisual.POR_DEFECTO);
    }

    private <E extends Enum<E>> E leerEnum(String clave, Class<E> tipo, E valorPorDefecto) {
        String valor = preferencias.get(clave, null);
        if (valor == null || valor.isBlank()) {
            return valorPorDefecto;
        }
        try {
            return Enum.valueOf(tipo, valor.trim());
        } catch (IllegalArgumentException exception) {
            return valorPorDefecto;
        }
    }

    private List<Integer> leerOpciones(String clave) {
        String opcionesGuardadas = preferencias.get(clave, "");
        if (opcionesGuardadas.isBlank()) {
            return List.of();
        }
        List<Integer> opciones = new ArrayList<>();
        try {
            for (String opcionGuardada : opcionesGuardadas.split(",")) {
                int opcion = Integer.parseInt(opcionGuardada);
                validarOpcion(opcion);
                if (!opciones.contains(opcion)) {
                    opciones.add(opcion);
                }
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "La lista local de accesos contiene un valor invalido.", exception);
        }
        return List.copyOf(opciones);
    }

    private String serializarOpciones(List<Integer> opciones) {
        return String.join(",", opciones.stream().map(String::valueOf).toList());
    }

    private void guardar(String clave, String valor) {
        try {
            preferencias.put(clave, valor);
            preferencias.flush();
        } catch (BackingStoreException exception) {
            throw new IllegalStateException(
                    "No se pudo guardar la preferencia local de aprendizaje.", exception);
        }
    }

    private String claveTutorial(int usuarioId) {
        validarUsuario(usuarioId);
        return "tutorial.usuario." + usuarioId;
    }

    private String claveModulo(int usuarioId, String modulo) {
        validarUsuario(usuarioId);
        if (modulo == null || modulo.isBlank()) {
            throw new IllegalArgumentException("El modulo de ayuda es obligatorio.");
        }
        return "ayuda.modulo." + usuarioId + "." + modulo.trim();
    }

    private void validarUsuario(int usuarioId) {
        if (usuarioId <= 0) {
            throw new IllegalArgumentException("El usuario debe tener un id valido.");
        }
    }

    private void validarOpcion(int opcion) {
        if (opcion <= 0) {
            throw new IllegalArgumentException("La opcion debe ser un numero positivo.");
        }
    }
}
