package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.UsuarioRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.mindrot.jbcrypt.BCrypt;

/** Gestiona las cuentas, sus roles, el estado activo y el hash de contraseña. */
public final class UsuarioService {
    private static final int BCRYPT_COST = 12;
    private static final int MIN_PASSWORD_LENGTH = 12;
    private static final int MAX_BCRYPT_BYTES = 72;
    private final UsuarioRepository usuarioRepository;
    private final AutorizacionService autorizacionService;
    private final Clock clock;

    public UsuarioService(
            UsuarioRepository usuarioRepository, AutorizacionService autorizacionService) {
        this(
                usuarioRepository,
                autorizacionService,
                Clock.systemDefaultZone());
    }

    UsuarioService(
            UsuarioRepository usuarioRepository,
            AutorizacionService autorizacionService,
            Clock clock) {
        this.usuarioRepository = Objects.requireNonNull(usuarioRepository);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.clock = Objects.requireNonNull(clock);
    }

    public Usuario crear(Usuario actor, String nombre, String email, String contrasena, Rol rol) {
        autorizacionService.exigirPermiso(actor, "crear_usuario");
        validarContrasena(contrasena);
        validarRolPersistido(rol);

        Usuario nuevo = new Usuario(
                null,
                nombre,
                email,
                BCrypt.hashpw(contrasena, BCrypt.gensalt(BCRYPT_COST)),
                rol,
                true);
        return usuarioRepository.guardarConAuditoria(
                nuevo, crearEventoAuditoria(actor, "CREACION_USUARIO", nuevo));
    }

    public Usuario actualizar(
            Usuario actor,
            int usuarioId,
            String nombre,
            String email,
            Rol rol,
            boolean activo,
            String nuevaContrasena) {
        autorizacionService.exigirPermiso(actor, "actualizar_usuario");
        Usuario actual = usuarioRepository.buscarPorId(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el usuario con id " + usuarioId + "."));
        validarRolPersistido(rol);

        String passwordHash = actual.passwordHash();
        if (nuevaContrasena != null) {
            validarContrasena(nuevaContrasena);
            passwordHash = BCrypt.hashpw(nuevaContrasena, BCrypt.gensalt(BCRYPT_COST));
        }

        Usuario actualizado = new Usuario(
                actual.id(), nombre, email, passwordHash, rol, activo);
        return usuarioRepository.guardarConAuditoria(
                actualizado, crearEventoAuditoria(actor, "ACTUALIZACION_USUARIO", actualizado));
    }

    public void eliminar(Usuario actor, int usuarioId) {
        autorizacionService.exigirPermiso(actor, "eliminar_usuario");
        if (actor.id() != null && actor.id() == usuarioId) {
            throw new IllegalArgumentException(
                    "No puedes eliminar la cuenta con la que iniciaste sesion.");
        }
        Usuario usuario = usuarioRepository.buscarPorId(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el usuario con id " + usuarioId + "."));
        usuarioRepository.eliminarConAuditoria(
                usuarioId, crearEventoAuditoria(actor, "ELIMINACION_USUARIO", usuario));
    }

    public Usuario buscarPorId(Usuario actor, int usuarioId) {
        autorizacionService.exigirPermiso(actor, "consultar_usuario");
        return usuarioRepository.buscarPorId(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el usuario con id " + usuarioId + "."));
    }

    public List<Usuario> buscarTodos(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_usuario");
        return usuarioRepository.buscarTodos();
    }

    public ExpedienteUsuario consultarExpediente(Usuario actor, int usuarioId) {
        autorizacionService.exigirPermiso(actor, "consultar_usuario");
        if (usuarioId <= 0) {
            throw new IllegalArgumentException("El id del usuario debe ser positivo.");
        }
        UsuarioReferencia cuenta = usuarioRepository.buscarReferenciaPorId(usuarioId)
                .orElseThrow(() -> new IllegalArgumentException("No existe el usuario con id " + usuarioId + "."));
        return new ExpedienteUsuario(cuenta,
                autorizacionService.consultarPermisosAsignados(actor, cuenta.rol().id()));
    }

    public record ExpedienteUsuario(UsuarioReferencia cuenta, Set<String> permisosAsignadosAlRol) {
        public ExpedienteUsuario {
            permisosAsignadosAlRol = Set.copyOf(permisosAsignadosAlRol);
        }
    }

    private void validarContrasena(String contrasena) {
        if (contrasena == null || contrasena.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalArgumentException(
                    "La contrasena debe tener al menos " + MIN_PASSWORD_LENGTH + " caracteres.");
        }
        if (contrasena.getBytes(StandardCharsets.UTF_8).length > MAX_BCRYPT_BYTES) {
            throw new IllegalArgumentException(
                    "La contrasena excede el limite de bytes compatible con BCrypt.");
        }
    }

    private void validarRolPersistido(Rol rol) {
        if (rol == null || rol.id() == null || rol.id() <= 0) {
            throw new IllegalArgumentException("El usuario debe tener un rol previamente guardado.");
        }
    }

    private BitacoraAuditoria crearEventoAuditoria(
            Usuario actor, String accion, Usuario usuario) {
        return new BitacoraAuditoria(
                null,
                UsuarioReferencia.desdeUsuario(actor),
                LocalDateTime.now(clock),
                accion,
                "usuarios",
                usuario.id(),
                "Usuario: " + usuario.email());
    }
}
