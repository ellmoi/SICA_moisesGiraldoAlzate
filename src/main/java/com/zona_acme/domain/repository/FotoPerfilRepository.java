package com.zona_acme.domain.repository;

import com.zona_acme.domain.entity.BitacoraAuditoria;

/** Escritura condicional de una referencia de perfil sin reemplazar fotos existentes. */
public interface FotoPerfilRepository {
    boolean asociarSiFalta(int personaId, String documento, String referencia, BitacoraAuditoria evento);
}
