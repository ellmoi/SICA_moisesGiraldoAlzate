package com.zona_acme.presentation.gui;

import com.zona_acme.application.AlertasAccesoService;
import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.BusquedaSicaService;
import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.ExportacionSicaService;
import com.zona_acme.application.IdentificacionAccesoService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.ReporteService;
import com.zona_acme.application.UsuarioService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.repository.RolRepository;
import com.zona_acme.domain.repository.UsuarioRepository;

/** Agrupa las dependencias que las pantallas necesitan durante la ejecución. */
record ServiciosSica(
        AutenticacionService autenticacion,
        AutorizacionService autorizacion,
        EmpresaService empresas,
        PersonaService personas,
        VisitaService visitas,
        IncidenteService incidentes,
        ReporteService reportes,
        UsuarioService usuarios,
        UsuarioRepository repositorioUsuarios,
        RolRepository roles,
        CredencialQrService credencialesQr,
        IdentificacionAccesoService identificacion,
        BusquedaSicaService busqueda,
        AlertasAccesoService alertas,
        ExportacionSicaService exportacion) {}
