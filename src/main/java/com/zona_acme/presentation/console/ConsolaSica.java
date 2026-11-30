package com.zona_acme.presentation.console;

import com.zona_acme.application.AutenticacionService;
import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.IncidenteService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.ReporteService;
import com.zona_acme.application.UsuarioService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Rol;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.UsuarioReferencia;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.repository.RolRepository;
import com.zona_acme.domain.repository.UsuarioRepository;
import com.zona_acme.infrastructure.persistence.PersistenciaException;
import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/** Gestiona la sesión y traduce las opciones de la consola en llamadas a los servicios. */
public final class ConsolaSica {
    private static final String ROL_FUNCIONARIO = "Funcionario de Empresa";
    private final AutenticacionService autenticacionService;
    private final AutorizacionService autorizacionService;
    private final EmpresaService empresaService;
    private final PersonaService personaService;
    private final VisitaService visitaService;
    private final IncidenteService incidenteService;
    private final ReporteService reporteService;
    private final UsuarioService usuarioService;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final Console console;
    private final BufferedReader input;
    private final PrintStream output;

    public ConsolaSica(
            AutenticacionService autenticacionService,
            AutorizacionService autorizacionService,
            EmpresaService empresaService,
            PersonaService personaService,
            VisitaService visitaService,
            IncidenteService incidenteService,
            ReporteService reporteService,
            UsuarioService usuarioService,
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository) {
        this(
                autenticacionService,
                autorizacionService,
                empresaService,
                personaService,
                visitaService,
                incidenteService,
                reporteService,
                usuarioService,
                usuarioRepository,
                rolRepository,
                System.console(),
                new BufferedReader(new InputStreamReader(System.in)),
                System.out);
    }

    ConsolaSica(
            AutenticacionService autenticacionService,
            AutorizacionService autorizacionService,
            EmpresaService empresaService,
            PersonaService personaService,
            VisitaService visitaService,
            IncidenteService incidenteService,
            ReporteService reporteService,
            UsuarioService usuarioService,
            UsuarioRepository usuarioRepository,
            RolRepository rolRepository,
            Console console,
            BufferedReader input,
            PrintStream output) {
        this.autenticacionService = Objects.requireNonNull(autenticacionService);
        this.autorizacionService = Objects.requireNonNull(autorizacionService);
        this.empresaService = Objects.requireNonNull(empresaService);
        this.personaService = Objects.requireNonNull(personaService);
        this.visitaService = Objects.requireNonNull(visitaService);
        this.incidenteService = Objects.requireNonNull(incidenteService);
        this.reporteService = Objects.requireNonNull(reporteService);
        this.usuarioService = Objects.requireNonNull(usuarioService);
        this.usuarioRepository = Objects.requireNonNull(usuarioRepository);
        this.rolRepository = Objects.requireNonNull(rolRepository);
        this.console = console;
        this.input = Objects.requireNonNull(input);
        this.output = Objects.requireNonNull(output);
    }

    public void iniciar() throws IOException {
        output.println("=== SICA | Sistema Integrado de Control de Acceso ===");
        if (console == null) {
            output.println("Aviso: la contrasena se mostrara al escribirla en esta consola.");
        }

        while (true) {
            Usuario actor = iniciarSesion();
            if (actor == null) {
                return;
            }
            output.println("Sesion iniciada: " + actor.nombre() + " (" + actor.rol().nombre() + ")");
            if (!mostrarMenu(actor)) {
                output.println("Sesion cerrada.");
            }
        }
    }

    private Usuario iniciarSesion() throws IOException {
        while (true) {
            String email = leerLinea("Correo (Ctrl+Z para salir): ");
            if (email == null) {
                return null;
            }
            char[] contrasena = leerContrasena("Contrasena: ");
            if (contrasena == null) {
                return null;
            }

            try {
                return autenticacionService.autenticar(email, new String(contrasena));
            } catch (SecurityException exception) {
                output.println(exception.getMessage());
            } finally {
                Arrays.fill(contrasena, '\0');
            }
        }
    }

    private boolean mostrarMenu(Usuario actor) throws IOException {
        try (NotificadorConsola notificador =
                new NotificadorConsola(visitaService, actor, output)) {
            notificador.iniciar();
            return mostrarMenu(actor, notificador);
        }
    }

    private boolean mostrarMenu(Usuario actor, NotificadorConsola notificador)
            throws IOException {
        while (true) {
            output.println();
            Set<String> permisos;
            try {
                permisos = autorizacionService.permisosDe(actor);
            } catch (SecurityException | PersistenciaException exception) {
                output.println("No se pudo cargar el menu: " + exception.getMessage());
                return false;
            }
            opcionesDisponibles(permisos, actor.rol().nombre()).forEach(output::println);
            output.println("0. Cerrar sesion");

            String opcion = leerLinea("Seleccione una opcion: ");
            if (opcion == null || opcion.trim().equals("0")) {
                return false;
            }

            try {
                ejecutarOpcion(actor, Integer.parseInt(opcion.trim()), notificador);
            } catch (IllegalArgumentException
                    | IllegalStateException
                    | SecurityException
                    | PersistenciaException exception) {
                output.println("Operacion no completada: " + exception.getMessage());
            }
        }
    }

    public static List<String> opcionesDisponibles(Set<String> permisos, String nombreRol) {
        Objects.requireNonNull(permisos);
        Objects.requireNonNull(nombreRol);
        List<String> opciones = new ArrayList<>();
        agregarOpcion(opciones, permisos, 1, "Consultar personas", "consultar_persona");
        agregarOpcion(opciones, permisos, 2, "Consultar visitas", "consultar_visita");
        if (ROL_FUNCIONARIO.equals(nombreRol)) {
            agregarOpcion(
                    opciones,
                    permisos,
                    3,
                    "Pre-registrar invitado aprobado",
                    "crear_persona",
                    "registrar_visita");
        }
        agregarOpcion(opciones, permisos, 4, "Ver solicitudes pendientes", "aprobar_visita");
        agregarOpcion(opciones, permisos, 5, "Aprobar solicitud", "aprobar_visita");
        agregarOpcion(opciones, permisos, 6, "Rechazar solicitud", "rechazar_visita");
        agregarOpcion(
                opciones,
                permisos,
                7,
                "Buscar persona por documento y registrar entrada",
                "consultar_persona",
                "consultar_visita",
                "check_in");
        agregarOpcion(opciones, permisos, 8, "Registrar salida", "check_out");
        agregarOpcion(
                opciones, permisos, 9, "Registrar pase temporal por olvido de carne", "check_in");
        agregarOpcion(
                opciones,
                permisos,
                10,
                "Registrar invitado no anunciado",
                "crear_persona",
                "registrar_visita");
        agregarOpcion(opciones, permisos, 11, "Registrar incidente", "registrar_incidente");
        agregarOpcion(opciones, permisos, 12, "Consultar incidentes", "consultar_incidente");
        agregarOpcion(opciones, permisos, 13, "Generar reporte operativo", "generar_reporte");
        agregarOpcion(
                opciones, permisos, 14, "Consultar reporte de auditoria", "generar_reporte_auditoria");
        agregarOpcion(opciones, permisos, 15, "Consultar empresas", "consultar_empresa");
        agregarOpcion(opciones, permisos, 16, "Crear empresa", "crear_empresa");
        agregarOpcion(opciones, permisos, 17, "Actualizar empresa", "actualizar_empresa");
        agregarOpcion(opciones, permisos, 18, "Eliminar empresa", "eliminar_empresa");
        agregarOpcion(opciones, permisos, 19, "Consultar usuarios", "consultar_usuario");
        agregarOpcion(opciones, permisos, 20, "Crear usuario", "crear_usuario");
        agregarOpcion(opciones, permisos, 21, "Actualizar usuario", "actualizar_usuario");
        agregarOpcion(opciones, permisos, 22, "Eliminar usuario", "eliminar_usuario");
        agregarOpcion(opciones, permisos, 23, "Registrar persona", "crear_persona");
        agregarOpcion(
                opciones, permisos, 24, "Actualizar persona", "consultar_persona", "actualizar_persona");
        agregarOpcion(opciones, permisos, 25, "Eliminar persona", "eliminar_persona");
        agregarOpcionConAlguno(
                opciones,
                permisos,
                26,
                "Cambiar estado de acceso",
                "cambiar_estado_acceso",
                "bloquear_persona");
        return List.copyOf(opciones);
    }

    private static void agregarOpcion(
            List<String> opciones, Set<String> permisos, int numero, String descripcion,
            String... requeridos) {
        if (Arrays.stream(requeridos).allMatch(permisos::contains)) {
            opciones.add(numero + ". " + descripcion);
        }
    }

    private static void agregarOpcionConAlguno(
            List<String> opciones, Set<String> permisos, int numero, String descripcion,
            String... requeridos) {
        if (Arrays.stream(requeridos).anyMatch(permisos::contains)) {
            opciones.add(numero + ". " + descripcion);
        }
    }

    private void ejecutarOpcion(
            Usuario actor, int opcion, NotificadorConsola notificador) throws IOException {
        switch (opcion) {
            case 1 -> personaService.buscarTodas(actor).forEach(output::println);
            case 2 -> visitaService.buscarTodas(actor).forEach(output::println);
            case 3 -> preRegistrarInvitado(actor);
            case 4 -> visitaService.buscarPendientesDeAprobacion(actor).forEach(output::println);
            case 5 -> output.println(visitaService.aprobar(actor, leerEntero("Id de visita: ")));
            case 6 -> output.println(visitaService.rechazar(actor, leerEntero("Id de visita: ")));
            case 7 -> registrarEntrada(actor);
            case 8 -> output.println(
                    visitaService.registrarSalida(actor, leerEntero("Id de visita: ")));
            case 9 -> registrarPaseTemporal(actor, notificador);
            case 10 -> registrarInvitadoNoAnunciado(actor, notificador);
            case 11 -> registrarIncidente(actor);
            case 12 -> incidenteService.buscarTodos(actor).forEach(output::println);
            case 13 -> generarReporteOperativo(actor);
            case 14 -> generarReporteAuditoria(actor);
            case 15 -> empresaService.buscarTodas(actor).forEach(output::println);
            case 16 -> crearEmpresa(actor);
            case 17 -> actualizarEmpresa(actor);
            case 18 -> eliminarEmpresa(actor);
            case 19 -> usuarioService.buscarTodos(actor).forEach(output::println);
            case 20 -> crearUsuario(actor);
            case 21 -> actualizarUsuario(actor);
            case 22 -> eliminarUsuario(actor);
            case 23 -> crearPersona(actor);
            case 24 -> actualizarPersona(actor);
            case 25 -> eliminarPersona(actor);
            case 26 -> cambiarEstadoAcceso(actor);
            default -> throw new IllegalArgumentException("La opcion no existe.");
        }
    }

    private void registrarEntrada(Usuario actor) throws IOException {
        String documento = leerLineaObligatoria("Documento de identidad: ");
        Persona persona = personaService.buscarPorDocumentoIdentidad(actor, documento);
        output.println("Persona: " + persona);
        if (persona.estadoAcceso() != Persona.EstadoAcceso.ACTIVO) {
            output.println("Acceso denegado: la persona tiene prohibido el ingreso.");
            return;
        }

        List<Visita> aprobadas = visitaService.buscarPorPersona(actor, persona.id()).stream()
                .filter(visita -> visita.estado() == Visita.EstadoVisita.APROBADO)
                .toList();
        if (aprobadas.isEmpty()) {
            output.println("No hay una visita aprobada para esta persona.");
            return;
        }

        Visita visita;
        if (aprobadas.size() == 1) {
            visita = aprobadas.get(0);
        } else {
            output.println("Visitas aprobadas:");
            aprobadas.forEach(output::println);
            int visitaId = leerEntero("Id de la visita que se va a registrar: ");
            visita = aprobadas.stream()
                    .filter(opcion -> opcion.id() == visitaId)
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(
                            "La visita seleccionada no pertenece a esta persona."));
        }

        output.println("Anfitrion: " + visita.funcionarioAnfitrion());
        output.println("Acceso autorizado.");
        output.println("Entrada registrada: " + visitaService.registrarEntrada(actor, visita.id()));
    }

    private void crearEmpresa(Usuario actor) throws IOException {
        String nombre = leerLineaObligatoria("Nombre de la empresa: ");
        String contacto = leerLinea("Contacto principal (opcional): ");
        if (contacto == null) {
            return;
        }
        Empresa empresa = new Empresa(null, nombre, contacto.isBlank() ? null : contacto);
        output.println("Empresa creada: " + empresaService.crear(actor, empresa));
    }

    private void actualizarEmpresa(Usuario actor) throws IOException {
        int empresaId = leerEntero("Id de la empresa: ");
        String nombre = leerLineaObligatoria("Nuevo nombre: ");
        String contacto = leerLinea("Nuevo contacto principal (opcional): ");
        if (contacto == null) {
            return;
        }
        Empresa empresa = new Empresa(
                empresaId, nombre, contacto.isBlank() ? null : contacto);
        output.println("Empresa actualizada: " + empresaService.actualizar(actor, empresa));
    }

    private void eliminarEmpresa(Usuario actor) throws IOException {
        int empresaId = leerEntero("Id de la empresa: ");
        if (confirmar("Eliminar la empresa " + empresaId + "?")) {
            empresaService.eliminar(actor, empresaId);
            output.println("Empresa eliminada.");
        }
    }

    private void crearUsuario(Usuario actor) throws IOException {
        String nombre = leerLineaObligatoria("Nombre del usuario: ");
        String email = leerLineaObligatoria("Correo del usuario: ");
        String contrasena = leerContrasenaTexto("Contrasena inicial: ");
        if (contrasena == null) {
            return;
        }
        Rol rol = elegirRol();
        output.println(
                "Usuario creado: " + usuarioService.crear(actor, nombre, email, contrasena, rol));
    }

    private void actualizarUsuario(Usuario actor) throws IOException {
        int usuarioId = leerEntero("Id del usuario: ");
        String nombre = leerLineaObligatoria("Nuevo nombre: ");
        String email = leerLineaObligatoria("Nuevo correo: ");
        Rol rol = elegirRol();
        boolean activo = leerBooleano("Usuario activo? (s/n): ");
        String nuevaContrasena = null;
        if (leerBooleano("Cambiar la contrasena? (s/n): ")) {
            nuevaContrasena = leerContrasenaTexto("Nueva contrasena: ");
            if (nuevaContrasena == null) {
                return;
            }
        }
        output.println("Usuario actualizado: " + usuarioService.actualizar(
                actor, usuarioId, nombre, email, rol, activo, nuevaContrasena));
    }

    private void eliminarUsuario(Usuario actor) throws IOException {
        int usuarioId = leerEntero("Id del usuario: ");
        if (confirmar("Eliminar el usuario " + usuarioId + "?")) {
            usuarioService.eliminar(actor, usuarioId);
            output.println("Usuario eliminado.");
        }
    }

    private void crearPersona(Usuario actor) throws IOException {
        output.println("1. Trabajador");
        output.println("2. Invitado");
        Persona.TipoPersona tipo = switch (leerEntero("Tipo de persona: ")) {
            case 1 -> Persona.TipoPersona.TRABAJADOR;
            case 2 -> Persona.TipoPersona.INVITADO;
            default -> throw new IllegalArgumentException("El tipo de persona no existe.");
        };
        Empresa empresa = null;
        if (tipo == Persona.TipoPersona.TRABAJADOR) {
            int empresaId = leerEntero("Id de la empresa: ");
            empresa = empresaService.buscarPorId(actor, empresaId);
        }
        String nombre = leerLineaObligatoria("Nombre: ");
        String documento = leerLineaObligatoria("Documento de identidad: ");
        String foto = leerLinea("URL de foto (opcional): ");
        if (foto == null) {
            return;
        }
        Persona persona = new Persona(
                null,
                nombre,
                documento,
                empresa,
                tipo,
                Persona.EstadoAcceso.ACTIVO,
                foto.isBlank() ? null : foto);
        output.println("Persona registrada: " + personaService.crear(actor, persona));
    }

    private void actualizarPersona(Usuario actor) throws IOException {
        int personaId = leerEntero("Id de la persona: ");
        Persona actual = personaService.buscarPorId(actor, personaId);
        String nombre = leerLinea("Nombre [" + actual.nombre() + "]: ");
        if (nombre == null) {
            return;
        }
        String documento = leerLinea("Documento [" + actual.documentoIdentidad() + "]: ");
        if (documento == null) {
            return;
        }
        String foto = leerLinea("URL de foto (vacio conserva, - elimina): ");
        if (foto == null) {
            return;
        }
        String nuevaFoto = actual.urlFoto();
        if (!foto.isBlank()) {
            nuevaFoto = "-".equals(foto.trim()) ? null : foto.trim();
        }
        Persona actualizada = new Persona(
                actual.id(),
                nombre.isBlank() ? actual.nombre() : nombre,
                documento.isBlank() ? actual.documentoIdentidad() : documento,
                actual.empresa(),
                actual.tipoPersona(),
                actual.estadoAcceso(),
                nuevaFoto);
        output.println("Persona actualizada: " + personaService.actualizar(actor, actualizada));
    }

    private void eliminarPersona(Usuario actor) throws IOException {
        int personaId = leerEntero("Id de la persona: ");
        if (confirmar("Eliminar la persona " + personaId + "?")) {
            personaService.eliminar(actor, personaId);
            output.println("Persona eliminada.");
        }
    }

    private void cambiarEstadoAcceso(Usuario actor) throws IOException {
        int personaId = leerEntero("Id de la persona: ");
        output.println("1. Activo");
        output.println("2. Con prohibicion de ingreso");
        Persona.EstadoAcceso estado = switch (leerEntero("Nuevo estado de acceso: ")) {
            case 1 -> Persona.EstadoAcceso.ACTIVO;
            case 2 -> Persona.EstadoAcceso.CON_PROHIBICION_INGRESO;
            default -> throw new IllegalArgumentException("El estado de acceso no existe.");
        };
        output.println(
                "Estado actualizado: " + personaService.cambiarEstadoAcceso(actor, personaId, estado));
    }

    private Rol elegirRol() throws IOException {
        List<Rol> roles = rolRepository.buscarTodos();
        if (roles.isEmpty()) {
            throw new IllegalStateException("No hay roles disponibles en la base de datos.");
        }
        roles.forEach(output::println);
        int rolId = leerEntero("Id del rol: ");
        return roles.stream()
                .filter(rol -> rol.id() == rolId)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el rol con id " + rolId + "."));
    }

    private void preRegistrarInvitado(Usuario actor) throws IOException {
        if (!ROL_FUNCIONARIO.equals(actor.rol().nombre())) {
            throw new SecurityException(
                    "Solo un funcionario de empresa puede pre-registrar invitados.");
        }
        Persona nuevoInvitado = capturarInvitado();
        if (nuevoInvitado == null) {
            return;
        }
        String fechaTexto = leerLinea("Fecha programada (AAAA-MM-DDTHH:MM): ");
        if (fechaTexto == null) {
            return;
        }
        LocalDateTime fechaProgramada = LocalDateTime.parse(fechaTexto.trim());
        String placa = leerLinea("Placa del vehiculo (opcional): ");
        if (placa == null) {
            return;
        }
        Persona invitado = personaService.resolverInvitadoParaVisita(
                actor, nuevoInvitado.documentoIdentidad(), () -> nuevoInvitado);
        Visita visita = visitaService.preRegistrarInvitado(
                actor,
                invitado,
                fechaProgramada,
                placa.isBlank() ? null : placa);
        output.println("Visita pre-registrada y aprobada: " + visita);
    }

    private void registrarIncidente(Usuario actor) throws IOException {
        int visitaId = leerEntero("Id de la visita: ");
        String descripcion = leerLinea("Descripcion del incidente: ");
        if (descripcion == null) {
            return;
        }
        output.println(incidenteService.registrar(actor, visitaId, descripcion));
    }

    private void registrarPaseTemporal(
            Usuario actor, NotificadorConsola notificador) throws IOException {
        int trabajadorId = leerEntero("Id del trabajador: ");
        Persona trabajador = personaService.buscarPorId(actor, trabajadorId);
        int funcionarioId = leerEntero("Id del funcionario anfitrion: ");
        UsuarioReferencia funcionario = usuarioRepository.buscarReferenciaPorId(funcionarioId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el funcionario con id " + funcionarioId + "."));
        Visita solicitud = visitaService.registrarPaseTemporal(
                actor, trabajador, funcionario);
        notificador.vigilarSolicitud(solicitud.id());
        output.println(
                "Solicitud pendiente para " + funcionario.nombre() + ": " + solicitud);
    }

    private void registrarInvitadoNoAnunciado(
            Usuario actor, NotificadorConsola notificador) throws IOException {
        int funcionarioId = leerEntero("Id del funcionario anfitrion: ");
        UsuarioReferencia funcionario = usuarioRepository.buscarReferenciaPorId(funcionarioId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe el funcionario con id " + funcionarioId + "."));
        if (!funcionario.estaActivo()
                || !"Funcionario de Empresa".equals(funcionario.rol().nombre())) {
            throw new IllegalArgumentException(
                    "El anfitrion debe ser un funcionario de empresa activo.");
        }

        Persona nuevoInvitado = capturarInvitado();
        if (nuevoInvitado == null) {
            return;
        }
        String placa = leerLinea("Placa del vehiculo (opcional): ");
        if (placa == null) {
            return;
        }

        Persona invitado = personaService.resolverInvitadoParaVisita(
                actor, nuevoInvitado.documentoIdentidad(), () -> nuevoInvitado);
        Visita solicitud = visitaService.registrarSolicitudNoAnunciada(
                actor, invitado, funcionario, placa.isBlank() ? null : placa);
        notificador.vigilarSolicitud(solicitud.id());
        output.println(
                "Solicitud pendiente enviada a " + funcionario.nombre() + ": " + solicitud);
    }

    private Persona capturarInvitado() throws IOException {
        String nombre = leerLinea("Nombre del invitado: ");
        if (nombre == null) {
            return null;
        }
        String documento = leerLinea("Documento del invitado: ");
        if (documento == null) {
            return null;
        }
        String foto = leerLinea("URL de foto (opcional): ");
        if (foto == null) {
            return null;
        }
        return new Persona(
                null,
                nombre,
                documento,
                null,
                Persona.TipoPersona.INVITADO,
                Persona.EstadoAcceso.ACTIVO,
                foto.isBlank() ? null : foto);
    }

    private void generarReporteOperativo(Usuario actor) throws IOException {
        LocalDateTime desde = leerFecha("Desde (AAAA-MM-DDTHH:MM): ");
        LocalDateTime hasta = leerFecha("Hasta (AAAA-MM-DDTHH:MM): ");
        ReporteService.ReporteOperativo reporte =
                reporteService.generarReporteOperativo(actor, desde, hasta);
        output.println("Visitas encontradas: " + reporte.visitas().size());
        reporte.visitas().forEach(output::println);
        output.println("Incidentes encontrados: " + reporte.incidentes().size());
        reporte.incidentes().forEach(output::println);
    }

    private void generarReporteAuditoria(Usuario actor) throws IOException {
        LocalDateTime desde = leerFecha("Desde (AAAA-MM-DDTHH:MM): ");
        LocalDateTime hasta = leerFecha("Hasta (AAAA-MM-DDTHH:MM): ");
        reporteService.generarReporteAuditoria(actor, desde, hasta).forEach(output::println);
    }

    private LocalDateTime leerFecha(String mensaje) throws IOException {
        String valor = leerLinea(mensaje);
        if (valor == null) {
            throw new IllegalArgumentException("No se recibio la fecha requerida.");
        }
        return LocalDateTime.parse(valor.trim());
    }

    private int leerEntero(String mensaje) throws IOException {
        String valor = leerLinea(mensaje);
        if (valor == null) {
            throw new IllegalArgumentException("No se recibio el valor requerido.");
        }
        return Integer.parseInt(valor.trim());
    }

    private String leerLineaObligatoria(String mensaje) throws IOException {
        String valor = leerLinea(mensaje);
        if (valor == null || valor.isBlank()) {
            throw new IllegalArgumentException("El valor solicitado es obligatorio.");
        }
        return valor.trim();
    }

    private boolean leerBooleano(String mensaje) throws IOException {
        while (true) {
            String respuesta = leerLinea(mensaje);
            if (respuesta == null) {
                throw new IllegalArgumentException("No se recibio la respuesta requerida.");
            }
            switch (respuesta.trim().toLowerCase(Locale.ROOT)) {
                case "s", "si" -> {
                    return true;
                }
                case "n", "no" -> {
                    return false;
                }
                default -> output.println("Responde s o n.");
            }
        }
    }

    private boolean confirmar(String mensaje) throws IOException {
        return leerBooleano(mensaje + " (s/n): ");
    }

    private String leerContrasenaTexto(String mensaje) throws IOException {
        char[] contrasena = leerContrasena(mensaje);
        if (contrasena == null) {
            return null;
        }
        try {
            return new String(contrasena);
        } finally {
            Arrays.fill(contrasena, '\0');
        }
    }

    private String leerLinea(String mensaje) throws IOException {
        if (console != null) {
            return console.readLine("%s", mensaje);
        }
        output.print(mensaje);
        output.flush();
        return input.readLine();
    }

    private char[] leerContrasena(String mensaje) throws IOException {
        if (console != null) {
            return console.readPassword("%s", mensaje);
        }
        String valor = leerLinea(mensaje);
        return valor == null ? null : valor.toCharArray();
    }
}
