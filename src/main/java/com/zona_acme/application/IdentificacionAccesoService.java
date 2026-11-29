package com.zona_acme.application;

import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Centraliza los mecanismos de identificacion (documento, carne empresarial, codigo QR firmado
 * y verificacion facial asistida 1:1) conduciendo todos al mismo flujo de autorizacion y registro
 * sobre los servicios existentes sin duplicar reglas de negocio.
 */
public final class IdentificacionAccesoService {
    public static final String PREFIJO_CARNE = "SICACARNE:V1:";

    public enum MetodoIdentificacion {
        BUSQUEDA_DOCUMENTO("Búsqueda por documento"),
        LECTURA_CARNE("Escaneo de carné empresarial"),
        ESCANEO_QR("Escaneo de código QR de visita"),
        VERIFICACION_FACIAL_ASISTIDA("Verificación facial asistida (1:1)");

        private final String etiqueta;

        MetodoIdentificacion(String etiqueta) {
            this.etiqueta = etiqueta;
        }

        public String etiqueta() {
            return etiqueta;
        }
    }

    public record ResultadoIdentificacion(
            Persona persona,
            MetodoIdentificacion metodo,
            String resumenCredencial,
            Visita visitaObjetivo,
            List<Visita> visitasAprobadas,
            Visita visitaAbierta,
            LocalDateTime ultimoMovimiento,
            String descripcionUltimoMovimiento,
            boolean autorizadaParaIngreso,
            String mensajeEstado) {

        public ResultadoIdentificacion {
            Objects.requireNonNull(persona, "La persona es obligatoria.");
            Objects.requireNonNull(metodo, "El método de identificación es obligatorio.");
            visitasAprobadas = List.copyOf(visitasAprobadas);
        }

        /** Una lectura QR solo habilita la visita que identifica ese código. */
        public Visita visitaParaIngreso() {
            if (!autorizadaParaIngreso) {
                return null;
            }
            if (visitaObjetivo != null && visitaObjetivo.estado() == Visita.EstadoVisita.APROBADO) {
                return visitaObjetivo;
            }
            return metodo == MetodoIdentificacion.ESCANEO_QR ? null : visitasAprobadas.stream().findFirst().orElse(null);
        }
    }

    private final PersonaService personaService;
    private final VisitaService visitaService;
    private final CredencialQrService credencialQrService;

    public IdentificacionAccesoService(
            PersonaService personaService,
            VisitaService visitaService,
            CredencialQrService credencialQrService) {
        this.personaService = Objects.requireNonNull(personaService);
        this.visitaService = Objects.requireNonNull(visitaService);
        this.credencialQrService = Objects.requireNonNull(credencialQrService);
    }

    public static String generarCodigoCarne(Persona persona) {
        Objects.requireNonNull(persona, "La persona es obligatoria.");
        return PREFIJO_CARNE + persona.documentoIdentidad();
    }

    public static String extraerDocumentoDeCarne(String lecturaCruda) {
        if (lecturaCruda == null || lecturaCruda.isBlank()) {
            throw new IllegalArgumentException("El código del carné es obligatorio.");
        }
        String texto = lecturaCruda.trim();
        if (texto.toUpperCase(Locale.ROOT).startsWith("SICACARNE:")) {
            if (!texto.toUpperCase(Locale.ROOT).startsWith(PREFIJO_CARNE)) {
                throw new IllegalArgumentException(
                        "La versión o formato del carné empresarial no es compatible.");
            }
            String doc = texto.substring(PREFIJO_CARNE.length()).trim();
            if (doc.isBlank() || doc.length() > 20) {
                throw new IllegalArgumentException("El identificador contenido en el carné no es válido.");
            }
            return doc;
        }
        if (texto.contains(" ") || texto.length() > 20 || texto.startsWith("SICAQR1.")) {
            throw new IllegalArgumentException(
                    "La lectura no corresponde a un carné empresarial válido.");
        }
        return texto;
    }

    public ResultadoIdentificacion identificarPorDocumento(Usuario actor, String documento) {
        Persona persona = personaService.buscarPorDocumentoIdentidad(actor, documento);
        return evaluarAcceso(
                actor,
                persona,
                MetodoIdentificacion.BUSQUEDA_DOCUMENTO,
                "Documento " + persona.documentoIdentidad(),
                null);
    }

    public ResultadoIdentificacion identificarPorCarne(Usuario actor, String lecturaCarne) {
        String documento = extraerDocumentoDeCarne(lecturaCarne);
        Persona persona = personaService.buscarPorDocumentoIdentidad(actor, documento);
        return evaluarAcceso(
                actor,
                persona,
                MetodoIdentificacion.LECTURA_CARNE,
                "Carné " + generarCodigoCarne(persona),
                null);
    }

    public ResultadoIdentificacion identificarPorQr(Usuario actor, String tokenQr) {
        CredencialQrService.CargaQrValidada carga = credencialQrService.validarToken(tokenQr);
        Visita visita = visitaService.buscarPorId(actor, carga.visitaId());
        Persona persona = personaService.buscarPorId(actor, visita.persona().id());

        if (visita.estado() == Visita.EstadoVisita.DENTRO
                || visita.estado() == Visita.EstadoVisita.FUERA
                || visita.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA) {
            throw new IllegalStateException(
                    "Esta credencial QR corresponde a una visita que ya fue utilizada o cerrada (estado: "
                            + visita.estado().nombreEnCatalogo() + ").");
        }
        if (visita.estado() == Visita.EstadoVisita.RECHAZADO
                || visita.estado() == Visita.EstadoVisita.EXPIRADO) {
            throw new IllegalStateException(
                    "La visita asociada a este código QR no está autorizada (estado: "
                            + visita.estado().nombreEnCatalogo() + ").");
        }
        if (visita.estado() != Visita.EstadoVisita.APROBADO) {
            throw new IllegalStateException(
                    "La visita asociada al código QR aún no está aprobada (estado: "
                            + visita.estado().nombreEnCatalogo() + ").");
        }

        return evaluarAcceso(
                actor,
                persona,
                MetodoIdentificacion.ESCANEO_QR,
                "QR Visita #" + visita.id() + " · válido hasta " + carga.expiraEn(),
                visita);
    }

    public CredencialQrService.CredencialQr emitirQrParaVisita(Usuario actor, int visitaId) {
        return credencialQrService.generarParaVisita(visitaService.consultarVisitaParaEmitirQr(actor, visitaId));
    }

    // Vuelve a validar el token al confirmar. La visita se obtiene del contenido firmado.
    public Visita registrarEntradaPorQr(Usuario actor, String tokenQr) {
        var carga = credencialQrService.validarToken(tokenQr);
        return visitaService.registrarEntrada(actor, carga.visitaId());
    }

    public ResultadoIdentificacion confirmarVerificacionFacialAsistida(
            Usuario actor,
            String documento,
            boolean consentimientoExplicito,
            boolean operadorConfirmaIdentidad) {
        if (!consentimientoExplicito) {
            throw new SecurityException(
                    "Se requiere consentimiento explícito del titular para la verificación facial asistida.");
        }
        if (!operadorConfirmaIdentidad) {
            throw new IllegalStateException(
                    "La identidad no fue confirmada por el operador. Utiliza la verificación manual por documento.");
        }
        Persona persona = personaService.buscarPorDocumentoIdentidad(actor, documento);
        return evaluarAcceso(
                actor,
                persona,
                MetodoIdentificacion.VERIFICACION_FACIAL_ASISTIDA,
                "Verificación visual 1:1 confirmada por " + actor.nombre()
                        + " (con consentimiento; no constituye biometría automatizada)",
                null);
    }

    public Visita registrarEntradaCentralizada(Usuario actor, int visitaId) {
        return visitaService.registrarEntrada(actor, visitaId);
    }

    public Visita registrarSalidaCentralizada(Usuario actor, int visitaId) {
        return visitaService.registrarSalida(actor, visitaId);
    }

    private ResultadoIdentificacion evaluarAcceso(
            Usuario actor,
            Persona persona,
            MetodoIdentificacion metodo,
            String resumenCredencial,
            Visita visitaQr) {
        List<Visita> historial = visitaService.buscarPorPersona(actor, persona.id());
        List<Visita> aprobadas = historial.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.APROBADO)
                .sorted(Comparator.comparing(Visita::fechaVisitaProgramada))
                .toList();
        Visita visitaAbierta = historial.stream()
                .filter(v -> v.estado() == Visita.EstadoVisita.DENTRO)
                .max(Comparator.comparing(
                        Visita::fechaEntrada, Comparator.nullsFirst(Comparator.naturalOrder())))
                .orElse(null);

        Visita visitaObjetivo = visitaQr != null
                ? visitaQr
                : (aprobadas.size() == 1 ? aprobadas.getFirst() : null);

        LocalDateTime ultimoMov = null;
        String descUltimo = "Sin movimientos registrados";
        for (Visita v : historial) {
            if (v.fechaSalida() != null && (ultimoMov == null || v.fechaSalida().isAfter(ultimoMov))) {
                ultimoMov = v.fechaSalida();
                descUltimo = v.estado() == Visita.EstadoVisita.CERRADA_POR_SISTEMA_SALIDA_OLVIDADA
                        ? "Cierre automático por salida olvidada (Visita #" + v.id() + ")"
                        : "Salida registrada (Visita #" + v.id() + ")";
            }
            if (v.fechaEntrada() != null && (ultimoMov == null || v.fechaEntrada().isAfter(ultimoMov))) {
                ultimoMov = v.fechaEntrada();
                descUltimo = "Entrada registrada (Visita #" + v.id() + ")";
            }
        }

        boolean personaActiva = persona.estadoAcceso() == Persona.EstadoAcceso.ACTIVO;
        boolean tieneAprobada = visitaQr != null
                ? visitaQr.estado() == Visita.EstadoVisita.APROBADO
                : !aprobadas.isEmpty();
        boolean autorizada = personaActiva && tieneAprobada;

        String mensajeEstado;
        if (!personaActiva) {
            mensajeEstado = "ACCESO DENEGADO: La persona tiene prohibición de ingreso vigente. "
                    + "Ninguna credencial (carné, QR o verificación visual) habilita el acceso.";
        } else if (tieneAprobada && visitaAbierta != null) {
            mensajeEstado = "Autorización de visita vigente. Aviso: existe un ingreso previo abierto (Visita #"
                    + visitaAbierta.id() + ") que se cerrará automáticamente por salida olvidada al registrar la nueva entrada.";
        } else if (tieneAprobada) {
            mensajeEstado = "Identidad verificada y autorización de visita vigente. Requiere confirmación explícita para registrar la entrada.";
        } else if (visitaAbierta != null) {
            mensajeEstado = "La persona se encuentra registrada dentro del complejo (Visita #"
                    + visitaAbierta.id() + "). No hay otra visita aprobada pendiente de ingreso.";
        } else {
            mensajeEstado = "Persona activa pero sin visita aprobada vigente. Debe solicitar autorización al anfitrión.";
        }

        return new ResultadoIdentificacion(
                persona,
                metodo,
                resumenCredencial,
                visitaObjetivo,
                aprobadas,
                visitaAbierta,
                ultimoMov,
                descUltimo,
                autorizada,
                mensajeEstado);
    }
}
