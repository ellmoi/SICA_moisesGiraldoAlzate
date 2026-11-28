package com.zona_acme.presentation.gui;

import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.ReporteService;
import com.zona_acme.application.UsuarioService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.repository.RolRepository;
import com.zona_acme.domain.repository.UsuarioRepository;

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
        RolRepository roles) {}
