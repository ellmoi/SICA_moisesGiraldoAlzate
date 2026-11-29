package com.zona_acme.presentation.gui;

import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.CredencialesDemostracion;
import com.zona_acme.application.ConsultaVisitanteService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.IdentificacionAccesoService;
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
import com.zona_acme.infrastructure.persistence.JdbcBitacoraAuditoriaRepository;
import com.zona_acme.infrastructure.persistence.JdbcEmpresaRepository;
import com.zona_acme.infrastructure.persistence.JdbcIncidenteRepository;
import com.zona_acme.infrastructure.persistence.JdbcPermisoRepository;
import com.zona_acme.infrastructure.persistence.JdbcPersonaRepository;
import com.zona_acme.infrastructure.persistence.JdbcRolRepository;
import com.zona_acme.infrastructure.persistence.JdbcUsuarioRepository;
import com.zona_acme.infrastructure.persistence.JdbcVisitaRepository;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;

/** Construye los servicios al arrancar JavaFX y alterna entre el inicio de sesión y el panel. */
public final class SicaApplication extends Application {
    private Stage stage;
    private ServiciosSica servicios;
    private ConsultaVisitanteService consultaVisitante;
    private final CredencialesDemostracion credencialesDemo = new CredencialesDemostracion();

    public static void main(String[] args) {
        launch(args);
    }

    @Override
    public void start(Stage primaryStage) {
        stage = primaryStage;
        servicios = crearServicios();
        stage.setTitle("SICA | Zona Acme");
        stage.setMinWidth(980);
        stage.setMinHeight(680);
        mostrarLogin();
        stage.show();
    }

    private void mostrarLogin() {
        LoginView login = new LoginView(
                servicios.autenticacion(),
                credencialesDemo,
                (usuario, elegido) -> {
                    DashboardView panel = new DashboardView(stage, usuario, servicios, this::mostrarLogin);
                    panel.informarEspacioElegido(elegido);
                    stage.setScene(new Scene(panel, 1280, 820));
                },
                this::mostrarVisitantes);
        stage.setScene(new Scene(login, 980, 680));
    }

    private void mostrarVisitantes() {
        var portal = new PortalVisitanteView(consultaVisitante, this::mostrarLogin);
        var contenido = new StackPane(portal.nodo());
        TemaSica.aplicar(contenido);
        stage.setScene(new Scene(contenido, 980, 680));
    }

    private ServiciosSica crearServicios() {
        UsuarioRepository usuarios = new JdbcUsuarioRepository();
        BitacoraAuditoriaRepository bitacora = new JdbcBitacoraAuditoriaRepository();
        EmpresaRepository empresas = new JdbcEmpresaRepository();
        PermisoRepository permisos = new JdbcPermisoRepository();
        PersonaRepository personas = new JdbcPersonaRepository();
        RolRepository roles = new JdbcRolRepository();
        JdbcVisitaRepository visitas = new JdbcVisitaRepository();
        IncidenteRepository incidentes = new JdbcIncidenteRepository();
        AutorizacionService autorizacion = new AutorizacionService(permisos, usuarios);
        PersonaService personaService = new PersonaService(personas, autorizacion);
        VisitaService visitaService = new VisitaService(visitas, autorizacion);
        CredencialQrService credencialesQr = new CredencialQrService();
        consultaVisitante = new ConsultaVisitanteService(visitas, credencialesQr);
        IdentificacionAccesoService identificacion =
                new IdentificacionAccesoService(personaService, visitaService, credencialesQr);

        return new ServiciosSica(
                new AutenticacionService(usuarios, bitacora),
                autorizacion,
                new EmpresaService(empresas, autorizacion),
                personaService,
                visitaService,
                new IncidenteService(incidentes, visitas, autorizacion),
                new ReporteService(visitas, incidentes, bitacora, autorizacion),
                new UsuarioService(usuarios, autorizacion),
                usuarios,
                roles,
                credencialesQr,
                identificacion);
    }
}
