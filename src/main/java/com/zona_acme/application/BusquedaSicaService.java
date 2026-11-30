package com.zona_acme.application;

import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.repository.BusquedaSicaRepository;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Categoria;
import com.zona_acme.domain.repository.BusquedaSicaRepository.Resultado;
import java.util.List;
import java.util.Objects;

/** Búsqueda paginada con autorización antes de consultar cada categoría. */
public final class BusquedaSicaService {
    private static final int MAX_PAGINA = 50;
    private final AutorizacionService autorizacion;
    private final BusquedaSicaRepository repositorio;

    public BusquedaSicaService(AutorizacionService autorizacion, BusquedaSicaRepository repositorio) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.repositorio = Objects.requireNonNull(repositorio);
    }

    public List<Resultado> buscar(Usuario actor, Categoria categoria, String consulta, int pagina, int tamano) {
        Objects.requireNonNull(categoria, "Selecciona una categoría.");
        var cuenta = autorizacion.exigirPermisoYObtenerCuenta(actor, permiso(categoria));
        String termino = consulta == null ? "" : consulta.strip();
        if (termino.isEmpty()) {
            return List.of();
        }
        if (termino.length() > 100 || pagina < 0 || tamano < 1 || tamano > MAX_PAGINA
                || pagina > Integer.MAX_VALUE / tamano) {
            throw new IllegalArgumentException("El término o la paginación de búsqueda son inválidos.");
        }
        Integer anfitrionId = categoria == Categoria.SOLICITUDES
                || "Funcionario de Empresa".equals(cuenta.rol().nombre()) ? cuenta.id() : null;
        return List.copyOf(repositorio.buscar(categoria, termino, anfitrionId, tamano, pagina * tamano));
    }

    private static String permiso(Categoria categoria) {
        return switch (categoria) {
            case PERSONAS, TRABAJADORES, INVITADOS -> "consultar_persona";
            case EMPRESAS -> "consultar_empresa";
            case USUARIOS -> "consultar_usuario";
            case VISITAS, VEHICULOS -> "consultar_visita";
            case SOLICITUDES -> "aprobar_visita";
            case INCIDENTES -> "consultar_incidente";
        };
    }
}
