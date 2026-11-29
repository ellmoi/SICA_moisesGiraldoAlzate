package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mindrot.jbcrypt.BCrypt;

class UsuarioServiceTest {
    private static final String PASSWORD = "ClaveSegura2026!";

    @Test
    void expedienteDeUsuarioDevuelveUnaReferenciaYExigeConsultarUsuario() {
        var usuarios = new RepositorioUsuariosFalso();
        var auditoria = new RepositorioAuditoriaFalso();
        Usuario guardado = usuarios.guardar(new Usuario(7, "Cuenta demo", "perfil@sica.local",
                "hash-reservado", new Rol(3, "Guarda de Seguridad"), false));

        var expediente = servicio(usuarios, auditoria, List.of("consultar_usuario"))
                .consultarExpediente(actor(), guardado.id());
        assertEquals(UsuarioReferencia.desdeUsuario(guardado), expediente.cuenta());
        assertFalse(expediente.toString().contains("hash-reservado"));
        assertThrows(SecurityException.class,
                () -> servicio(usuarios, auditoria, List.of()).consultarExpediente(actor(), guardado.id()));
    }

    @Test
    void creaUsuarioConHashYAuditaSinGuardarLaContrasena() {
        RepositorioUsuariosFalso usuarios = new RepositorioUsuariosFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        UsuarioService service = servicio(usuarios, auditoria, List.of("crear_usuario"));

        Usuario creado = service.crear(
                actor(),
                "Guarda Nuevo",
                "guarda.nuevo@sica.local",
                PASSWORD,
                new Rol(3, "Guarda de Seguridad"));

        assertTrue(BCrypt.checkpw(PASSWORD, creado.passwordHash()));
        assertFalse(creado.passwordHash().equals(PASSWORD));
        assertEquals("CREACION_USUARIO", auditoria.registros.get(0).accionRealizada());
        assertFalse(auditoria.registros.get(0).detalles().contains(PASSWORD));
        assertFalse(auditoria.registros.get(0).detalles().contains(creado.passwordHash()));
    }

    @Test
    void deniegaLaCreacionSinPermiso() {
        RepositorioUsuariosFalso usuarios = new RepositorioUsuariosFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        UsuarioService service = servicio(usuarios, auditoria, List.of());

        assertThrows(
                SecurityException.class,
                () -> service.crear(
                        actor(),
                        "Guarda Nuevo",
                        "guarda.nuevo@sica.local",
                        PASSWORD,
                        new Rol(3, "Guarda de Seguridad")));

        assertTrue(usuarios.usuarios.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void conservaElHashSiLaActualizacionNoCambiaLaContrasena() {
        RepositorioUsuariosFalso usuarios = new RepositorioUsuariosFalso();
        Usuario existente = new Usuario(
                7,
                "Guarda Antiguo",
                "guarda@sica.local",
                BCrypt.hashpw(PASSWORD, BCrypt.gensalt(4)),
                new Rol(3, "Guarda de Seguridad"),
                true);
        usuarios.guardar(existente);
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        UsuarioService service = servicio(usuarios, auditoria, List.of("actualizar_usuario"));

        Usuario actualizado = service.actualizar(
                actor(),
                existente.id(),
                "Guarda Actualizado",
                existente.email(),
                existente.rol(),
                true,
                null);

        assertEquals(existente.passwordHash(), actualizado.passwordHash());
        assertEquals("ACTUALIZACION_USUARIO", auditoria.registros.get(0).accionRealizada());
    }

    @Test
    void rechazaContrasenasCortasAntesDePersistir() {
        RepositorioUsuariosFalso usuarios = new RepositorioUsuariosFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        UsuarioService service = servicio(usuarios, auditoria, List.of("crear_usuario"));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.crear(
                        actor(),
                        "Guarda Nuevo",
                        "guarda.nuevo@sica.local",
                        "corta",
                        new Rol(3, "Guarda de Seguridad")));

        assertTrue(usuarios.usuarios.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    @Test
    void noPermiteEliminarLaCuentaAutenticada() {
        RepositorioUsuariosFalso usuarios = new RepositorioUsuariosFalso();
        usuarios.guardar(actor());
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        UsuarioService service = servicio(usuarios, auditoria, List.of("eliminar_usuario"));

        assertThrows(
                IllegalArgumentException.class,
                () -> service.eliminar(actor(), actor().id()));

        assertEquals(1, usuarios.usuarios.size());
        assertTrue(auditoria.registros.isEmpty());
    }

    private UsuarioService servicio(
            RepositorioUsuariosFalso usuarios,
            RepositorioAuditoriaFalso auditoria,
            List<String> nombresPermisos) {
        List<Permiso> permisos = nombresPermisos.stream()
                .map(nombre -> new Permiso(null, nombre, null))
                .toList();
        AutorizacionService autorizacion =
                new AutorizacionService(
                        new RepositorioPermisosFalso(permisos),
                        new RepositorioAutorizacionUsuariosFalso());
        Clock clock = Clock.fixed(Instant.parse("2026-01-02T03:04:05Z"), ZoneOffset.UTC);
        usuarios.auditoria = auditoria;
        return new UsuarioService(usuarios, autorizacion, clock);
    }

    private Usuario actor() {
        return new Usuario(
                1,
                "Superusuario",
                "admin@sica.local",
                "hash-no-utilizado-en-esta-prueba",
                new Rol(1, "Superusuario"),
                true);
    }

    private static final class RepositorioUsuariosFalso implements UsuarioRepository {
        private final List<Usuario> usuarios = new ArrayList<>();
        private RepositorioAuditoriaFalso auditoria;

        @Override
        public Optional<Usuario> buscarPorId(int id) {
            return usuarios.stream().filter(usuario -> usuario.id() == id).findFirst();
        }

        @Override
        public Optional<UsuarioReferencia> buscarReferenciaPorId(int id) {
            return buscarPorId(id).map(UsuarioReferencia::desdeUsuario);
        }

        @Override
        public Optional<Usuario> buscarPorEmail(String email) {
            return usuarios.stream().filter(usuario -> usuario.email().equals(email)).findFirst();
        }

        @Override
        public List<Usuario> buscarTodos() {
            return List.copyOf(usuarios);
        }

        @Override
        public Usuario guardar(Usuario usuario) {
            Usuario guardado = new Usuario(
                    usuario.id() == null ? usuarios.size() + 1 : usuario.id(),
                    usuario.nombre(),
                    usuario.email(),
                    usuario.passwordHash(),
                    usuario.rol(),
                    usuario.estaActivo());
            usuarios.removeIf(actual -> actual.id().equals(guardado.id()));
            usuarios.add(guardado);
            return guardado;
        }

        @Override
        public Usuario guardarConAuditoria(Usuario usuario, BitacoraAuditoria eventoAuditoria) {
            Usuario guardado = guardar(usuario);
            registrar(eventoAuditoria, guardado.id());
            return guardado;
        }

        @Override
        public void eliminar(int id) {
            usuarios.removeIf(usuario -> usuario.id() == id);
        }

        @Override
        public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
            eliminar(id);
            registrar(eventoAuditoria, id);
        }

        private void registrar(BitacoraAuditoria evento, int usuarioId) {
            auditoria.registrar(new BitacoraAuditoria(
                    null,
                    evento.usuario(),
                    evento.fechaHora(),
                    evento.accionRealizada(),
                    "usuarios",
                    usuarioId,
                    evento.detalles()));
        }
    }

    private static final class RepositorioPermisosFalso implements PermisoRepository {
        private final List<Permiso> permisos;

        private RepositorioPermisosFalso(List<Permiso> permisos) {
            this.permisos = List.copyOf(permisos);
        }

        @Override
        public Optional<Permiso> buscarPorId(int id) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Optional<Permiso> buscarPorNombre(String nombre) {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Permiso> buscarTodos() {
            throw new UnsupportedOperationException();
        }

        @Override
        public List<Permiso> buscarPorRolId(int rolId) {
            return permisos;
        }

        @Override
        public Permiso guardar(Permiso permiso) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void asignarARol(int rolId, int permisoId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void revocarDeRol(int rolId, int permisoId) {
            throw new UnsupportedOperationException();
        }

        @Override
        public void eliminar(int id) {
            throw new UnsupportedOperationException();
        }
    }

    private static final class RepositorioAuditoriaFalso
            implements BitacoraAuditoriaRepository {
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
