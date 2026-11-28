package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.UsuarioRepository;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class RepositorioAutorizacionUsuariosFalso implements UsuarioRepository {
    private final Map<Integer, UsuarioReferencia> usuarios = new HashMap<>();

    void guardar(UsuarioReferencia usuario) {
        usuarios.put(usuario.id(), usuario);
    }

    @Override
    public Optional<Usuario> buscarPorId(int id) {
        throw new UnsupportedOperationException();
    }

    @Override
    public Optional<UsuarioReferencia> buscarReferenciaPorId(int id) {
        return Optional.ofNullable(usuarios.computeIfAbsent(id, this::usuarioActivo));
    }

    @Override
    public Optional<Usuario> buscarPorEmail(String email) {
        throw new UnsupportedOperationException();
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
    public Usuario guardarConAuditoria(Usuario usuario, BitacoraAuditoria eventoAuditoria) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void eliminar(int id) {
        usuarios.remove(id);
    }

    @Override
    public void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria) {
        throw new UnsupportedOperationException();
    }

    private UsuarioReferencia usuarioActivo(int id) {
        return new UsuarioReferencia(
                id,
                "Usuario de prueba",
                "usuario" + id + "@sica.local",
                new Rol(1, "Rol de prueba"),
                true);
    }
}
