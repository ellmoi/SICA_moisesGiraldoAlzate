package com.zona_acme.application.automation;

import com.zona_acme.application.AutorizacionService;
import com.zona_acme.application.EmpresaService;
import com.zona_acme.application.PersonaService;
import com.zona_acme.application.UsuarioService;
import com.zona_acme.application.VisitaService;
import com.zona_acme.domain.entity.Empresa;
import com.zona_acme.domain.entity.Persona;
import com.zona_acme.domain.entity.Usuario;
import com.zona_acme.domain.entity.Visita;
import com.zona_acme.domain.entity.Visita.EstadoVisita;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Servicio autorizado y estrictamente no destructivo de detección de inconsistencias operativas.
 * Ejecuta únicamente comprobaciones permitidas por los permisos vigentes del actor y nunca
 * modifica ni elimina registros automáticamente.
 */
public final class DetectorInconsistenciasService {

    public enum Severidad {
        ALTA, MEDIA, BAJA
    }

    public record Inconsistencia(
            String codigo,
            Severidad severidad,
            String entidad,
            Integer registroId,
            String descripcion,
            String recomendacion) {}

    public record InformeInconsistencias(
            LocalDateTime fechaEvaluacion,
            int comprobacionesEjecutadas,
            List<Inconsistencia> hallazgos,
            List<String> comprobacionesOmitidas) {}

    private static final Pattern FOTO_LOCAL = Pattern.compile(
            "^classpath:/(?:media/profiles/portrait|avatars/avatar)-(0[1-9]|1[0-9]|2[0-4])\\.(?:jpg|png)$");

    private final AutorizacionService autorizacion;
    private final PersonaService personasService;
    private final VisitaService visitasService;
    private final EmpresaService empresasService;
    private final UsuarioService usuariosService;
    private final Clock reloj;

    public DetectorInconsistenciasService(
            AutorizacionService autorizacion,
            PersonaService personasService,
            VisitaService visitasService,
            EmpresaService empresasService,
            UsuarioService usuariosService) {
        this(autorizacion, personasService, visitasService, empresasService, usuariosService, Clock.systemDefaultZone());
    }

    public DetectorInconsistenciasService(
            AutorizacionService autorizacion,
            PersonaService personasService,
            VisitaService visitasService,
            EmpresaService empresasService,
            UsuarioService usuariosService,
            Clock reloj) {
        this.autorizacion = Objects.requireNonNull(autorizacion);
        this.personasService = Objects.requireNonNull(personasService);
        this.visitasService = Objects.requireNonNull(visitasService);
        this.empresasService = Objects.requireNonNull(empresasService);
        this.usuariosService = Objects.requireNonNull(usuariosService);
        this.reloj = Objects.requireNonNull(reloj);
    }

    public InformeInconsistencias diagnosticar(Usuario actor) {
        Set<String> permisos = autorizacion.permisosDe(actor);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        LocalDate hoy = ahora.toLocalDate();

        List<Inconsistencia> hallazgos = new ArrayList<>();
        List<String> omitidas = new ArrayList<>();
        int ejecutadas = 0;

        // 1. Comprobaciones de personas (relaciones, fotos)
        if (permisos.contains("consultar_persona")) {
            ejecutadas += 2;
            List<Persona> personas = personasService.buscarTodas(actor);
            for (Persona p : personas) {
                if (p.tipoPersona() == Persona.TipoPersona.TRABAJADOR && p.empresa() == null) {
                    hallazgos.add(new Inconsistencia(
                            "TRABAJADOR_SIN_EMPRESA", Severidad.ALTA, "personas", p.id(),
                            "Trabajador " + p.nombre() + " (" + p.documentoIdentidad() + ") sin empresa vinculada.",
                            "Asociar el trabajador a su empresa desde el módulo Personas."));
                }
                if (p.urlFoto() == null || p.urlFoto().isBlank()) {
                    hallazgos.add(new Inconsistencia(
                            "FOTO_FALTANTE", Severidad.BAJA, "personas", p.id(),
                            "Persona " + p.nombre() + " (" + p.documentoIdentidad() + ") sin referencia de foto.",
                            "Asignar retrato local autorizado si se requiere identificación visual."));
                } else if (!FOTO_LOCAL.matcher(p.urlFoto().trim()).matches() || !existeRecursoClasspath(p.urlFoto())) {
                    hallazgos.add(new Inconsistencia(
                            "FOTO_REFERENCIA_INVALIDA", Severidad.MEDIA, "personas", p.id(),
                            "Referencia fotográfica no verificable para " + p.nombre() + ".",
                            "Reemplazar por una referencia local permitida o limpiar el campo."));
                }
            }
        } else {
            omitidas.add("Relaciones y fotografías de personas (requiere consultar_persona)");
        }

        // 2. Comprobaciones de visitas (fechas, doble ingreso abierto, solicitudes sin anfitrión, persona prohibida)
        if (permisos.contains("consultar_visita")) {
            ejecutadas += 4;
            List<Visita> visitas = visitasService.buscarTodas(actor);
            Map<Integer, List<Visita>> abiertasPorPersona = new LinkedHashMap<>();

            for (Visita v : visitas) {
                if (v.estado() == EstadoVisita.DENTRO) {
                    abiertasPorPersona.computeIfAbsent(v.persona().id(), k -> new ArrayList<>()).add(v);
                    if (v.fechaEntrada() == null) {
                        hallazgos.add(new Inconsistencia(
                                "VISITA_DENTRO_SIN_ENTRADA", Severidad.ALTA, "visitas", v.id(),
                                "Visita #" + v.id() + " figura Dentro sin fecha de entrada.",
                                "Revisar bitácora de auditoría y corregir con autorización administrativa."));
                    }
                }
                if (v.estado() == EstadoVisita.FUERA && v.fechaSalida() == null) {
                    hallazgos.add(new Inconsistencia(
                            "VISITA_FUERA_SIN_SALIDA", Severidad.MEDIA, "visitas", v.id(),
                            "Visita #" + v.id() + " figura Fuera sin fecha de salida.",
                            "Verificar registro en auditoría."));
                }
                if ((v.estado() == EstadoVisita.PENDIENTE_APROBACION
                        || v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO)
                        && v.funcionarioAnfitrion() == null) {
                    hallazgos.add(new Inconsistencia(
                            "SOLICITUD_SIN_ANFITRION", Severidad.ALTA, "visitas", v.id(),
                            "Solicitud pendiente #" + v.id() + " no tiene funcionario anfitrión asignado.",
                            "Reasignar o rechazar y registrar una nueva solicitud con anfitrión."));
                }
                if (v.estado() == EstadoVisita.PENDIENTE_APROBACION_POR_OLVIDO
                        && !v.fechaVisitaProgramada().toLocalDate().equals(hoy)) {
                    hallazgos.add(new Inconsistencia(
                            "PASE_OLVIDO_FUERA_DE_FECHA", Severidad.MEDIA, "visitas", v.id(),
                            "Pase temporal por olvido #" + v.id() + " corresponde a "
                                    + v.fechaVisitaProgramada().toLocalDate() + " (no aprobable hoy).",
                            "Rechazar la solicitud vencida para limpiar la bandeja del anfitrión."));
                }
                if ((v.estado() == EstadoVisita.APROBADO || v.estado() == EstadoVisita.DENTRO)
                        && v.persona().estadoAcceso() == Persona.EstadoAcceso.CON_PROHIBICION_INGRESO) {
                    hallazgos.add(new Inconsistencia(
                            "VISITA_CON_PERSONA_RESTRINGIDA", Severidad.ALTA, "visitas", v.id(),
                            "Visita #" + v.id() + " (" + v.estado().nombreEnCatalogo()
                                    + ") asociada a persona con prohibición de ingreso.",
                            "Confirmar en Supervisión; el ingreso permanece bloqueado por regla de negocio."));
                }
            }

            for (Map.Entry<Integer, List<Visita>> entry : abiertasPorPersona.entrySet()) {
                if (entry.getValue().size() > 1) {
                    Visita primera = entry.getValue().getFirst();
                    hallazgos.add(new Inconsistencia(
                            "DOBLE_INGRESO_ABIERTO", Severidad.ALTA, "personas", entry.getKey(),
                            "La persona " + primera.persona().nombre() + " registra "
                                    + entry.getValue().size() + " visitas simultáneas en estado Dentro.",
                            "Auditar y regularizar ingresos duplicados con Supervisión."));
                }
            }
        } else {
            omitidas.add("Consistencia de visitas y movimientos (requiere consultar_visita)");
        }

        // 3. Comprobaciones de empresas
        if (permisos.contains("consultar_empresa")) {
            ejecutadas++;
            for (Empresa emp : empresasService.buscarTodas(actor)) {
                if (emp.contactoPrincipal() == null || emp.contactoPrincipal().isBlank()) {
                    hallazgos.add(new Inconsistencia(
                            "EMPRESA_SIN_CONTACTO", Severidad.BAJA, "empresas", emp.id(),
                            "Empresa " + emp.nombre() + " sin contacto principal registrado.",
                            "Completar el contacto principal en Administración › Empresas."));
                }
            }
        } else {
            omitidas.add("Relaciones de empresas (requiere consultar_empresa)");
        }

        // 4. Comprobaciones de usuarios y permisos de su rol
        if (permisos.contains("consultar_usuario")) {
            ejecutadas++;
            for (Usuario u : usuariosService.buscarTodos(actor)) {
                if (!u.estaActivo()) {
                    continue;
                }
                Set<String> permsRol = usuariosService.consultarExpediente(actor, u.id()).permisosAsignadosAlRol();
                if (permsRol.isEmpty()) {
                    hallazgos.add(new Inconsistencia(
                            "USUARIO_ACTIVO_SIN_PERMISOS", Severidad.ALTA, "usuarios", u.id(),
                            "Cuenta activa " + u.email() + " pertenece a un rol sin permisos asignados.",
                            "Revisar rol_permisos en MySQL o desactivar la cuenta si no está en uso."));
                }
            }
        } else {
            omitidas.add("Permisos de usuarios institucionales (requiere consultar_usuario)");
        }

        return new InformeInconsistencias(ahora, ejecutadas, List.copyOf(hallazgos), List.copyOf(omitidas));
    }

    private static boolean existeRecursoClasspath(String ref) {
        if (ref == null || !ref.startsWith("classpath:")) {
            return false;
        }
        String ruta = ref.substring("classpath:".length()).trim();
        return DetectorInconsistenciasService.class.getResource(ruta) != null;
    }
}
