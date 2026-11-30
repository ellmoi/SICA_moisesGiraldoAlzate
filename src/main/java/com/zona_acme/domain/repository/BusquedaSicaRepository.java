package com.zona_acme.domain.repository;

import java.util.List;

public interface BusquedaSicaRepository {
    enum Categoria { PERSONAS, TRABAJADORES, INVITADOS, EMPRESAS, USUARIOS, VISITAS, SOLICITUDES, VEHICULOS, INCIDENTES }

    record Resultado(Categoria categoria, int id, String titulo, String detalle) {}

    List<Resultado> buscar(Categoria categoria, String termino, Integer anfitrionId, int limite, int desplazamiento);
}
