package com.zona_acme.presentation.gui;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Organiza los permisos de la aplicación en módulos y acciones que puede mostrar el menú. */
final class CatalogoOperacionesSica {
    private CatalogoOperacionesSica() {}

    record GrupoAcciones(String titulo, String descripcion, String icono, int primera, int ultima) {}

    enum Modulo {
        ACCESO("Control de acceso", "Personas, visitas y solicitudes", "module-access",
                new GrupoAcciones("Consultas", "Busca personas y revisa las visitas.", "⌕", 1, 2),
                new GrupoAcciones("Solicitudes", "Prerregistra invitados o decide sobre solicitudes asignadas.", "◷", 3, 6),
                new GrupoAcciones("Portería", "Registra movimientos, pases temporales e invitados.", "↪", 7, 10)),
        INCIDENTES("Incidentes", "Registro y seguimiento", "module-incidents",
                new GrupoAcciones("Incidentes de seguridad", "Registra incidentes y consulta su historial.", "!", 11, 12)),
        REPORTES("Reportes", "Operación y auditoría", "module-reports",
                new GrupoAcciones("Reporte operativo", "Consulta visitas e incidentes por fecha.", "▤", 13, 13),
                new GrupoAcciones("Auditoría", "Consulta el historial de operaciones.", "≡", 14, 14)),
        ADMINISTRACION("Administración", "Empresas, usuarios y registros de personas", "module-admin",
                new GrupoAcciones("Empresas", "Empresas vinculadas a Zona Acme.", "▦", 15, 18),
                new GrupoAcciones("Usuarios", "Cuentas del sistema y roles asignados.", "◎", 19, 22),
                new GrupoAcciones("Personas", "Registros de personas y estado de acceso.", "▣", 23, 26));

        final String titulo;
        final String descripcion;
        final String estilo;
        final List<GrupoAcciones> grupos;
        final int ultimaOpcion;

        Modulo(String titulo, String descripcion, String estilo, GrupoAcciones... grupos) {
            this.titulo = titulo;
            this.descripcion = descripcion;
            this.estilo = estilo;
            this.grupos = List.of(grupos);
            this.ultimaOpcion = this.grupos.getLast().ultima;
        }

        static Modulo deOpcion(int opcion) {
            for (Modulo modulo : values()) {
                if (opcion <= modulo.ultimaOpcion) {
                    return modulo;
                }
            }
            throw new IllegalArgumentException("La opción no pertenece a un módulo.");
        }
    }

    enum TipoAccion {
        CONSULTA("⌕", "tile-query"),
        CREACION("+", "tile-create"),
        ACTUALIZACION("✎", "tile-update"),
        DESTRUCTIVA("×", "tile-danger"),
        APROBACION("✓", "tile-create"),
        MOVIMIENTO("↪", "tile-query");

        final String icono;
        final String estilo;

        TipoAccion(String icono, String estilo) {
            this.icono = icono;
            this.estilo = estilo;
        }

        static TipoAccion deOpcion(int opcion) {
            return switch (opcion) {
                case 3, 10, 11, 16, 20, 23 -> CREACION;
                case 5 -> APROBACION;
                case 6, 18, 22, 25 -> DESTRUCTIVA;
                case 7, 8, 9 -> MOVIMIENTO;
                case 17, 21, 24, 26 -> ACTUALIZACION;
                default -> CONSULTA;
            };
        }
    }

    record Operacion(
            int opcion,
            String nombre,
            String etiquetaCorta,
            Modulo modulo,
            TipoAccion tipo,
            String palabrasRelacionadas) {}

    static String etiquetaCorta(int opcion, String nombreCompleto) {
        return switch (opcion) {
            case 3 -> "Prerregistrar invitado";
            case 7 -> "Registrar entrada";
            case 9 -> "Pase temporal por olvido";
            case 10 -> "Invitado no anunciado";
            case 14 -> "Reporte de auditoría";
            default -> nombreCompleto;
        };
    }

    static String palabrasRelacionadas(int opcion) {
        return switch (opcion) {
            case 1 -> "buscar consultar persona trabajador empleado documento historial carne credencial";
            case 2 -> "buscar consultar visita historial movimientos programada ocupacion dentro qr credencial";
            case 3 -> "crear registrar prerregistrar pre-registrar invitado anunciado anfitrion qr";
            case 4 -> "solicitud bandeja pendiente anfitrion funcionario aprobar revisar";
            case 5 -> "aprobar aceptar autorizar solicitud pendiente qr";
            case 6 -> "rechazar denegar solicitud pendiente";
            case 7 -> "entrada ingreso porteria registrar acceso check in documento verificar qr carne facial identificacion";
            case 8 -> "salida egreso registrar movimiento check out porteria";
            case 9 -> "pase temporal carne carnet olvido trabajador porteria";
            case 10 -> "invitado visitante no anunciado registrar porteria solicitud";
            case 11 -> "incidente seguridad reportar novedad registrar";
            case 12 -> "incidente seguridad consultar historial novedades";
            case 13 -> "reporte visitas incidentes operativo fechas estadisticas resumen";
            case 14 -> "auditoria bitacora historial seguridad operaciones trazabilidad";
            case 15 -> "empresa companias consultar listado organizaciones";
            case 16 -> "empresa compania crear nueva registrar";
            case 17 -> "empresa compania actualizar editar modificar";
            case 18 -> "empresa compania eliminar borrar";
            case 19 -> "usuario cuenta rol consultar listado";
            case 20 -> "usuario cuenta rol crear nuevo registrar";
            case 21 -> "usuario cuenta rol actualizar editar modificar estado contrasena";
            case 22 -> "usuario cuenta eliminar borrar";
            case 23 -> "persona trabajador invitado crear nueva registrar";
            case 24 -> "persona trabajador invitado actualizar editar modificar";
            case 25 -> "persona eliminar borrar";
            case 26 -> "persona estado acceso bloquear prohibir ingreso activar restriccion";
            default -> "";
        };
    }

    static List<Operacion> buscar(
            Map<Integer, String> opcionesPermitidas,
            String consulta,
            List<Integer> favoritos,
            List<Integer> recientes) {
        Objects.requireNonNull(opcionesPermitidas);
        List<Integer> listaFavoritos = favoritos == null ? List.of() : favoritos;
        List<Integer> listaRecientes = recientes == null ? List.of() : recientes;
        String termino = normalizar(consulta);

        if (termino.isBlank()) {
            Set<Integer> ordenadas = new LinkedHashSet<>();
            listaFavoritos.stream().filter(opcionesPermitidas::containsKey).forEach(ordenadas::add);
            listaRecientes.stream().filter(opcionesPermitidas::containsKey).forEach(ordenadas::add);
            ordenadas.addAll(opcionesPermitidas.keySet());
            return ordenadas.stream()
                    .map(opcion -> construirOperacion(opcion, opcionesPermitidas.get(opcion)))
                    .toList();
        }

        String[] tokens = termino.split("\\s+");
        List<Operacion> coincidencias = new ArrayList<>();
        for (Map.Entry<Integer, String> entrada : opcionesPermitidas.entrySet()) {
            Operacion operacion = construirOperacion(entrada.getKey(), entrada.getValue());
            String indice = normalizar(
                    operacion.nombre() + " " + operacion.etiquetaCorta() + " "
                            + operacion.modulo().titulo + " " + operacion.palabrasRelacionadas());
            if (Arrays.stream(tokens).allMatch(indice::contains)) {
                coincidencias.add(operacion);
            }
        }

        coincidencias.sort(Comparator
                .comparingInt((Operacion op) -> puntuacion(op, termino, listaFavoritos, listaRecientes))
                .reversed()
                .thenComparingInt(Operacion::opcion));
        return List.copyOf(coincidencias);
    }

    static Operacion construirOperacion(int opcion, String nombre) {
        return new Operacion(
                opcion,
                nombre,
                etiquetaCorta(opcion, nombre),
                Modulo.deOpcion(opcion),
                TipoAccion.deOpcion(opcion),
                palabrasRelacionadas(opcion));
    }

    private static int puntuacion(
            Operacion op, String termino, List<Integer> favoritos, List<Integer> recientes) {
        int puntos = 0;
        String nombre = normalizar(op.nombre());
        String corta = normalizar(op.etiquetaCorta());
        if (nombre.startsWith(termino) || corta.startsWith(termino)) {
            puntos += 40;
        } else if (nombre.contains(termino) || corta.contains(termino)) {
            puntos += 25;
        }
        if (favoritos.contains(op.opcion())) {
            puntos += 12;
        }
        if (recientes.contains(op.opcion())) {
            puntos += 6;
        }
        return puntos;
    }

    static String normalizar(String texto) {
        return Normalizer.normalize(texto == null ? "" : texto, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .strip();
    }
}
