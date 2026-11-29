package com.zona_acme.infrastructure.persistence;

/** Comunica a los servicios un fallo de almacenamiento conservando su causa técnica. */
public class PersistenciaException extends RuntimeException {
    public PersistenciaException(String message, Throwable cause) {
        super(message, cause);
    }
}
