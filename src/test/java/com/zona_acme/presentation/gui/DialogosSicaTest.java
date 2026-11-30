package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DialogosSicaTest {
    @Test
    void mantieneElDialogoDentroDelMonitorSecundario() {
        assertEquals(-1920, DialogosSica.ajustarCoordenada(-2000, -1920, 0, 520));
        assertEquals(-900, DialogosSica.ajustarCoordenada(-900, -1920, 0, 520));
        assertEquals(-520, DialogosSica.ajustarCoordenada(-100, -1920, 0, 520));
    }

    @Test
    void anclaElDialogoSobredimensionadoAlInicioDelAreaVisible() {
        assertEquals(40, DialogosSica.ajustarCoordenada(200, 40, 760, 800));
    }
}
