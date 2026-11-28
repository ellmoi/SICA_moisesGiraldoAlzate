package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Permiso;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.EmpresaRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class EmpresaServiceTest {
    @Test
    void creaEmpresaAutorizadaYRegistraAuditoria() {
        RepositorioEmpresasFalso empresas = new RepositorioEmpresasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        EmpresaService service = servicio(empresas, auditoria, List.of("crear_empresa"));

        Empresa creada = service.crear(usuario(), new Empresa(null, "Acme", "Ana"));

        assertEquals(1, creada.id());
        assertEquals(1, empresas.empresas.size());
        assertEquals("CREACION_EMPRESA", auditoria.registros.get(0).accionRealizada());
        assertEquals(creada.id(), auditoria.registros.get(0).registroIdAfectado());
    }

    @Test
    void deniegaLaCreacionSinPermisoYNoEscribeEnRepositorios() {
        RepositorioEmpresasFalso empresas = new RepositorioEmpresasFalso();
        RepositorioAuditoriaFalso auditoria = new RepositorioAuditoriaFalso();
        EmpresaService service = servicio(empresas, auditoria, List.of());

        assertThrows(
                SecurityException.class,
                () -> service.crear(usuario(), new Empresa(null, "Acme", null)));

        assertTrue(empresas.empresas.isEmpty());
        assertTrue(auditoria.registros.isEmpty());
    }

    private EmpresaService servicio(
            RepositorioEmpresasFalso empresas,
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
        empresas.auditoria = auditoria;
        return new EmpresaService(empresas, autorizacion, clock);
    }

    private Usuario usuario() {
        return new Usuario(
                7,
                "Superusuario de prueba",
                "admin@sica.local",
                "hash-no-utilizado-en-esta-prueba",
                new Rol(1, "Superusuario"),
                true);
    }

    private static final class RepositorioEmpresasFalso implements EmpresaRepository {
        private final List<Empresa> empresas = new ArrayList<>();
        private RepositorioAuditoriaFalso auditoria;

        @Override
        public Optional<Empresa> buscarPorId(int id) {
            return empresas.stream().filter(empresa -> empresa.id() == id).findFirst();
        }

        @Override
        public Optional<Empresa> buscarPorNombre(String nombre) {
            return empresas.stream().filter(empresa -> empresa.nombre().equals(nombre)).findFirst();
        }

        @Override
        public List<Empresa> buscarTodos() {
            return List.copyOf(empresas);
        }

        @Override
        public Empresa guardar(Empresa empresa) {
            Empresa guardada = new Empresa(
                    empresa.id() == null ? empresas.size() + 1 : empresa.id(),
                    empresa.nombre(),
                    empresa.contactoPrincipal());
            empresas.removeIf(actual -> actual.id().equals(guardada.id()));
            empresas.add(guardada);
            return guardada;
        }

        @Override
        public Empresa guardarConAuditoria(Empresa empresa, BitacoraAuditoria eventoAuditoria) {
            Empresa guardada = guardar(empresa);
            registrar(eventoAuditoria, guardada.id());
            return guardada;
        }

        @Override
        public void eliminar(int id) {
            empresas.removeIf(empresa -> empresa.id() == id);
        }

        @Override
        public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
            eliminar(id);
            registrar(eventoAuditoria, id);
        }

        private void registrar(BitacoraAuditoria evento, int empresaId) {
            auditoria.registrar(new BitacoraAuditoria(
                    null,
                    evento.usuario(),
                    evento.fechaHora(),
                    evento.accionRealizada(),
                    "empresas",
                    empresaId,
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
