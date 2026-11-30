package com.zona_acme.presentation.gui;

import com.zona_acme.application.AlertasAccesoService;
import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.BusquedaSicaService;
import com.zona_acme.application.ConsultaVisitanteService;
import com.zona_acme.application.CredencialQrService;
import com.zona_acme.application.CredencialesDemostracion;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.ExportacionSicaService;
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
import com.zona_acme.infrastructure.persistence.JdbcBusquedaSicaRepository;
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

/** Construye los servicios al arrancar JavaFX y alterna entre el inicio de sesión, visitantes y el panel. */
public final class SicaApplication extends Application {
    private Stage stage;
    private Scene escena;
    private boolean pantallaCompletaAntesDelQuiosco;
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
        escena = new Scene(new StackPane(), 980, 680);
        stage.setScene(escena);
        mostrarLogin();
        stage.show();
    }

    private void mostrarLogin() {
        stage.setOnCloseRequest(null);
        LoginView login = new LoginView(
                servicios.autenticacion(),
                credencialesDemo,
                (usuario, elegido) -> {
                    DashboardView panel = new DashboardView(stage, usuario, servicios, this::mostrarLogin);
                    panel.informarEspacioElegido(elegido);
                    escena.setRoot(panel);
                },
                this::mostrarVisitantes);
        escena.setRoot(login);
    }

    private void mostrarVisitantes() {
        var portal = new PortalVisitanteView(consultaVisitante, this::mostrarLogin, this::mostrarQuioscoVisitantes);
        var contenido = new StackPane(portal.nodo());
        TemaSica.aplicar(contenido);
        escena.setRoot(contenido);
    }

    private void mostrarQuioscoVisitantes() {
        pantallaCompletaAntesDelQuiosco = stage.isFullScreen();
        var quiosco = new ModoQuioscoVisitanteView(consultaVisitante, this::salirDelQuiosco);
        var contenido = new StackPane(quiosco.nodo());
        TemaSica.aplicar(contenido);
        escena.setRoot(contenido);
        stage.setFullScreen(true);
    }

    private void salirDelQuiosco() {
        stage.setFullScreen(pantallaCompletaAntesDelQuiosco);
        mostrarVisitantes();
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
        BusquedaSicaService busqueda =
                new BusquedaSicaService(autorizacion, new JdbcBusquedaSicaRepository());
        AlertasAccesoService alertas = new AlertasAccesoService(visitaService);
        ExportacionSicaService exportacion =
                new ExportacionSicaService(visitaService, autorizacion, bitacora);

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
                identificacion,
                busqueda,
                alertas,
                exportacion);
    }
}
