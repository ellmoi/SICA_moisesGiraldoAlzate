package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.mindrot.jbcrypt.BCrypt;

/** Comprueba la cuenta y su contraseña con BCrypt y registra el resultado en auditoría. */
public final class AutenticacionService {
    private final UsuarioRepository usuarioRepository;
    private final BitacoraAuditoriaRepository bitacoraRepository;
    private final Clock clock;

    public AutenticacionService(
            UsuarioRepository usuarioRepository,
            BitacoraAuditoriaRepository bitacoraRepository) {
        this(usuarioRepository, bitacoraRepository, Clock.systemDefaultZone());
    }

    AutenticacionService(
            UsuarioRepository usuarioRepository,
            BitacoraAuditoriaRepository bitacoraRepository,
            Clock clock) {
        this.usuarioRepository = Objects.requireNonNull(usuarioRepository);
        this.bitacoraRepository = Objects.requireNonNull(bitacoraRepository);
        this.clock = Objects.requireNonNull(clock);
    }

    public Usuario autenticar(String email, String contrasena) {
        Optional<Usuario> usuarioEncontrado = buscarUsuario(email);
        if (usuarioEncontrado.isEmpty()) {
            registrarIntento(null, "LOGIN_FALLIDO", email);
            throw new SecurityException("Credenciales invalidas.");
        }

        Usuario usuario = usuarioEncontrado.get();
        if (!usuario.estaActivo() || contrasena == null
                || !BCrypt.checkpw(contrasena, usuario.passwordHash())) {
            registrarIntento(usuario, "LOGIN_FALLIDO", email);
            throw new SecurityException("Credenciales invalidas.");
        }

        registrarIntento(usuario, "LOGIN_EXITOSO", email);
        return usuario;
    }

    /** Lista cuentas demo persistidas y activas del rol, sin devolver secretos ni hashes. */
    public List<UsuarioReferencia> cuentasDemostracion(CredencialesDemostracion demo, String rol) {
        return demo.correosConfigurados(rol).stream()
                .flatMap(email -> buscarCuentaDemoActiva(rol, email).stream())
                .map(UsuarioReferencia::desdeUsuario)
                .toList();
    }

    /** Verifica la precarga fuera del hilo visual. El ingreso sigue llamando a autenticar. */
    public Optional<CredencialesDemostracion.Credencial> precargarDemostracion(
            CredencialesDemostracion demo, String rol, String email) {
        return demo.paraCuenta(rol, email)
                .filter(credencial -> buscarCuentaDemoActiva(rol, email)
                        .filter(usuario -> BCrypt.checkpw(credencial.contrasena(), usuario.passwordHash()))
                        .isPresent());
    }

    private Optional<Usuario> buscarCuentaDemoActiva(String rol, String email) {
        return usuarioRepository.buscarPorEmail(email)
                .filter(usuario -> usuario.estaActivo() && rol.equals(usuario.rol().nombre()));
    }

    private Optional<Usuario> buscarUsuario(String email) {
        if (email == null || email.isBlank()) {
            return Optional.empty();
        }
        return usuarioRepository.buscarPorEmail(email.trim());
    }

    private void registrarIntento(Usuario usuario, String accion, String email) {
        Integer registroAfectado = usuario == null ? null : usuario.id();
        BitacoraAuditoria evento = new BitacoraAuditoria(
                null,
                usuario == null ? null : UsuarioReferencia.desdeUsuario(usuario),
                LocalDateTime.now(clock),
                accion,
                "usuarios",
                registroAfectado,
                "Intento de inicio de sesion para la cuenta: " + normalizarEmail(email));
        bitacoraRepository.registrar(evento);
    }

    private String normalizarEmail(String email) {
        if (email == null || email.isBlank()) {
            return "no proporcionada";
        }

        String seguro = email.replaceAll("[\\r\\n\\t]", " ").trim();
        return seguro.length() <= 100 ? seguro : seguro.substring(0, 100);
    }
}
