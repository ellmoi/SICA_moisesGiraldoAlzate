# Roles y permisos de SICA

La matriz representa los permisos sembrados por `data.sql` en una base nueva. Las cuentas activas reciben los permisos vigentes de `roles`, `permisos` y `rol_permisos`, verificados por `AutorizacionService` en cada operación. Las cargas de actividad demo aportan registros sintéticos. La selección del espacio de trabajo orienta la presentación y el panel toma el rol de la cuenta autenticada.

**A** Superusuario · **S** Supervisor de Seguridad · **G** Guarda de Seguridad · **F** Funcionario de Empresa.

| Permiso | Roles semilla | Módulo o pantalla | Servicio y operación | Alcance y controles | Auditoría | Suite relacionada |
| --- | --- | --- | --- | --- | --- | --- |
| `consultar_empresa` | A, S, F | Empresas | `EmpresaService.buscarTodas / buscarPorId` | Catálogo de empresas | Lectura | EmpresaServiceTest |
| `crear_empresa` | A | Empresas | `EmpresaService.crear` | Empresa nueva; datos válidos | Escritura auditada | EmpresaServiceTest |
| `actualizar_empresa` | A | Empresas | `EmpresaService.actualizar` | Empresa existente | Escritura auditada | EmpresaServiceTest |
| `eliminar_empresa` | A | Empresas | `EmpresaService.eliminar` | Empresa existente; integridad de referencias | Escritura auditada | EmpresaServiceTest |
| `consultar_usuario` | A | Usuarios | `UsuarioService.buscarTodos / buscarPorId` | Cuentas internas | Lectura | UsuarioServiceTest |
| `crear_usuario` | A | Usuarios | `UsuarioService.crear` | Cuenta nueva; contraseña BCrypt y rol | Escritura auditada | UsuarioServiceTest |
| `actualizar_usuario` | A | Usuarios | `UsuarioService.actualizar` | Cuenta existente y reglas de actualización | Escritura auditada | UsuarioServiceTest |
| `eliminar_usuario` | A | Usuarios | `UsuarioService.eliminar` | Cuenta existente; integridad de referencias | Escritura auditada | UsuarioServiceTest |
| `consultar_persona` | A, S, G, F | Personas e identificación | `PersonaService.buscarTodas / buscarPorId / buscarPorDocumentoIdentidad` | Fichas de personas; historial requiere además consultar_visita | Lectura | PersonaServiceTest |
| `crear_persona` | A, G, F | Personas | `PersonaService.crear` | Ficha nueva y documento único | Escritura auditada | PersonaServiceTest |
| `actualizar_persona` | A, F | Personas | `PersonaService.actualizar` | Ficha existente; el estado usa su operación específica | Escritura auditada | PersonaServiceTest |
| `eliminar_persona` | A | Personas | `PersonaService.eliminar` | Ficha existente; integridad de referencias | Escritura auditada | PersonaServiceTest |
| `cambiar_estado_acceso` | A, S | Seguridad y personas | `PersonaService.cambiarEstadoAcceso` | Persona existente y cambio de estado | Escritura auditada | PersonaServiceTest |
| `bloquear_persona` | A, S | Seguridad y personas | `PersonaService.cambiarEstadoAcceso` | Prohibir el ingreso requiere también cambiar_estado_acceso | Escritura auditada | PersonaServiceTest |
| `consultar_visita` | A, S, G, F | Visitas, agenda e identificación | `VisitaService.buscarTodas / buscarPorId / buscarMisVisitas / buscarMiVisita` | Consultas generales por permiso; agenda propia por anfitrión | Lectura | VisitaServiceTest |
| `registrar_visita` | A, G, F | Solicitudes y portería | `VisitaService.preRegistrarInvitado / registrarSolicitudNoAnunciada / registrarPaseTemporal` | Anfitrión activo, tipo de persona y estado de acceso según el flujo | Escritura auditada | VisitaServiceTest |
| `aprobar_visita` | A, F | Bandeja y credenciales | `VisitaService.buscarPendientesDeAprobacion / aprobar; IdentificacionAccesoService.emitirQrParaVisita` | Pendientes y decisiones del anfitrión; QR requiere consulta y visita aprobada | Decisión auditada | VisitaServiceTest |
| `rechazar_visita` | A, F | Bandeja | `VisitaService.rechazar` | Solicitud pendiente asignada al anfitrión | Escritura auditada | VisitaServiceTest |
| `check_in` | A, G | Portería | `VisitaService.registrarEntrada; IdentificacionAccesoService.registrarEntradaPorQr` | Visita aprobada y acceso habilitado; puede regularizar salida olvidada | Escritura auditada | VisitaServiceTest |
| `check_out` | A, G | Portería | `VisitaService.registrarSalida` | Visita en estado Dentro | Escritura auditada | VisitaServiceTest |
| `consultar_incidente` | A, S | Incidentes | `IncidenteService.buscarPorId / buscarPorVisita / buscarTodos` | Incidentes registrados, con vínculo a visita | Lectura | IncidenteServiceTest |
| `registrar_incidente` | A, S, G | Incidentes | `IncidenteService.registrar` | Visita existente y descripción | Escritura auditada | IncidenteServiceTest |
| `generar_reporte` | A, S | Reportes | `ReporteService.generarReporteOperativo` | Agregados del intervalo | Generación auditada | ReporteServiceTest |
| `generar_reporte_auditoria` | A, S | Reportes | `ReporteService.generarReporteAuditoria` | Eventos del intervalo | Generación auditada | ReporteServiceTest |

Las suites indicadas cubren reglas de esos servicios. La matriz no equivale a una ejecución exhaustiva de cada combinación de permiso y rol.

## Correspondencia con dummie.pdf

- Los cuatro perfiles siguen siendo agrupaciones de permisos asignables desde MySQL. El visitante es una persona que usa una consulta pública limitada, sin cuenta ni rol adicional.
- El prerregistro exige un funcionario anfitrión, además de `registrar_visita`. Las solicitudes sin aviso y por olvido de carné se envían al funcionario asignado; solo él puede decidirlas. La regularización de una salida olvidada continúa dentro de la transacción de entrada.
- Tener permiso de aprobación no permite decidir solicitudes ajenas. El Superusuario conserva consultas globales y su bandeja de decisiones sigue limitada a su asignación como anfitrión.
- La ocupación representa entradas y salidas registradas. El esquema no vincula al usuario funcionario a una empresa ni registra una ubicación física. La agenda puede limitarse por anfitrión con una relación real del modelo. Un filtro por empresa del funcionario requeriría una relación aprobada.

## Integración de los espacios

- **Superusuario:** empresas, usuarios, personas y reportes según permisos.
- **Supervisor:** movimientos registrados, incidentes, restricciones y reportes según permisos.
- **Guarda:** identificación, entrada, salida, solicitudes especiales y registro de incidentes. La semilla permite registrar incidentes y reserva su consulta a otros roles.
- **Funcionario:** usar `VisitaService.buscarMisVisitas(actor)` para agenda, indicadores e historial. Para el detalle, usar `buscarMiVisita(actor, visitaId)`. Ambos exigen `consultar_visita` y aplican la relación de anfitrión en MySQL. Un ID ajeno y uno inexistente reciben el mismo resultado de indisponibilidad. Reutilizar `buscarPendientesDeAprobacion(actor)` para la bandeja.
- **Visitante:** usar el contrato de `ConsultaVisitanteService` para avisos de estado por cédula y QR verificados. Las fotografías, los datos privados, las decisiones y los movimientos quedan fuera del resultado público.

Antigravity puede consumir el contrato de agenda sin modificar el catálogo de permisos. Los accesos directos a detalles de agenda, búsqueda, favoritos y atajos deben conservar el mismo alcance. Las pantallas generales que todavía llaman a `buscarTodas` aplican el permiso de consulta general y requieren revisión al integrar el espacio del funcionario. Las pruebas nuevas cubren los contratos de agenda, no toda la navegación JavaFX.
