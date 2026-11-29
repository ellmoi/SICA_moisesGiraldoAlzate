package com.zona_acme.presentation.gui;

/**
 * Contrato para consultar la disponibilidad real de camara y motor de comparacion facial.
 * La implementacion por defecto sin dependencias nativas informa honestamente que no existe
 * captura de video ni comparacion biometrica automatica instalada, evitando simulaciones falsas.
 */
interface ServicioCamaraSica {
    record EstadoCamara(
            boolean camaraDisponible,
            boolean motorBiometricoDisponible,
            String resumenDisponibilidad,
            String detalleTecnico) {}

    EstadoCamara diagnosticar();

    static ServicioCamaraSica porDefecto() {
        return () -> new EstadoCamara(
                false,
                false,
                "Cámara nativa no disponible · Verificación visual asistida (1:1)",
                "Esta instalación usa JavaFX 21 puro sin librería nativa de captura de cámara ni motor "
                        + "biométrico autorizado. No se calculan porcentajes de coincidencia ni se almacenan "
                        + "imágenes capturadas; el operador realiza verificación visual 1:1 con consentimiento "
                        + "o utiliza la alternativa manual por documento.");
    }
}
