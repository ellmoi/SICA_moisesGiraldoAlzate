package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.domain.repository.BusquedaSicaRepository.Categoria;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

class OperacionInteligenteGuiTest {

    @Test
    void buscadorUniversalExponeSoloCategoriasAutorizadasPorPermisos() {
        List<Categoria> sinPermisos = BuscadorUniversalDialog.categoriasAutorizadas(Set.of());
        assertTrue(sinPermisos.isEmpty());

        List<Categoria> guarda = BuscadorUniversalDialog.categoriasAutorizadas(
                Set.of("consultar_persona", "consultar_visita"));
        assertTrue(guarda.containsAll(List.of(
                Categoria.PERSONAS, Categoria.TRABAJADORES, Categoria.INVITADOS,
                Categoria.VISITAS, Categoria.VEHICULOS)));
        assertFalse(guarda.contains(Categoria.USUARIOS));
        assertFalse(guarda.contains(Categoria.EMPRESAS));
        assertFalse(guarda.contains(Categoria.SOLICITUDES));
        assertFalse(guarda.contains(Categoria.INCIDENTES));

        List<Categoria> admin = BuscadorUniversalDialog.categoriasAutorizadas(Set.of(
                "consultar_persona", "consultar_empresa", "consultar_usuario",
                "consultar_visita", "aprobar_visita", "consultar_incidente"));
        assertEquals(Categoria.values().length, admin.size());
    }

    @Test
    void todasLasCategoriasDeBusquedaTienenEtiquetaEIconoVectorial() {
        for (Categoria c : Categoria.values()) {
            assertFalse(BuscadorUniversalDialog.etiquetaCategoria(c).isBlank());
            assertNotNull(BuscadorUniversalDialog.iconoCategoria(c));
        }
    }
}
