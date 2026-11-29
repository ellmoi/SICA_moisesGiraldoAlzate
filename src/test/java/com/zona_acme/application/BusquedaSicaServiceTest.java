package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.BusquedaSicaRepository;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Categoria;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Resultado;
import com.zona_acme.domain.repository.PermisoRepository;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class BusquedaSicaServiceTest {
    private static final Rol ROL_ADMIN = new Rol(1, "Administrador");
    private static final Rol ROL_GUARDA = new Rol(3, "Guarda de Seguridad");
    private static final Rol ROL_FUNCIONARIO = new Rol(4, "Funcionario de Empresa");

    private static final Usuario ADMIN = new Usuario(
            1, "Admin", "admin@sica.local", "hash", ROL_ADMIN, true);
    private static final Usuario GUARDA = new Usuario(
            3, "Guarda", "guarda@sica.local", "hash", ROL_GUARDA, true);
    private static final Usuario FUNCIONARIO = new Usuario(
            4, "Funcionario", "funcionario@sica.local", "hash", ROL_FUNCIONARIO, true);

    private static AutorizacionService crearAutorizacion() {
        RepositorioAutorizacionUsuariosFalso usuarios = new RepositorioAutorizacionUsuariosFalso();
        usuarios.guardar(new UsuarioReferencia(1, "Admin", "admin@sica.local", ROL_ADMIN, true));
        usuarios.guardar(new UsuarioReferencia(3, "Guarda", "guarda@sica.local", ROL_GUARDA, true));
        usuarios.guardar(new UsuarioReferencia(4, "Funcionario", "funcionario@sica.local", ROL_FUNCIONARIO, true));

        Map<Integer, List<Permiso>> porRol = Map.of(
                1, List.of(
                        new Permiso(1, "consultar_persona", null),
                        new Permiso(2, "consultar_empresa", null),
                        new Permiso(3, "consultar_usuario", null),
                        new Permiso(4, "consultar_visita", null),
                        new Permiso(5, "aprobar_visita", null),
                        new Permiso(6, "consultar_incidente", null)),
                3, List.of(
                        new Permiso(1, "consultar_persona", null),
                        new Permiso(4, "consultar_visita", null)),
                4, List.of(
                        new Permiso(1, "consultar_persona", null),
                        new Permiso(4, "consultar_visita", null),
                        new Permiso(5, "aprobar_visita", null)));
        PermisoRepository permisos = new PermisoRepository() {
            @Override
            public java.util.Optional<Permiso> buscarPorId(int id) {
                return java.util.Optional.empty();
            }

            @Override
            public java.util.Optional<Permiso> buscarPorNombre(String nombre) {
                return java.util.Optional.empty();
            }

            @Override
            public List<Permiso> buscarTodos() {
                return List.of();
            }

            @Override
            public List<Permiso> buscarPorRolId(int rolId) {
                return porRol.getOrDefault(rolId, List.of());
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
        };
        return new AutorizacionService(permisos, usuarios);
    }

    @Test
    void exigePermisoEspecificoAntesDeConsultarRepositorio() {
        AtomicBoolean invocado = new AtomicBoolean(false);
        BusquedaSicaRepository repo = (cat, consulta, anfitrionId, limite, offset) -> {
            invocado.set(true);
            return List.of();
        };
        BusquedaSicaService servicio = new BusquedaSicaService(crearAutorizacion(), repo);

        assertThrows(SecurityException.class, () -> servicio.buscar(GUARDA, Categoria.USUARIOS, "admin", 0, 10));
        assertThrows(SecurityException.class, () -> servicio.buscar(GUARDA, Categoria.EMPRESAS, "acme", 0, 10));
        assertThrows(SecurityException.class, () -> servicio.buscar(GUARDA, Categoria.SOLICITUDES, "andrea", 0, 10));
        assertThrows(SecurityException.class, () -> servicio.buscar(GUARDA, Categoria.INCIDENTES, "puerta", 0, 10));
        assertTrue(!invocado.get(), "No debe consultar el repositorio cuando falta el permiso.");
    }

    @Test
    void aplicaFiltroDeAnfitrionParaFuncionarioYParaSolicitudes() {
        AtomicReference<Integer> anfitrionCapturado = new AtomicReference<>();
        AtomicReference<Integer> offsetCapturado = new AtomicReference<>();
        AtomicReference<Integer> limiteCapturado = new AtomicReference<>();
        BusquedaSicaRepository repo = (cat, consulta, anfitrionId, limite, offset) -> {
            anfitrionCapturado.set(anfitrionId);
            limiteCapturado.set(limite);
            offsetCapturado.set(offset);
            return List.of(new Resultado(cat, 42, "Resultado " + consulta, "Detalle"));
        };
        BusquedaSicaService servicio = new BusquedaSicaService(crearAutorizacion(), repo);

        List<Resultado> resAdminPersonas = servicio.buscar(ADMIN, Categoria.PERSONAS, "  Andrea  ", 2, 15);
        assertEquals(1, resAdminPersonas.size());
        assertNull(anfitrionCapturado.get(), "Administrador consulta sin filtro de anfitrión en PERSONAS.");
        assertEquals(15, limiteCapturado.get());
        assertEquals(30, offsetCapturado.get());

        servicio.buscar(ADMIN, Categoria.SOLICITUDES, "invitado", 0, 10);
        assertEquals(1, anfitrionCapturado.get(), "Categoría SOLICITUDES debe filtrarse por cuenta anfitriona.");

        servicio.buscar(FUNCIONARIO, Categoria.VISITAS, "ABC123", 1, 20);
        assertEquals(4, anfitrionCapturado.get(), "Funcionario de Empresa siempre queda acotado a su ID.");
        assertEquals(20, offsetCapturado.get());
    }

    @Test
    void retornaVacioEnConsultaBlancaYRechazaParametrosInvalidos() {
        AtomicBoolean invocado = new AtomicBoolean(false);
        BusquedaSicaRepository repo = (cat, consulta, anfitrionId, limite, offset) -> {
            invocado.set(true);
            return List.of();
        };
        BusquedaSicaService servicio = new BusquedaSicaService(crearAutorizacion(), repo);

        assertEquals(List.of(), servicio.buscar(ADMIN, Categoria.PERSONAS, "   ", 0, 10));
        assertEquals(List.of(), servicio.buscar(ADMIN, Categoria.PERSONAS, null, 0, 10));
        assertTrue(!invocado.get());

        assertThrows(IllegalArgumentException.class,
                () -> servicio.buscar(ADMIN, Categoria.PERSONAS, "x".repeat(101), 0, 10));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.buscar(ADMIN, Categoria.PERSONAS, "ana", -1, 10));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.buscar(ADMIN, Categoria.PERSONAS, "ana", 0, 0));
        assertThrows(IllegalArgumentException.class,
                () -> servicio.buscar(ADMIN, Categoria.PERSONAS, "ana", 0, 51));
    }
}
