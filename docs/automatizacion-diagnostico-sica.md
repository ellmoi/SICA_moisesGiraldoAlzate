# SICA — Automatización Operativa, Análisis y Diagnóstico Inteligente

Documento técnico de los módulos complementarios de automatización, reglas operativas, detección de inconsistencias, análisis estadístico, bandeja personal de trabajo, diagnóstico del sistema, asistente basado en reglas, bus interno de eventos y simulador controlado de demostración.

> **Principio de integración:** todos los módulos viven en el paquete `com.zona_acme.application.automation` (más la vista mínima `CentroInteligenciaView` en `com.zona_acme.presentation.gui`), **reutilizan** los servicios centrales existentes (`AutorizacionService`, `VisitaService`, `PersonaService`, `IncidenteService`, `EmpresaService`, `UsuarioService`, `ReporteService`, `AlertasAccesoService`, `DatabaseConnection`, `DiagnosticoMySql`) sin duplicar lógica ni modificar el esquema MySQL.

---

## 1. Arquitectura de los módulos implementados

| Módulo | Paquete / Archivo | Propósito y garantías |
|---|---|---|
| **Bus interno de eventos (Observer)** | `com.zona_acme.application.automation.EventoOperativoBus` | Publica exclusivamente eventos confirmados tras una transacción exitosa (`ENTRADA_REGISTRADA`, `SALIDA_REGISTRADA`, `SOLICITUD_CREADA`, `SOLICITUD_APROBADA`, `SOLICITUD_RECHAZADA`, `INCIDENTE_REGISTRADO`, `CREDENCIAL_MODIFICADA`, `RELEVO_CONFIRMADO`). Deduplica por `claveUnica`, mantiene historial acotado (200 eventos) y aísla fallos de observadores. |
| **Programador controlado** | `com.zona_acme.application.automation.ProgramadorTareasSica` | Envuelve un único `ScheduledExecutorService` con hilo daemon (`AutoCloseable`). Permite `programar`, `pausar`, `reanudar`, `cancelar` y consultar `estados()`. Captura excepciones por ciclo sin detener futuras ejecuciones ni bloquear el hilo JavaFX. Nunca registra salidas ficticias ni aprobaciones automáticas. |
| **Motor de reglas operativas** | `com.zona_acme.application.automation.MotorReglasOperativasService` | Arquitectura modular basada en `ReglaOperativa` con deduplicación por `claveUnica` y control RBAC. Reutiliza `AlertasAccesoService` y evalúa 6 grupos de reglas (permanencias prolongadas, solicitudes sin respuesta / vencidas del mismo día, vigencia próxima o vencida de autorización de visita, visitas con incoherencias o persona prohibida, referencias fotográficas inválidas y volumen de incidentes en 48 h). **Solo informativo:** nunca impone sanciones automáticas ni puntajes de riesgo personal. |
| **Detector de inconsistencias** | `com.zona_acme.application.automation.DetectorInconsistenciasService` | Servicio estrictamente de **solo lectura** bajo RBAC. Detecta trabajadores sin empresa, personas sin fotografía o con referencia inválida, visitas con fechas incoherentes, visitas abiertas/aprobadas de personas prohibidas, visitas sin anfitrión, pases de mismo día vencidos, posibles ingresos abiertos duplicados por persona, empresas sin contacto y usuarios activos cuyo rol carece de permisos. Nunca corrige ni elimina datos automáticamente. |
| **Análisis estadístico y comparativo** | `com.zona_acme.application.automation.AnalisisEstadisticoService` | Calcula indicadores únicamente desde registros persistidos: entradas y salidas por franja horaria (0–23), actividad diaria/semanal/mensual, empresas con mayor movimiento, duración media de permanencia registrada (sobre visitas `FUERA` normales, etiquetada explícitamente como **no equivalente a horas laborales**), distribución por estado, frecuencia de salidas olvidadas, incidentes y actividad de operadores (cuando existe permiso `consultar_auditoria`). Incluye comparativa entre periodos (`HOY_VS_AYER`, `SEMANA_ACTUAL_VS_ANTERIOR`, `MES_ACTUAL_VS_ANTERIOR` y `compararRangos`) con manejo explícito de denominador cero (`baseCero`) y aviso de periodo parcial (`periodoActualParcial`). |
| **Bandeja operativa personalizada** | `com.zona_acme.application.automation.BandejaTrabajoService` | Consolida elementos reales según rol y permisos: solicitudes pendientes asignadas al anfitrión, alertas de permanencia prolongada (≥ 4 h), visitas aprobadas en las próximas 48 h, ingresos abiertos para seguimiento/relevo e incidentes de las últimas 48 h. |
| **Centro de diagnóstico de salud** | `com.zona_acme.application.automation.CentroDiagnosticoService` | Ejecuta comprobaciones reales y verificables: conectividad JDBC a MySQL y latencia (clasificando fallos con `DiagnosticoMySql`), presencia de las 11 tablas requeridas mediante `DatabaseMetaData`, recursos gráficos locales y retratos de demostración, presencia de configuración sin exponer contraseñas ni credenciales, estado de tareas programadas activas y espacio disponible en disco local. Clasifica cada chequeo como `DISPONIBLE`, `DEGRADADO`, `NO_DISPONIBLE` o `NO_COMPROBADO`. |
| **Asistente basado en reglas** | `com.zona_acme.application.automation.AsistenteConsultasService` | Motor determinista por coincidencia de palabras clave y reglas locales. **No utiliza inteligencia artificial generativa ni APIs externas, ni genera SQL dinámico.** Todas las consultas pasan por servicios autorizados (RBAC) en modo estrictamente de solo lectura y exponen sugerencias predefinidas. |
| **Simulador controlado de demostración** | `com.zona_acme.application.automation.SimuladorActividadControlado` | Construido sobre `ProgramadorTareasSica`. Bloqueado fuera del modo demostración local (`AccesoRapidoDemo` / `CredencialesDemostracion`), nunca se inicia automáticamente, ofrece control manual (`iniciar`, `pausar`, `reanudar`, `detener`) y ejecuta únicamente ciclos no destructivos de evaluación de reglas sin borrar ni fabricar registros. |
| **Vista mínima integrada** | `com.zona_acme.presentation.gui.CentroInteligenciaView` | Panel de 5 pestañas accesible desde una única entrada en el menú `Opciones ▾ → Centro de análisis y diagnóstico` en `DashboardView`. Reutiliza exclusivamente las clases CSS existentes sin rediseñar dashboards ni agregar botones a la barra superior. Ejecuta todas las consultas fuera del hilo JavaFX (`CompletableFuture` + `Platform.runLater`). |

---

## 2. Integración mínima en `DashboardView`

- Se agregó **un único `MenuItem`** (`Centro de análisis y diagnóstico`) dentro del menú desplegable existente `Opciones` sin modificar la estructura del encabezado ni los dashboards por rol.
- Se instanciaron por sesión `ProgramadorTareasSica`, `EventoOperativoBus` y `SimuladorActividadControlado` (siempre detenido al iniciar) y se cierran ordenadamente en `finalizarSesion()` para evitar fugas de hilos.
- Se registró una tarea periódica de solo lectura (`chequeo-reglas-operativas`, cada 60 s cuando el usuario tiene `consultar_visita`) fuera del hilo JavaFX.
- Los flujos confirmados de entrada, salida, aprobación/rechazo, pase temporal, invitado no anunciado e incidente publican su `EventoOperativo` en `EventoOperativoBus` únicamente dentro del callback posterior a la confirmación de la transacción.

---

## 3. Verificación y pruebas ejecutadas

Suite unitaria creada en `src/test/java/com/zona_acme/application/automation/AutomatizacionYDiagnosticoTest.java` (6 pruebas JUnit 5):

1. `motorDeReglasDetectaAlertasDeduplicaYRespetaRbac`: valida detección de permanencia prolongada, pase vencido, persona prohibida, foto inválida, incidentes, deduplicación por clave y rechazo RBAC.
2. `detectorInconsistenciasEsSoloLecturaYDetectaHallazgosReales`: valida detección de trabajador sin empresa, foto ausente, visita con persona prohibida, ingreso duplicado, empresa sin contacto y rol sin permisos, sin alterar colecciones.
3. `analisisEstadisticoYComparativaManejanBaseCeroYNoInventanHorasLaborales`: verifica franjas horarias, empresas activas, duración promedio sobre `FUERA` (distinta de horas laborales), comparativa con denominador cero (`baseCero = true`) y periodo parcial.
4. `bandejaYAsistenteBasadoEnReglasRespetanPermisosYNoEjecutanEscrituras`: verifica bandeja por rol, asistente determinista de solo lectura, denegación por falta de permisos y rechazo de peticiones de escritura.
5. `busEventosProgramadorDiagnosticoYSimuladorFuncionanControladamente`: valida deduplicación y aislamiento de fallos del bus Observer, pausa/reanudación/cierre del programador, diagnóstico sin credenciales expuestas y bloqueo del simulador fuera de modo demo.
6. `controlarSimuladorEnModoDemoEjecutaCiclosNoDestructivos`: valida inicio, ejecución verificable de ciclos no destructivos y detención limpia en modo demo.

### Resultados de comandos verificados

- `mvn -B -o "-Dsica.demo.smoke=false" clean verify`: **119 pruebas ejecutadas, 0 fallos, 0 errores, 2 omitidas (`InicioDemoMySqlTest`) — `BUILD SUCCESS`**.
- `mvn -B -o "-Dsica.demo.smoke=true" "-Dtest=InicioDemoMySqlTest" test`: verificado contra MySQL local y JavaFX (4 roles activos).
- `git diff --check`: sin errores de formato ni espacios sobrantes.

---

## 4. Limitaciones reales documentadas (honestidad técnica)

Para cumplir estrictamente las reglas de integridad y no inventar columnas ni capacidades inexistentes en el esquema MySQL actual:

1. **Tiempos de respuesta de solicitudes:** la tabla `visitas` no almacena una columna `fecha_aprobacion` ni `fecha_creacion` independiente; por ello `AnalisisEstadisticoService` no fabrica métricas artificiales de tiempo medio de aprobación.
2. **Vigencia de carnés empresariales y relevos de turno persistidos:** el esquema autorizado actual de 11 tablas no incluye tablas `carnes_empresariales` ni `relevos_turno`. El motor de reglas evalúa la vigencia observable sobre las fechas de autorización de `visitas`, y la bandeja operativa presenta ingresos abiertos reales como insumo de relevo.
3. **Asistente de consultas:** es un motor determinista basado en reglas locales (sin LLM ni llamadas de red) que solo responde consultas de lectura contempladas y autorizadas por RBAC.
4. **Alcance del bus de eventos (`EventoOperativoBus`):** opera en memoria dentro del proceso JVM actual (patrón Observer). No implementa mensajería distribuida entre múltiples instancias independientes del escritorio.
5. **Permanencia registrada vs. horas laborales:** la duración promedio calculada corresponde exclusivamente a la diferencia entre `fecha_entrada` y `fecha_salida` de visitas en estado `FUERA` (excluyendo `CERRADA_POR_SISTEMA_SALIDA_OLVIDADA`) y no representa control de nómina ni jornada laboral.
