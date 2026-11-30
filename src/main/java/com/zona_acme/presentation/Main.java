package com.zona_acme.presentation;

import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.ReporteService;
import com.zona_acme.application.UsuarioService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.repository.BitacoraAuditoriaRepository;
import com.zona_acme.domain.repository.EmpresaRepository;
import com.zona_acme.domain.repository.IncidenteRepository;
import com.zona_acme.domain.repository.PermisoRepository;
import com.zona_acme.domain.repository.PersonaRepository;
import com.zona_acme.domain.repository.RolRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import com.zona_acme.domain.repository.VisitaRepository;
import com.zona_acme.infrastructure.persistence.JdbcBitacoraAuditoriaRepository;
import com.zona_acme.infrastructure.persistence.JdbcEmpresaRepository;
import com.zona_acme.infrastructure.persistence.JdbcIncidenteRepository;
import com.zona_acme.infrastructure.persistence.JdbcPermisoRepository;
import com.zona_acme.infrastructure.persistence.JdbcPersonaRepository;
import com.zona_acme.infrastructure.persistence.JdbcRolRepository;
import com.zona_acme.infrastructure.persistence.JdbcUsuarioRepository;
import com.zona_acme.infrastructure.persistence.JdbcVisitaRepository;
import com.zona_acme.presentation.console.ConsolaSica;
import java.io.IOException;

/** Arma los servicios de SICA y abre la interfaz de consola. */
public final class Main {
    private Main() {}

    public static void main(String[] args) throws IOException {
        if (args.length == 1 && args[0].equals("--check-db")) {
            int rolesEncontrados = new JdbcRolRepository().buscarTodos().size();
            System.out.println(
                    "Conexion y esquema disponibles. Roles encontrados: " + rolesEncontrados);
            return;
        }
        if (args.length != 0) {
            throw new IllegalArgumentException("Argumento no reconocido.");
        }

        iniciarAplicacion();
    }

    private static void iniciarAplicacion() throws IOException {
        UsuarioRepository usuarios = new JdbcUsuarioRepository();
        BitacoraAuditoriaRepository bitacora = new JdbcBitacoraAuditoriaRepository();
        EmpresaRepository empresas = new JdbcEmpresaRepository();
        PermisoRepository permisos = new JdbcPermisoRepository();
        PersonaRepository personas = new JdbcPersonaRepository();
        RolRepository roles = new JdbcRolRepository();
        VisitaRepository visitas = new JdbcVisitaRepository();
        IncidenteRepository incidentes = new JdbcIncidenteRepository();
        AutorizacionService autorizacion = new AutorizacionService(permisos, usuarios);

        ConsolaSica consola = new ConsolaSica(
                new AutenticacionService(usuarios, bitacora),
                autorizacion,
                new EmpresaService(empresas, autorizacion),
                new PersonaService(personas, autorizacion),
                new VisitaService(visitas, autorizacion),
                new IncidenteService(incidentes, visitas, autorizacion),
                new ReporteService(visitas, incidentes, bitacora, autorizacion),
                new UsuarioService(usuarios, autorizacion),
                usuarios,
                roles);
        consola.iniciar();
    }
}
