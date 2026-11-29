package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.PersonaRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;
import com.zona_acme.domain.repository.DocumentoPersonaDuplicadoException;

/** Gestiona las fichas de personas y valida los cambios del estado de acceso. */
public final class PersonaService {
    private final PersonaRepository personaRepository;
    private final AutorizacionService autorizacionService;
    private final Clock clock;

    public PersonaService(
            PersonaRepository personaRepository, AutorizacionService autorizacionService) {
        this(
                personaRepository,
                autorizacionService,
                Clock.systemDefaultZone());
    }

    PersonaService(
            PersonaRepository personaRepository,
            AutorizacionService autorizacionService,
            Clock clock) {
        this.personaRepository = Objects.requireNonNull(personaRepository);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.clock = Objects.requireNonNull(clock);
    }

    public Persona crear(Usuario actor, Persona persona) {
        autorizacionService.exigirPermiso(actor, "crear_persona");
        Objects.requireNonNull(persona, "La persona es obligatoria.");
        if (persona.id() != null) {
            throw new IllegalArgumentException("La persona nueva no debe tener un id asignado.");
        }
        if (persona.estadoAcceso() == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO) {
            exigirPermisoCambioEstado(actor, persona.estadoAcceso());
        }

        return personaRepository.guardarConAuditoria(
                persona,
                List.of(crearEventoAuditoria(actor, "CREACION_PERSONA", persona)));
    }

    /** Conserva la ficha existente y solicita datos nuevos solo si el documento no está registrado. */
    public Persona resolverInvitadoParaVisita(Usuario actor, String documento, Supplier<Persona> fichaNueva) {
        autorizacionService.exigirPermiso(actor, "registrar_visita");
        autorizacionService.exigirPermiso(actor, "consultar_persona");
        if (documento == null || documento.isBlank()) {
            throw new IllegalArgumentException("El documento de identidad es obligatorio.");
        }
        String clave = documento.trim();
        return personaRepository.buscarPorDocumentoIdentidad(clave)
                .map(PersonaService::validarInvitadoParaVisita)
                .orElseGet(() -> {
                    Persona nueva = validarInvitadoParaVisita(Objects.requireNonNull(fichaNueva.get()));
                    if (!clave.equals(nueva.documentoIdentidad())) {
                        throw new IllegalArgumentException("La ficha nueva debe usar el documento consultado.");
                    }
                    try {
                        return crear(actor, nueva);
                    } catch (DocumentoPersonaDuplicadoException conflicto) {
                        return personaRepository.buscarPorDocumentoIdentidad(clave)
                                .map(PersonaService::validarInvitadoParaVisita)
                                .orElseThrow(() -> conflicto);
                    }
                });
    }

    private static Persona validarInvitadoParaVisita(Persona persona) {
        if (persona.tipoPersona() != Persona.TipoPersona.INVITADO) {
            throw new IllegalArgumentException("El documento ya corresponde a un trabajador. Use su flujo de acceso.");
        }
        if (persona.estadoAcceso() != Persona.EstadoAcceso.ACTIVO) {
            throw new SecurityException("La persona tiene una prohibición de ingreso vigente.");
        }
        return persona;
    }

    public Persona actualizar(Usuario actor, Persona persona) {
        autorizacionService.exigirPermiso(actor, "actualizar_persona");
        Objects.requireNonNull(persona, "La persona es obligatoria.");
        if (persona.id() == null) {
            throw new IllegalArgumentException("La persona que se actualiza debe tener un id.");
        }

        Persona actual = personaRepository.buscarPorId(persona.id())
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la persona con id " + persona.id() + "."));
        if (actual.estadoAcceso() != persona.estadoAcceso()) {
            exigirPermisoCambioEstado(actor, persona.estadoAcceso());
        }

        List<BitacoraAuditoria> eventos = actual.estadoAcceso() != persona.estadoAcceso()
                ? List.of(
                        crearEventoAuditoria(actor, "ACTUALIZACION_PERSONA", persona),
                        crearEventoAuditoria(actor, "CAMBIO_ESTADO_ACCESO", persona))
                : List.of(crearEventoAuditoria(actor, "ACTUALIZACION_PERSONA", persona));
        return personaRepository.guardarConAuditoria(persona, eventos);
    }

    public void eliminar(Usuario actor, int personaId) {
        autorizacionService.exigirPermiso(actor, "eliminar_persona");
        Persona persona = personaRepository.buscarPorId(personaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la persona con id " + personaId + "."));
        personaRepository.eliminarConAuditoria(
                personaId, crearEventoAuditoria(actor, "ELIMINACION_PERSONA", persona));
    }

    public Persona buscarPorId(Usuario actor, int personaId) {
        autorizacionService.exigirPermiso(actor, "consultar_persona");
        return personaRepository.buscarPorId(personaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la persona con id " + personaId + "."));
    }

    public Persona buscarPorDocumentoIdentidad(Usuario actor, String documentoIdentidad) {
        autorizacionService.exigirPermiso(actor, "consultar_persona");
        if (documentoIdentidad == null || documentoIdentidad.isBlank()) {
            throw new IllegalArgumentException("El documento de identidad es obligatorio.");
        }
        return personaRepository.buscarPorDocumentoIdentidad(documentoIdentidad.trim())
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe una persona con ese documento de identidad."));
    }

    public List<Persona> buscarTodas(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_persona");
        return personaRepository.buscarTodos();
    }

    public Persona cambiarEstadoAcceso(
            Usuario actor, int personaId, Persona.EstadoAcceso nuevoEstado) {
        exigirPermisoCambioEstado(actor, nuevoEstado);
        Persona persona = personaRepository.buscarPorId(personaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la persona con id " + personaId + "."));
        if (persona.estadoAcceso() == nuevoEstado) {
            return persona;
        }

        Persona actualizada = new Persona(
                persona.id(),
                persona.nombre(),
                persona.documentoIdentidad(),
                persona.empresa(),
                persona.tipoPersona(),
                nuevoEstado,
                persona.urlFoto());
        return personaRepository.guardarConAuditoria(
                actualizada,
                List.of(crearEventoAuditoria(actor, "CAMBIO_ESTADO_ACCESO", actualizada)));
    }

    private void exigirPermisoCambioEstado(Usuario actor, Persona.EstadoAcceso estado) {
        Objects.requireNonNull(estado, "El nuevo estado de acceso es obligatorio.");
        String permiso = estado == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO
                ? "bloquear_persona"
                : "cambiar_estado_acceso";
        autorizacionService.exigirPermiso(actor, permiso);
    }

    private BitacoraAuditoria crearEventoAuditoria(
            Usuario actor, String accion, Persona persona) {
        return new BitacoraAuditoria(
                null,
                UsuarioReferencia.desdeUsuario(actor),
                LocalDateTime.now(clock),
                accion,
                "personas",
                persona.id(),
                "Persona: " + persona.documentoIdentidad());
    }
}
