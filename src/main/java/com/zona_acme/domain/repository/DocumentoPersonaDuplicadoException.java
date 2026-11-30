package com.zona_acme.domain.repository;

/** Indica que una inserción encontró un documento de identidad ya guardado. */
public final class DocumentoPersonaDuplicadoException extends IllegalStateException {
    public DocumentoPersonaDuplicadoException(Throwable causa) {
        super("Ya existe una persona con ese documento de identidad.", causa);
    }
}
