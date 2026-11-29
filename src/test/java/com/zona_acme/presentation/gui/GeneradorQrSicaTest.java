package com.zona_acme.presentation.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class GeneradorQrSicaTest {
    @Test
    void generaMatrizQrValidaConPatronesFinderParaTokenYCarne() {
        boolean[][] qrCarne = GeneradorQrSica.generarMatriz("SICACARNE:V1:ACM-TRAB-001");
        assertEquals(qrCarne.length, qrCarne[0].length);
        assertTrue(qrCarne.length >= 25);
        // Esquina superior izquierda del finder pattern (7x7 borde oscuro, centro 3x3 oscuro)
        assertTrue(qrCarne[0][0]);
        assertTrue(qrCarne[3][3]);
        assertFalse(qrCarne[1][1]);

        boolean[][] qrToken = GeneradorQrSica.generarMatriz(
                "SICAQR1.NDJ8MTc5NjAzNTYwMHxhYmNkZWZn.MDEyMzQ1Njc4OWFiY2RlZg");
        assertEquals(qrToken.length, qrToken[0].length);
        assertTrue(qrToken.length >= 29);
    }

    @Test
    void rechazaContenidoVacioOExcesivoYReportaCamaraNoDisponibleHonestamente() {
        assertThrows(IllegalArgumentException.class, () -> GeneradorQrSica.generarMatriz(""));
        assertThrows(IllegalArgumentException.class, () -> GeneradorQrSica.generarMatriz("X".repeat(200)));

        ServicioCamaraSica.EstadoCamara estado = ServicioCamaraSica.porDefecto().diagnosticar();
        assertFalse(estado.camaraDisponible());
        assertFalse(estado.motorBiometricoDisponible());
        assertFalse(estado.resumenDisponibilidad().isBlank());
    }
}
