package com.zona_acme.application;

import com.zona_acme.domain.repository.ConsultaVisitanteRepository;
import com.zona_acme.domain.repository.ConsultaVisitanteRepository.SituacionVisita;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.regex.Pattern;

/** Verifica cédula y QR antes de informar el estado de una visita sin exponer los datos de la ficha. */
public final class ConsultaVisitanteService {
    private static final Pattern DOCUMENTO = Pattern.compile("[A-Za-z0-9-]{1,20}");
    private static final int MAX_INTENTOS = 8;
    private static final Duration VENTANA = Duration.ofMinutes(1);
    private final ConsultaVisitanteRepository repositorio;
    private final CredencialQrService credenciales;
    private final Clock reloj;
    private final Deque<Instant> intentos = new ArrayDeque<>();

    public ConsultaVisitanteService(ConsultaVisitanteRepository repositorio, CredencialQrService credenciales) {
        this(repositorio, credenciales, Clock.systemDefaultZone());
    }

    ConsultaVisitanteService(ConsultaVisitanteRepository repositorio, CredencialQrService credenciales, Clock reloj) {
        this.repositorio = Objects.requireNonNull(repositorio);
        this.credenciales = Objects.requireNonNull(credenciales);
        this.reloj = Objects.requireNonNull(reloj);
    }

    // Valida el QR antes de consultar MySQL. La cédula sola no revela si hay visitas.
    public Resultado consultar(String documento, String tokenQr) {
        String normalizado = documento == null ? "" : documento.trim();
        if (!DOCUMENTO.matcher(normalizado).matches()) {
            return Resultado.DOCUMENTO_INVALIDO;
        }
        if (tokenQr == null || tokenQr.isBlank()) {
            return Resultado.VERIFICACION_REQUERIDA;
        }
        if (!registrarIntento()) {
            return Resultado.INTENTOS_AGOTADOS;
        }
        int visitaId;
        try {
            visitaId = credenciales.validarToken(tokenQr).visitaId();
        } catch (IllegalArgumentException | IllegalStateException | SecurityException ex) {
            return Resultado.NO_DISPONIBLE;
        }
        return repositorio.buscar(visitaId, normalizado).map(this::evaluar).orElse(Resultado.NO_DISPONIBLE);
    }

    private synchronized boolean registrarIntento() {
        Instant ahora = reloj.instant();
        Instant limite = ahora.minus(VENTANA);
        while (!intentos.isEmpty() && !intentos.getFirst().isAfter(limite)) {
            intentos.removeFirst();
        }
        if (intentos.size() >= MAX_INTENTOS) {
            return false;
        }
        intentos.addLast(ahora);
        return true;
    }

    private Resultado evaluar(SituacionVisita visita) {
        return switch (visita.estado()) {
            case RECHAZADO -> Resultado.RECHAZADA;
            case EXPIRADO -> Resultado.FUERA_DE_VIGENCIA;
            case FUERA, CERRADA_POR_SISTEMA_SALIDA_OLVIDADA -> Resultado.FINALIZADA;
            case DENTRO -> visita.ingresoRegistrado() ? Resultado.INGRESO_REGISTRADO : Resultado.NO_DISPONIBLE;
            case PENDIENTE_APROBACION, PENDIENTE_APROBACION_POR_OLVIDO -> Resultado.PENDIENTE;
            case APROBADO -> {
                if (!visita.accesoPermitido()) {
                    yield Resultado.ACCESO_RESTRINGIDO;
                }
                yield visita.programada().isAfter(LocalDateTime.now(reloj))
                        ? Resultado.PROGRAMADA : Resultado.APROBADA;
            }
        };
    }

    public enum Resultado {
        DOCUMENTO_INVALIDO("Introduce un documento válido."),
        VERIFICACION_REQUERIDA("Presenta el QR de la visita para consultar su estado."),
        INTENTOS_AGOTADOS("Espera un minuto antes de volver a intentarlo."),
        NO_DISPONIBLE("No se pudo verificar la visita. Consulta en portería."),
        RECHAZADA("La solicitud fue rechazada. Consulta con tu anfitrión."),
        FUERA_DE_VIGENCIA("La autorización ya no está vigente. Consulta en portería."),
        FINALIZADA("La visita ya finalizó."),
        INGRESO_REGISTRADO("Portería ya registró la entrada."),
        PENDIENTE("La solicitud está pendiente. Espera la confirmación del anfitrión."),
        ACCESO_RESTRINGIDO("La visita no habilita tu ingreso. Consulta en portería."),
        PROGRAMADA("La visita está programada. Preséntate en el horario acordado."),
        APROBADA("La visita está aprobada. Portería debe verificar y registrar tu entrada.");

        private final String mensaje;

        Resultado(String mensaje) {
            this.mensaje = mensaje;
        }

        public String mensaje() {
            return mensaje;
        }
    }
}
