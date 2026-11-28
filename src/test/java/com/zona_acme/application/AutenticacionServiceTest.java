package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class AutenticacionServiceTest {
    private static final String PASSWORD = "SicaDemo2026!";
    private static final String HASH =
            "$2a$12$yDwB4KjxXrDW/Udj9IswwOWRw9sj.2feGWKHO9gTzZ2tw/nLUv7J2";

    @Test
    void autenticaYRegistraElIntentoExitosoSinGuardarLaContrasena() {
        Usuario usuario = usuario(true);
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        AutenticacionService service = servicio(Optional.of(usuario), auditoria);

        Usuario autenticado = service.autenticar(usuario.email(), PASSWORD);

        assertSame(usuario, autenticado);
        assertEquals(1, auditoria.registros.size());
        assertEquals("LOGIN_EXITOSO", auditoria.registros.get(0).accionRealizada());
        assertFalse(auditoria.registros.get(0).detalles().contains(PASSWORD));
        assertFalse(usuario.toString().contains(HASH));
    }

    @Test
    void rechazaContrasenaIncorrectaYRegistraElIntentoFallido() {
        Usuario usuario = usuario(true);
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        AutenticacionService service = servicio(Optional.of(usuario), auditoria);

        assertThrows(SecurityException.class, () -> service.autenticar(usuario.email(), "incorrecta"));

        assertEquals("LOGIN_FALLIDO", auditoria.registros.get(0).accionRealizada());
        assertEquals(
                UsuarioReferencia.desdeUsuario(usuario),
                auditoria.registros.get(0).usuario());
    }

    @Test
    void registraIntentoFallidoCuandoElUsuarioNoExiste() {
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        AutenticacionService service = servicio(Optional.empty(), auditoria);

        assertThrows(
                SecurityException.class,
                () -> service.autenticar("desconocido@sica.local", PASSWORD));

        assertEquals("LOGIN_FALLIDO", auditoria.registros.get(0).accionRealizada());
        assertTrue(auditoria.registros.get(0).usuario() == null);
    }

    @Test
    void rechazaUsuariosInactivosYRegistraElIntentoFallido() {
        Usuario usuario = usuario(false);
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        AutenticacionService service = servicio(Optional.of(usuario), auditoria);

        assertThrows(SecurityException.class, () -> service.autenticar(usuario.email(), PASSWORD));

        assertEquals("LOGIN_FALLIDO", auditoria.registros.get(0).accionRealizada());
    }

    private AutenticacionService servicio(
            Optional<Usuario> usuario, RepositorioAuditoriaFalso auditoria) {
        UsuarioRepository usuarios = new RepositorioUsuariosFalso(usuario);
        Clock clock = Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC);
        return new AutenticacionService(usuarios, auditoria, clock);
    }

    private Usuario usuario(boolean activo) {
        return new Usuario(
                7,
                "Guarda de prueba",
                "guarda@sica.local",
                HASH,
                new Rol(3, "Guarda de Seguridad"),
                activo);
    }

    private static final class RepositorioUsuariosFalso implements UsuarioRepository {
        private final Optional<Usuario> usuario;

        private RepositorioUsuariosFalso(Optional<Usuario> usuario) {
            this.usuario = usuario;
        }

        @Override
        public Optional<Usuario> buscarPorId(int id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<UsuarioReferencia> buscarReferenciaPorId(int id) {
            return usuario.filter(value -> value.id() == id)
                    .map(UsuarioReferencia::desdeUsuario);
        }

        @Override
        public Optional<Usuario> buscarPorEmail(String email) {
            return usuario.filter(value -> value.email().equals(email));
        }

        @Override
        public List<Usuario> buscarTodos() {
            throw new UnsupportedOperationException();
        }

        @Override
        public Usuario guardar(Usuario usuario) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Usuario guardarConAuditoria(
                Usuario usuario, BitacoraAuditoria eventoAuditoria) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void eliminar(int id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class RepositorioAuditoriaFalso implements BitacoraAuditoriaRepository {
        private final List<BitacoraAuditoria> registros = new ArrayList<>();

        @Override
        public Optional<BitacoraAuditoria> buscarPorId(long id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarPorUsuarioId(int usuarioId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarEntreFechas(
                java.time.LocalDateTime desde, java.time.LocalDateTime hasta) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<BitacoraAuditoria> buscarTodos() {
            return List.copyOf(registros);
        }

        @Override
        public BitacoraAuditoria registrar(BitacoraAuditoria registro) {
            registros.add(registro);
            return registro;
        }
    }
}
