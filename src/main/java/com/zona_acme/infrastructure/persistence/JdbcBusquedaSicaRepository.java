package com.zona_acme.infrastructure.persistence;

import com.zona_acme.domain.repository.BusquedaSicaRepository;
import com.zona_acme.infrastructure.database.DatabaseConnection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class JdbcBusquedaSicaRepository implements BusquedaSicaRepository {
    private static final String PERSONAS = """
            SELECT p.id, p.nombre, p.documento_identidad FROM personas p
            WHERE (p.nombre LIKE ? ESCAPE '!' OR p.documento_identidad LIKE ? ESCAPE '!' OR CAST(p.id AS CHAR) = ?)
            """;
    private static final String VISITAS = """
            SELECT v.id, p.nombre, COALESCE(v.vehiculo_placa, '') FROM visitas v
            JOIN personas p ON p.id = v.persona_id
            JOIN visita_estados e ON e.id = v.estado_visita_id
            WHERE (p.nombre LIKE ? ESCAPE '!' OR p.documento_identidad LIKE ? ESCAPE '!' OR CAST(v.id AS CHAR) = ?)
            """;

    @Override
    public List<Resultado> buscar(Categoria categoria, String termino, Integer anfitrionId,
            int limite, int desplazamiento) {
        String sql = switch (categoria) {
            case PERSONAS, TRABAJADORES, INVITADOS -> PERSONAS
                    + switch (categoria) {
                        case TRABAJADORES -> " AND p.tipo_persona = 'Trabajador'";
                        case INVITADOS -> " AND p.tipo_persona = 'Invitado'";
                        default -> "";
                    }
                    + alcance(anfitrionId, "EXISTS (SELECT 1 FROM visitas a WHERE a.persona_id = p.id AND a.funcionario_anfitrion_id = ?)");
            case EMPRESAS -> """
                    SELECT e.id, e.nombre, '' FROM empresas e
                    WHERE (e.nombre LIKE ? ESCAPE '!' OR e.contacto_principal LIKE ? ESCAPE '!' OR CAST(e.id AS CHAR) = ?)
                    """ + alcance(anfitrionId, """
                        EXISTS (SELECT 1 FROM visitas a JOIN personas p ON p.id = a.persona_id
                        WHERE p.empresa_id = e.id AND a.funcionario_anfitrion_id = ?)
                        """);
            case USUARIOS -> """
                    SELECT u.id, u.nombre, u.email FROM usuarios u
                    WHERE (u.nombre LIKE ? ESCAPE '!' OR u.email LIKE ? ESCAPE '!' OR CAST(u.id AS CHAR) = ?)
                    """ + alcance(anfitrionId, "u.id = ?");
            case VISITAS -> VISITAS + alcance(anfitrionId, "v.funcionario_anfitrion_id = ?");
            case SOLICITUDES -> VISITAS
                    + " AND e.nombre_estado IN ('Pendiente de Aprobacion', 'Pendiente de Aprobacion por Olvido')"
                    + " AND v.funcionario_anfitrion_id = ?";
            case VEHICULOS -> """
                    SELECT v.id, v.vehiculo_placa, '' FROM visitas v
                    WHERE v.vehiculo_placa IS NOT NULL AND v.vehiculo_placa <> ''
                    AND (v.vehiculo_placa LIKE ? ESCAPE '!' OR v.vehiculo_placa LIKE ? ESCAPE '!' OR CAST(v.id AS CHAR) = ?)
                    """ + alcance(anfitrionId, "v.funcionario_anfitrion_id = ?");
            case INCIDENTES -> """
                    SELECT i.id, CONCAT('Incidente ', i.id), CAST(i.fecha AS CHAR)
                    FROM incidentes i JOIN visitas v ON v.id = i.visita_id
                    WHERE (i.descripcion LIKE ? ESCAPE '!' OR CAST(i.fecha AS CHAR) LIKE ? ESCAPE '!' OR CAST(i.id AS CHAR) = ?)
                    """ + alcance(anfitrionId, "v.funcionario_anfitrion_id = ?");
        };
        String patron = "%" + termino.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        try (var conexion = DatabaseConnection.getInstance().getConnection();
                var consulta = conexion.prepareStatement(sql + " ORDER BY 2, 1 LIMIT ? OFFSET ?")) {
            consulta.setString(1, patron);
            consulta.setString(2, patron);
            consulta.setString(3, termino);
            int indice = 4;
            if (anfitrionId != null) {
                consulta.setInt(indice++, anfitrionId);
            }
            consulta.setInt(indice++, limite);
            consulta.setInt(indice, desplazamiento);
            try (var filas = consulta.executeQuery()) {
                List<Resultado> resultados = new ArrayList<>();
                while (filas.next()) {
                    resultados.add(new Resultado(categoria, filas.getInt(1), filas.getString(2), filas.getString(3)));
                }
                return resultados;
            }
        } catch (SQLException ex) {
            throw new PersistenciaException("No se pudo realizar la búsqueda.", ex);
        }
    }

    private static String alcance(Integer anfitrionId, String condicion) {
        return anfitrionId == null ? "" : " AND " + condicion;
    }
}
