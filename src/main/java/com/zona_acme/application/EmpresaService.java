package com.zona_acme.application;

import com.zona_acme.domain.entity.BitacoraAuditoria;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.repository.EmpresaRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/** Valida permisos y coordina el mantenimiento auditado de las empresas. */
public final class EmpresaService {
    private final EmpresaRepository empresaRepository;
    private final AutorizacionService autorizacionService;
    private final Clock clock;

    public EmpresaService(
            EmpresaRepository empresaRepository, AutorizacionService autorizacionService) {
        this(
                empresaRepository,
                autorizacionService,
                Clock.systemDefaultZone());
    }

    EmpresaService(
            EmpresaRepository empresaRepository,
            AutorizacionService autorizacionService,
            Clock clock) {
        this.empresaRepository = Objects.requireNonNull(empresaRepository);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.clock = Objects.requireNonNull(clock);
    }

    public Empresa crear(Usuario actor, Empresa empresa) {
        autorizacionService.exigirPermiso(actor, "crear_empresa");
        Objects.requireNonNull(empresa, "La empresa es obligatoria.");
        if (empresa.id() != null) {
            throw new IllegalArgumentException("La empresa nueva no debe tener un id asignado.");
        }

        return empresaRepository.guardarConAuditoria(
                empresa, crearEventoAuditoria(actor, "CREACION_EMPRESA", empresa));
    }

    public Empresa actualizar(Usuario actor, Empresa empresa) {
        autorizacionService.exigirPermiso(actor, "actualizar_empresa");
        Objects.requireNonNull(empresa, "La empresa es obligatoria.");
        if (empresa.id() == null) {
            throw new IllegalArgumentException("La empresa que se actualiza debe tener un id.");
        }

        return empresaRepository.guardarConAuditoria(
                empresa, crearEventoAuditoria(actor, "ACTUALIZACION_EMPRESA", empresa));
    }

    public void eliminar(Usuario actor, int empresaId) {
        autorizacionService.exigirPermiso(actor, "eliminar_empresa");
        Empresa empresa = empresaRepository.buscarPorId(empresaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la empresa con id " + empresaId + "."));
        empresaRepository.eliminarConAuditoria(
                empresaId, crearEventoAuditoria(actor, "ELIMINACION_EMPRESA", empresa));
    }

    public Empresa buscarPorId(Usuario actor, int empresaId) {
        autorizacionService.exigirPermiso(actor, "consultar_empresa");
        return empresaRepository.buscarPorId(empresaId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe la empresa con id " + empresaId + "."));
    }

    public List<Empresa> buscarTodas(Usuario actor) {
        autorizacionService.exigirPermiso(actor, "consultar_empresa");
        return empresaRepository.buscarTodos();
    }

    private BitacoraAuditoria crearEventoAuditoria(
            Usuario actor, String accion, Empresa empresa) {
        return new BitacoraAuditoria(
                null,
                UsuarioReferencia.desdeUsuario(actor),
                LocalDateTime.now(clock),
                accion,
                "empresas",
                empresa.id(),
                "Empresa: " + empresa.nombre());
    }
}
