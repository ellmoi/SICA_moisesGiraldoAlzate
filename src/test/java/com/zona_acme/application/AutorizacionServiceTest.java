package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.PermisoRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AutorizacionServiceTest {
    @Test
    void permiteLaOperacionCuandoElRolTieneElPermiso() {
        AutorizacionService service = new AutorizacionService(
                new RepositorioPermisosFalso(List.of(new Permiso(1, "check_in", null))),
                new RepositorioAutorizacionUsuariosFalso());

        assertDoesNotThrow(() -> service.exigirPermiso(usuario(true), "check_in"));
    }

    @Test
    void deniegaLaOperacionCuandoElRolNoTieneElPermiso() {
        AutorizacionService service = new AutorizacionService(
                new RepositorioPermisosFalso(List.of()),
                new RepositorioAutorizacionUsuariosFalso());

        SecurityException exception = assertThrows(
                SecurityException.class,
                () -> service.exigirPermiso(usuario(true), "check_in"));

        assertTrue(exception.getMessage().contains("check_in"));
    }

    @Test
    void deniegaLaOperacionParaUnUsuarioInactivo() {
        AutorizacionService service = new AutorizacionService(
                new RepositorioPermisosFalso(List.of(new Permiso(1, "check_in", null))),
                new RepositorioAutorizacionUsuariosFalso());

        assertThrows(SecurityException.class, () -> service.exigirPermiso(usuario(false), "check_in"));
    }

    @Test
    void deniegaLaOperacionCuandoNoHayUsuarioAutenticado() {
        AutorizacionService service = new AutorizacionService(
                new RepositorioPermisosFalso(List.of()),
                new RepositorioAutorizacionUsuariosFalso());

        assertThrows(SecurityException.class, () -> service.exigirPermiso(null, "check_in"));
    }

    @Test
    void obtienePermisosDelRolComoConjuntoInmutable() {
        AutorizacionService service = new AutorizacionService(
                new RepositorioPermisosFalso(List.of(
                        new Permiso(1, "check_in", null),
                        new Permiso(2, "consultar_persona", null))),
                new RepositorioAutorizacionUsuariosFalso());

        Set<String> permisos = service.permisosDe(usuario(true));

        assertEquals(Set.of("check_in", "consultar_persona"), permisos);
        assertThrows(UnsupportedOperationException.class, () -> permisos.add("crear_usuario"));
    }

    @Test
    void deniegaPermisosSiLaCuentaFueDesactivadaEnLaBaseDeDatos() {
        RepositorioAutorizacionUsuariosFalso usuarios = new RepositorioAutorizacionUsuariosFalso();
        usuarios.guardar(new UsuarioReferencia(
                7,
                "Guarda de prueba",
                "guarda@sica.local",
                new Rol(3, "Guarda de Seguridad"),
                false));
        AutorizacionService service = new AutorizacionService(
                new RepositorioPermisosFalso(List.of(new Permiso(1, "check_in", null))),
                usuarios);

        assertThrows(
                SecurityException.class,
                () -> service.exigirPermiso(usuario(true), "check_in"));
    }

    private Usuario usuario(boolean activo) {
        return new Usuario(
                7,
                "Guarda de prueba",
                "guarda@sica.local",
                "hash-no-utilizado-en-esta-prueba",
                new Rol(3, "Guarda de Seguridad"),
                activo);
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
}
