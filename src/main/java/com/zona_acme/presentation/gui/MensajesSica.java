package com.zona_acme.presentation.gui;

import com.zona_acme.infrastructure.persistence.PersistenciaException;

/**
 * Clasifica fallos y condiciones operativas en mensajes claros y accionables en español,
 * sin exponer trazas técnicas al usuario ni confundir restricción, validación, permisos y conexión.
 */
final class MensajesSica {

    enum Categoria {
        CONEXION("Error de conexión"),
        AUTENTICACION("Error de autenticación"),
        PERMISOS("Falta de permisos"),
        NO_ENCONTRADO("Registro no encontrado"),
        RESTRICCION("Restricción de seguridad"),
        VALIDACION("Validación de datos"),
        EXITO("Operación completada");

        final String etiqueta;

        Categoria(String etiqueta) {
            this.etiqueta = etiqueta;
        }
    }

    record MensajeClaro(
            Categoria categoria,
            String titulo,
            String queOcurrio,
            String queHacer) {
        String textoCompleto() {
            if (queHacer == null || queHacer.isBlank()) {
                return queOcurrio;
            }
            return queOcurrio + "\n\nQué puedes hacer: " + queHacer;
        }
    }

    private MensajesSica() {}

    static MensajeClaro clasificar(Throwable error, String contextoOperacion) {
        Throwable raiz = unwrap(error);
        String msg = raiz == null || raiz.getMessage() == null ? "" : raiz.getMessage().trim();
        String lower = msg.toLowerCase();

        if (raiz instanceof PersistenciaException
                || lower.contains("mysql")
                || lower.contains("conexi")
                || lower.contains("database setting")
                || lower.contains("timeout")) {
            boolean config = lower.contains("database setting") || lower.contains("config.properties");
            return new MensajeClaro(
                    Categoria.CONEXION,
                    config ? "Falta configurar la conexión a MySQL" : "Sin conexión con la base de datos",
                    config
                            ? "La aplicación no encontró los parámetros locales de acceso a MySQL."
                            : "No fue posible comunicarse con el servidor MySQL durante "
                                    + (contextoOperacion == null ? "la operación." : contextoOperacion + "."),
                    config
                            ? "Define SICA_DB_URL, SICA_DB_USER y SICA_DB_PASSWORD o revisa config.properties."
                            : "Verifica que el servicio MySQL esté activo y vuelve a intentarlo.");
        }

        if (raiz instanceof SecurityException) {
            if (lower.contains("prohib") || lower.contains("restring") || lower.contains("inactivo")) {
                return new MensajeClaro(
                        Categoria.RESTRICCION,
                        "Restricción de seguridad activa",
                        msg.isBlank() ? "Esta persona o cuenta tiene una restricción vigente." : msg,
                        "Consulta el expediente o coordina con Supervisión / Administración antes de continuar.");
            }
            if (lower.contains("credencial") || lower.contains("contrase") || lower.contains("autentic")) {
                return new MensajeClaro(
                        Categoria.AUTENTICACION,
                        "No se pudo verificar la identidad",
                        "El correo o la contraseña no coinciden con una cuenta activa.",
                        "Verifica tus datos e inténtalo de nuevo o cambia de espacio de trabajo.");
            }
            return new MensajeClaro(
                    Categoria.PERMISOS,
                    "Acceso limitado por permisos",
                    msg.isBlank() ? "Tu rol actual no tiene habilitada esta operación." : msg,
                    "Utiliza las acciones disponibles para tu rol o solicita el permiso a un Administrador.");
        }

        if (lower.contains("no existe") || lower.contains("no encontrad") || lower.contains("no está disponible")) {
            return new MensajeClaro(
                    Categoria.NO_ENCONTRADO,
                    "Registro no encontrado",
                    msg.isBlank() ? "No se encontró un registro que coincida con el dato indicado." : msg,
                    "Verifica el número de documento o identificador e intenta con el buscador (Ctrl+K).");
        }

        if (raiz instanceof IllegalStateException) {
            return new MensajeClaro(
                    Categoria.RESTRICCION,
                    "Estado incompatible para esta acción",
                    msg.isBlank() ? "El registro cambió de estado antes de ejecutar la acción." : msg,
                    "Actualiza la vista para revisar el estado vigente y confirma la acción correspondiente.");
        }

        if (raiz instanceof IllegalArgumentException) {
            return new MensajeClaro(
                    Categoria.VALIDACION,
                    "Revisa los datos ingresados",
                    msg.isBlank() ? "Alguno de los campos requeridos no es válido." : msg,
                    "Corrige los campos indicados y vuelve a guardar.");
        }

        return new MensajeClaro(
                Categoria.VALIDACION,
                "No se pudo completar la acción",
                msg.isBlank() ? "Ocurrió un inconveniente al procesar la solicitud." : sanitizar(msg),
                "Actualiza la pantalla e inténtalo nuevamente.");
    }

    static MensajeClaro exito(String titulo, String detalle, String siguientePaso) {
        return new MensajeClaro(Categoria.EXITO, titulo, detalle, siguientePaso);
    }

    private static Throwable unwrap(Throwable error) {
        Throwable actual = error;
        while (actual != null && actual.getCause() != null
                && (actual instanceof java.util.concurrent.CompletionException
                        || actual instanceof java.util.concurrent.ExecutionException)) {
            actual = actual.getCause();
        }
        return actual;
    }

    private static String sanitizar(String msg) {
        int idx = msg.indexOf('\n');
        return idx > 0 ? msg.substring(0, idx).trim() : msg;
    }
}
