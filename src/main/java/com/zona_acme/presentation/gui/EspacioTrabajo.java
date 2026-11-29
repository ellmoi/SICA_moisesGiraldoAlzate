package com.zona_acme.presentation.gui;

/** Describe las tarjetas de acceso de la interfaz y su relación con los roles originales. */
enum EspacioTrabajo {
    ADMINISTRACION("Administración", "Superusuario", "▦", "Empresas, usuarios y registros.", "admin"),
    SUPERVISION("Supervisión de Seguridad", "Supervisor de Seguridad", "◈", "Ocupación, incidentes y auditoría.", "supervision"),
    VIGILANCIA("Vigilancia", "Guarda de Seguridad", "↪", "Verificación y movimientos de portería.", "vigilancia"),
    FUNCIONARIO("Funcionario de Empresa", "Funcionario de Empresa", "◷", "Invitados y solicitudes asignadas.", "funcionario"),
    VISITANTES("Información para visitantes", null, "ⓘ", "Consulta cómo presentarte en portería.", "visitantes"),
    GENERAL("Espacio de trabajo", null, "•", "Operaciones habilitadas para tu cuenta.", "general");

    final String titulo;
    final String rol;
    final String icono;
    final String descripcion;
    final String estilo;

    EspacioTrabajo(String titulo, String rol, String icono, String descripcion, String estilo) {
        this.titulo = titulo;
        this.rol = rol;
        this.icono = icono;
        this.descripcion = descripcion;
        this.estilo = "workspace-" + estilo;
    }

    static EspacioTrabajo deRol(String rol) {
        for (EspacioTrabajo espacio : values()) {
            if (espacio.rol != null && espacio.rol.equals(rol)) {
                return espacio;
            }
        }
        return GENERAL;
    }
}
