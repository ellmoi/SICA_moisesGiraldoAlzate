package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.zona_acme.presentation.gui.CatalogoOperacionesSica.Modulo;
import com.zona_acme.presentation.gui.CatalogoOperacionesSica.Operacion;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class CatalogoOperacionesSicaTest {
    @Test
    void buscaPorPalabrasRelacionadasSinDistinguirAcentosNiMayusculas() {
        Map<Integer, String> permitidas = new LinkedHashMap<>();
        permitidas.put(7, "Buscar persona por documento y registrar entrada");
        permitidas.put(9, "Registrar pase temporal por olvido de carne");
        permitidas.put(14, "Consultar reporte de auditoria");

        List<Operacion> porAuditoria = CatalogoOperacionesSica.buscar(
                permitidas, "AUDITORÍA bitácora", List.of(), List.of());
        assertEquals(List.of(14), porAuditoria.stream().map(Operacion::opcion).toList());

        List<Operacion> porPase = CatalogoOperacionesSica.buscar(
                permitidas, "carné olvido", List.of(), List.of());
        assertEquals(List.of(9), porPase.stream().map(Operacion::opcion).toList());
        assertEquals(Modulo.ACCESO, porPase.getFirst().modulo());
    }

    @Test
    void nuncaDevuelveOperacionesNoAutorizadasAunqueCoincidanPalabrasClave() {
        Map<Integer, String> soloGuarda = Map.of(
                7, "Buscar persona por documento y registrar entrada",
                8, "Registrar salida");

        List<Operacion> resultado = CatalogoOperacionesSica.buscar(
                soloGuarda, "eliminar usuario auditoria aprobar", List.of(20, 14), List.of(5));

        assertTrue(resultado.isEmpty());
    }

    @Test
    void consultaVaciaPriorizaFavoritosYRecientesAutorizados() {
        Map<Integer, String> permitidas = new LinkedHashMap<>();
        permitidas.put(1, "Consultar personas");
        permitidas.put(2, "Consultar visitas");
        permitidas.put(7, "Buscar persona por documento y registrar entrada");
        permitidas.put(8, "Registrar salida");

        List<Operacion> resultado = CatalogoOperacionesSica.buscar(
                permitidas, "", List.of(8, 22), List.of(7, 8, 19));

        List<Integer> opciones = resultado.stream().map(Operacion::opcion).toList();
        assertEquals(List.of(8, 7, 1, 2), opciones);
        assertFalse(opciones.contains(22));
        assertFalse(opciones.contains(19));
    }
}
