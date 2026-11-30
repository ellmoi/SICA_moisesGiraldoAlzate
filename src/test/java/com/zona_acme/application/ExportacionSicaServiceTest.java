package com.zona_acme.application;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExportacionSicaServiceTest {
    @Test
    void escapaSeparadoresComillasYNeutralizaFormulas() {
        assertEquals("\"Acme, \"\"Norte\"\"\nPiso 2\"", ExportacionSicaService.celda("Acme, \"Norte\"\nPiso 2"));
        assertEquals("\"'  =SUMA(1,2)\"", ExportacionSicaService.celda("  =SUMA(1,2)"));
        assertEquals("\"'\ttexto\"", ExportacionSicaService.celda("\ttexto"));
        assertEquals("\"\"", ExportacionSicaService.celda(""));
    }
}
