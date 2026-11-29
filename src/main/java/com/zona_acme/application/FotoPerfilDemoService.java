package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.FotoPerfilRepository;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** Asocia recursos empaquetados a personas sintéticas, usando su documento como identificador estable. */
public final class FotoPerfilDemoService {
    private static final Pattern DOCUMENTO_DEMO = Pattern.compile(
            "ACM-(?:(?:TRAB|VIS|HIST|SIM)-[0-9]{3}|6M-[TI][0-9]{3})");
    private static final String PREFIJO = "classpath:";
    private static final Pattern AVATAR = Pattern.compile("classpath:/avatars/avatar-(0[1-9]|1[0-9]|2[0-4])\\.png");
    private final PersonaService personas;
    private final AutorizacionService autorizacion;
    private final FotoPerfilRepository fotos;

    public FotoPerfilDemoService(PersonaService personas, AutorizacionService autorizacion, FotoPerfilRepository fotos) {
        this.personas = Objects.requireNonNull(personas);
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.fotos = Objects.requireNonNull(fotos);
    }

    public boolean asociarAvatar(Usuario actor, String documento, String referencia) {
        autorizacion.exigirPermiso(actor, "actualizar_persona");
        if (documento == null || !DOCUMENTO_DEMO.matcher(documento.trim()).matches()) {
            throw new IllegalArgumentException("El documento debe identificar un registro de demostración.");
        }
        String recurso = resolverRecurso(referencia)
                .orElseThrow(() -> new IllegalArgumentException("El avatar local no está disponible."));
        var persona = personas.buscarPorDocumentoIdentidad(actor, documento);
        var evento = new BitacoraAuditoria(null, UsuarioReferencia.desdeUsuario(actor), LocalDateTime.now(),
                "ASOCIACION_AVATAR_DEMO", "personas", persona.id(), "Avatar de demostración: " + recurso);
        return fotos.asociarSiFalta(persona.id(), persona.documentoIdentidad(), PREFIJO + recurso, evento);
    }

    public static Optional<String> resolverRecurso(String referencia) {
        String normalizada = referencia == null ? "" : referencia.trim();
        if (!AVATAR.matcher(normalizada).matches()) {
            return Optional.empty();
        }
        String recurso = normalizada.substring(PREFIJO.length());
        return Optional.ofNullable(FotoPerfilDemoService.class.getResource(recurso)).map(url -> recurso);
    }
}
