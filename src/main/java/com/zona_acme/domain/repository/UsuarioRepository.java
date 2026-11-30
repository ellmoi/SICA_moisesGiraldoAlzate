package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import java.util.List;
import java.util.Optional;

/** Define el acceso a cuentas completas para autenticar y a referencias para las relaciones. */
public interface UsuarioRepository {
    Optional<Usuario> buscarPorId(int id);

    Optional<UsuarioReferencia> buscarReferenciaPorId(int id);

    Optional<Usuario> buscarPorEmail(String email);

    List<Usuario> buscarTodos();

    Usuario guardar(Usuario usuario);

    Usuario guardarConAuditoria(Usuario usuario, BitacoraAuditoria eventoAuditoria);

    void eliminar(int id);

    void eliminarConAuditoria(int id, BitacoraAuditoria eventoAuditoria);
}
