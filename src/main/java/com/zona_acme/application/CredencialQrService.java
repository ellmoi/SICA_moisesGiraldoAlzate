package com.zona_acme.application;

import com.zona_acme.domain.entity.Visita;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Genera y valida credenciales QR opacas y firmadas (HMAC-SHA256) para visitas autorizadas.
 * No incluye datos personales sensibles en la carga util y nunca autoriza un ingreso por si sola:
 * la autorizacion vigente siempre se verifica contra MySQL en la capa de servicio.
 */
public final class CredencialQrService {
    private static final String PREFIJO = "SICAQR1";
    private static final String ALGORITMO_HMAC = "HmacSHA256";
    private static final int BYTES_FIRMA = 16;
    private static final Duration MARGEN_VIGENCIA_MINIMO = Duration.ofHours(12);
    private static final Duration MARGEN_DESPUES_PROGRAMADA = Duration.ofHours(24);
    private static final Base64.Encoder B64_ENC = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder B64_DEC = Base64.getUrlDecoder();

    private final byte[] claveSecreta;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();
    private final boolean clavePersistenteConfigurada;

    public CredencialQrService() {
        this(resolverClaveDesdeEntorno(), Clock.systemDefaultZone());
    }

    CredencialQrService(byte[] claveSecreta, Clock clock) {
        this(new ClaveResuelta(claveSecreta, true), clock);
    }

    private CredencialQrService(ClaveResuelta clave, Clock clock) {
        if (clave.bytes() == null || clave.bytes().length < 16) {
            throw new IllegalArgumentException(
                    "La clave de firma QR debe tener al menos 16 bytes.");
        }
        this.claveSecreta = clave.bytes().clone();
        this.clavePersistenteConfigurada = clave.persistente();
        this.clock = Objects.requireNonNull(clock);
    }

    public boolean clavePersistenteConfigurada() {
        return clavePersistenteConfigurada;
    }

    public CredencialQr generarParaVisita(Visita visita) {
        Objects.requireNonNull(visita, "La visita es obligatoria.");
        if (visita.id() == null || visita.id() <= 0) {
            throw new IllegalArgumentException("La visita debe estar guardada para generar QR.");
        }
        if (visita.estado() != Visita.EstadoVisita.APROBADO) {
            throw new IllegalStateException(
                    "Solo se pueden generar credenciales QR para visitas en estado Aprobado.");
        }

        Instant ahora = clock.instant();
        Instant programada = visita.fechaVisitaProgramada()
                .atZone(ZoneId.systemDefault())
                .toInstant();
        Instant expiraEn = programada.plus(MARGEN_DESPUES_PROGRAMADA);
        Instant minimo = ahora.plus(MARGEN_VIGENCIA_MINIMO);
        if (expiraEn.isBefore(minimo)) {
            expiraEn = minimo;
        }

        byte[] nonceBytes = new byte[6];
        random.nextBytes(nonceBytes);
        String nonce = B64_ENC.encodeToString(nonceBytes);
        String cargaPlana = visita.id() + "|" + expiraEn.getEpochSecond() + "|" + nonce;
        String cargaB64 = B64_ENC.encodeToString(cargaPlana.getBytes(StandardCharsets.UTF_8));
        String firmaB64 = B64_ENC.encodeToString(firmar(PREFIJO + "." + cargaB64));
        String token = PREFIJO + "." + cargaB64 + "." + firmaB64;

        LocalDateTime expiracionLocal = LocalDateTime.ofInstant(expiraEn, ZoneId.systemDefault());
        return new CredencialQr(visita.id(), token, expiracionLocal);
    }

    public CargaQrValidada validarToken(String tokenCrudo) {
        if (tokenCrudo == null || tokenCrudo.isBlank()) {
            throw new IllegalArgumentException("El código QR está vacío.");
        }
        String token = tokenCrudo.trim();
        if (token.length() > 160) {
            throw new IllegalArgumentException("El formato del código QR no corresponde a SICA.");
        }
        String[] partes = token.split("\\.", -1);
        if (partes.length != 3 || !PREFIJO.equals(partes[0])) {
            throw new IllegalArgumentException("El formato del código QR no corresponde a SICA.");
        }

        byte[] firmaRecibida;
        String cargaPlana;
        try {
            firmaRecibida = B64_DEC.decode(partes[2]);
            cargaPlana = new String(B64_DEC.decode(partes[1]), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException exception) {
            throw new SecurityException("El código QR es inválido o está dañado.");
        }

        byte[] firmaEsperada = firmar(partes[0] + "." + partes[1]);
        if (!MessageDigest.isEqual(firmaEsperada, firmaRecibida)
                || !B64_ENC.encodeToString(firmaRecibida).equals(partes[2])) {
            throw new SecurityException("El código QR es inválido o fue manipulado.");
        }

        String[] campos = cargaPlana.split("\\|");
        if (campos.length != 3) {
            throw new SecurityException("El contenido del código QR no es válido.");
        }
        int visitaId;
        long expEpoch;
        try {
            visitaId = Integer.parseInt(campos[0]);
            expEpoch = Long.parseLong(campos[1]);
        } catch (NumberFormatException exception) {
            throw new SecurityException("El contenido del código QR fue alterado.");
        }
        if (visitaId <= 0) {
            throw new SecurityException("El identificador de visita en el código QR no es válido.");
        }

        Instant expiraEn = Instant.ofEpochSecond(expEpoch);
        if (!clock.instant().isBefore(expiraEn)) {
            throw new IllegalStateException(
                    "El código QR ha expirado. Solicita una nueva credencial o verifica por documento.");
        }
        return new CargaQrValidada(
                visitaId,
                LocalDateTime.ofInstant(expiraEn, ZoneId.systemDefault()),
                campos[2]);
    }

    private byte[] firmar(String mensaje) {
        try {
            Mac mac = Mac.getInstance(ALGORITMO_HMAC);
            mac.init(new SecretKeySpec(claveSecreta, ALGORITMO_HMAC));
            byte[] completa = mac.doFinal(mensaje.getBytes(StandardCharsets.UTF_8));
            byte[] truncada = new byte[BYTES_FIRMA];
            System.arraycopy(completa, 0, truncada, 0, BYTES_FIRMA);
            return truncada;
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("No se pudo calcular la firma del código QR.", exception);
        }
    }

    private static ClaveResuelta resolverClaveDesdeEntorno() {
        String env = System.getenv("SICA_QR_SECRET");
        if (env != null && env.trim().length() >= 16) {
            return new ClaveResuelta(env.trim().getBytes(StandardCharsets.UTF_8), true);
        }
        byte[] efimera = new byte[32];
        new SecureRandom().nextBytes(efimera);
        return new ClaveResuelta(efimera, false);
    }

    private record ClaveResuelta(byte[] bytes, boolean persistente) {}

    public record CredencialQr(int visitaId, String token, LocalDateTime expiraEn) {
        @Override
        public String toString() {
            return "CredencialQr[visitaId=" + visitaId + ", expiraEn=" + expiraEn + "]";
        }
    }

    public record CargaQrValidada(int visitaId, LocalDateTime expiraEn, String nonce) {}
}
