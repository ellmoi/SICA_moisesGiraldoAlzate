# Auditoría central de calidad de SICA

Fecha: 2026-11-30

## 1. Alcance y fuentes

Fuentes revisadas:

- `dummie.pdf`: disponible en `C:\Users\moi\Documents\02_CAMPUSLANDS\01_Software_General\06_Java\dummie\dummie.pdf`.
- `AGENTS.md`.
- `README.md`.
- `pom.xml`.
- Código fuente principal y 30 clases de prueba.
- `src/main/resources/db/schema.sql`, `data.sql`, `actividad-demo.sql` y `simulacion-6-meses.sql`.
- `.github/workflows/ci.yml`.
- Estado de Git y configuración local.

No se modificaron archivos de producción durante esta auditoría. La inspección visual estática no sustituye una ejecución manual real.

## 2. Resumen ejecutivo

| Área | Estado | Evidencia |
|---|---|---|
| Compilación y pruebas aisladas | Conforme | `mvn -B "-Dsica.demo.smoke=false" test`: 125 pruebas registradas, 123 aprobadas, 0 fallos, 0 errores, 2 smoke omitidos. |
| Conexión MySQL | Conforme con limitación | `mvn -B exec:java "-Dexec.args=--check-db"` devolvió `Conexion y esquema disponibles. Roles encontrados: 4`. |
| Servicio MySQL | Conforme | `MySQL80` detenido y deshabilitado; `MySQL80N` en ejecución y automático. |
| Esquema y RBAC | Conforme | Roles, permisos, unión rol-permiso, usuarios, empresas, personas, visitas, incidentes y auditoría están definidos en `schema.sql`. |
| Flujo de cuatro roles | Parcialmente comprobado | Las pruebas unitarias cubren RBAC y varios casos de visita; las pruebas smoke en vivo están configuradas pero omitidas sin `sica.demo.smoke=true`. |
| Auditoría inmutable | Conforme en diseño | Triggers bloquean UPDATE y DELETE sobre `bitacora_auditoria`; las operaciones críticas usan transacciones y eventos en el servicio. |
| Concurrencia real | Parcial | Existe `FOR UPDATE`, validación de estado esperado y transacciones JDBC. Falta una prueba concurrente real contra MySQL en una base aislada. |
| GitHub Actions | Parcialmente verificable | Workflow existente usa acciones `checkout@v4` y `setup-java@v4`, Java 21 y Maven. Solo puede verificarse en GitHub después de una ejecución remota. |
| Git | Requiere coordinación | Rama `develop` con cambios locales y archivos sin seguimiento. No hay cambios staged. No se realizaron commit, push, merge ni operaciones destructivas. |

## 3. Matriz de cumplimiento

| Funcionalidad | Requisito | Estado | Evidencia | Prueba | Resultado | Prioridad | Responsable |
|---|---|---|---|---|---|---|---|
| Arquitectura MVC | dummie | Cumple | `domain`, `application`, `infrastructure`, `presentation/gui` | Compilación Maven | Aprobado | P2 | Equipo |
| Java 21 / Maven / JavaFX / MySQL | dummie | Cumple | `pom.xml`, `SicaApplication.java`, `DatabaseConnection.java` | `mvn test` y `--check-db` | Aprobado | P2 | Codex |
| RBAC granular | dummie | Cumple en código | `AutorizacionService`, tablas `roles/permisos/rol_permisos` | `AutorizacionServiceTest`, `BusquedaSicaServiceTest` | Aprobado | P1 | Codex |
| Login correcto | dummie | Cumple unitariamente | `AutenticacionService` | `AutenticacionServiceTest` | Aprobado | P1 | Copilot |
| Login incorrecto e inexistente | dummie | Cumple unitariamente | `AutenticacionService` | `AutenticacionServiceTest` | Aprobado | P1 | Copilot |
| Cuenta inactiva | dummie | Cumple unitariamente | `AutenticacionService`, `AutorizacionService` | Pruebas de autenticación y autorización | Aprobado | P1 | Copilot |
| Invitado prerregistrado | dummie | Cumple unitariamente | `VisitaService.preRegistrarInvitado` | `VisitaServiceTest` | Aprobado | P1 | Codex |
| Invitado no anunciado | dummie | Cumple unitariamente | `VisitaService.registrarSolicitudNoAnunciada` | `VisitaServiceTest` | Aprobado | P1 | Codex |
| Pase temporal por olvido | dummie | Cumple unitariamente | `VisitaService.registrarPaseTemporal` | `VisitaServiceTest` | Aprobado | P1 | Codex |
| Aprobación y rechazo | dummie | Cumple unitariamente | `VisitaService.aprobar/rechazar` | `VisitaServiceTest` | Aprobado | P1 | Codex |
| Entrada y salida | dummie | Cumple unitariamente | `VisitaService.registrarEntrada/registrarSalida` | `VisitaServiceTest` | Aprobado | P1 | Codex |
| Salida olvidada | dummie | Cumple unitariamente | `registrarEntradaConRegularizacion`, `FOR UPDATE` | `VisitaServiceTest` | Unitario aprobado; MySQL vivo pendiente | P1 | Codex |
| Concurrencia | dummie | Parcial | Estado esperado y bloqueos en `JdbcVisitaRepository` | Prueba falsa `noSobrescribeUnaTransicionConcurrente` | No demuestra dos sesiones reales | P1 | Codex + Copilot |
| Rollback | dummie | Cumple unitariamente | `JdbcAuditoriaTransaccion` | `JdbcAuditoriaTransaccionTest` | Aprobado con proxies JDBC | P1 | Copilot |
| Auditoría inmutable | dummie | Cumple en código | Triggers de `schema.sql` y repositorio JDBC | Inspección SQL y pruebas transaccionales | Evidencia parcial sin ejecución live de triggers | P1 | Codex |
| Hashes BCrypt | dummie | Cumple | `UsuarioService`, `AutenticacionService` | `AutenticacionServiceTest`, `UsuarioServiceTest` | Aprobado | P1 | Codex |
| SQL parametrizado | Seguridad | Cumple mayormente | `PreparedStatement` en repositorios JDBC | Inspección estática | Sin hallazgo básico de concatenación de parámetros | P1 | Codex |
| Filtrado por anfitrión | dummie | Cumple unitariamente | `VisitaService.buscarPendientes...` | `VisitaServiceTest`, smoke SQL configurado | Aprobado unitario; smoke live omitido | P1 | Codex |
| Fotografías | Mejora | Parcial | `url_foto`, `AvataresSica`, `FotoPerfilDemoService` | `AvataresSicaTest`, `FotoPerfilDemoServiceTest` | Aprobado unitariamente | P2 | Antigravity + Codex |
| Expedientes | Mejora | Parcial | `ExpedienteDigitalService/View` | `ExpedienteDigitalServiceTest` | Aprobado unitariamente; UI live no ejecutada | P2 | Antigravity + Codex |
| QR y carnés | Mejora | Parcial | `CredencialQrService`, `GeneradorQrSica` | Pruebas QR y GUI | Aprobado unitariamente | P2 | Codex + Antigravity |
| Buscador | Mejora | Cumple unitariamente | `BusquedaSicaService/Repository/Dialog` | `BusquedaSicaServiceTest` | Aprobado | P2 | Codex |
| Quiosco | Mejora | No comprobado visualmente | `ModoQuioscoVisitanteView`, `PortalVisitanteView` | Smoke live omitido | Pendiente ejecución MySQL/JavaFX | P2 | Antigravity |
| Alertas | Mejora | Cumple unitariamente | `AlertasAccesoService` | `AlertasAccesoServiceTest` | Aprobado | P2 | Codex |
| Vehículos | Mejora | Parcial | `GestionVehiculosView` y campos de placa existentes | Sin prueba funcional dedicada | Pendiente integración/live | P2 | Antigravity + Codex |
| Calendario | Mejora | Parcial | `CalendarioVisitasView`, `CalendarioAsistenciaView` | Sin smoke visual dedicado | Pendiente ejecución manual | P2 | Antigravity |
| Relevos | Mejora | Diseño no persistente | `RelevoTurnosView` | Sin escritura en BD | La persistencia requiere autorización de esquema | P2 | Codex |
| Exportación | Mejora | Cumple unitariamente | `ExportacionSicaService/Dialog` | `ExportacionSicaServiceTest` | Aprobado unitariamente | P2 | Codex |
| CI de GitHub | Entregable | Configurado, no ejecutado | `.github/workflows/ci.yml` | Solo revisión local | Ejecución remota pendiente | P2 | Copilot |

## 4. Hallazgos priorizados

### P0

- Ninguno confirmado.

### P1

1. **Pruebas smoke de MySQL/JavaFX omitidas en la ejecución actual.**
   - Evidencia: `InicioDemoMySqlTest` ejecutó 2 pruebas con propiedad falsa y ambas quedaron omitidas.
   - Riesgo: no se confirma visual ni funcionalmente el dashboard de los cuatro roles, ni el filtrado real por anfitrión.
   - Acción: ejecutar con `-Dsica.demo.smoke=true` usando una base aislada o una base local autorizada.

2. **Concurrencia real no demostrada.**
   - Evidencia: existen `FOR UPDATE`, bloqueos pesimistas y comparación de estado esperado, pero los tests concurrentes son repositorios simulados.
   - Riesgo: no se verifican deadlocks, aislamiento, pérdida de actualización ni aprobación simultánea bajo InnoDB.
   - Acción: diseñar dos sesiones JDBC independientes en base aislada y probar aprobación/entrada/salida concurrentes.

3. **Secreto de base de datos presente en `config.properties` local.**
   - Evidencia: el archivo existe y contiene una clave de aplicación. Está ignorado por Git; no apareció como archivo tracked.
   - Riesgo: exposición accidental si el entorno se empaqueta, se comparte o se activa un logger.
   - Acción: preferir variables de entorno o secreto local, limitar permisos del archivo y rotar la contraseña si fue compartida.

4. **Cobertura live de auditoría SQL no ejecutada.**
   - Evidencia: los triggers están definidos, pero no se realizó una operación de escritura ni intentos live de UPDATE/DELETE en la auditoría.
   - Acción: en base aislada verificar que UPDATE y DELETE sean rechazados y que el registro crítico y el cambio operativo sean atomizados.

### P2

1. **El hilo de limpieza de conexiones de MySQL Connector/J tardó en terminar al usar `exec:java`.**
   - Evidencia: Maven mostró que `mysql-cj-abandoned-connection-cleanup` fue interrumpido y permaneció activo durante la comprobación.
   - Riesgo: limitación de proceso Java en herramientas Maven, no confirmada como fuga de la aplicación JavaFX.
   - Acción: cerrar conexiones explícitamente y verificar el proceso JavaFX real antes de atribuirlo a un leak.

2. **No existe comprobación visual automatizada repetible de todas las vistas.**
   - Evidencia: existen capturas documentadas, pero no hay video, reporte Playwright o prueba visual ejecutable.
   - Acción: preparar matriz manual y automatizar flujos críticos sin capturar datos sensibles.

3. **Vehículos, calendarios y relevos requieren verificaciones funcionales y/o esquema adicional.**
   - Evidencia: las vistas existen, pero placas, calendarios y relevos tienen una cobertura live menor que los flujos principales.
   - Acción: confirmar persistencia y alcance con Codex; no presentar como comprobado hasta ejecución real.

### P3

1. Git contiene muchos cambios locales y archivos sin seguimiento. Deben revisarse y separarse por responsabilidad antes de staging.
2. README afirma verificaciones visuales y conteos que deben mantenerse sincronizados con ejecuciones posteriores.

## 5. Seguridad revisada

- **SQL:** las operaciones principales usan `PreparedStatement`; no se encontró concatenación directa de valores de usuario en sentencias críticas durante la inspección acotada.
- **Contraseñas:** las contraseñas nuevas se almacenan como BCrypt. El usuario no es expuesto por `UsuarioReferencia`.
- **RBAC:** los servicios vuelven a consultar permisos y cuentas vigentes en cada operación.
- **Aislamiento por anfitrión:** las consultas de solicitudes y agendas incluyen el ID del usuario funcionario.
- **Configuración:** `config.properties` está ignorado por Git y las variables `SICA_DB_*` tienen prioridad en `DatabaseConnection`.
- **Auditoría:** los triggers impiden modificaciones y borrados, y las operaciones críticas usan commit/rollback junto con el evento.
- **Pendiente:** realizar prueba live de exportación autorizada, filtrado por empresa/anfitrión, sesiones concurrentes y acceso a expedientes ajenos.

## 6. Concurrencia y MySQL

El `--check-db` confirmó esquema y conexión. No se realizaron escrituras. Los servicios siguen activos sin reinicio.

Evidencias de diseño concurrente:

- Transacciones con `setAutoCommit(false)`.
- Commit y rollback explícitos.
- Bloqueos `FOR UPDATE` sobre persona y visita abierta.
- Comparación de estado esperado en `UPDATE visitas`.
- Pruebas unitarias de transición concurrente simulada y auditoría fallida.

No comprobados todavía:

- Dos guardas registrando el mismo acceso.
- Funcionario y guarda resolviendo una solicitud simultáneamente.
- Dos aprobaciones simultáneamente.
- Dos sesiones de la misma cuenta.
- Notificaciones duplicadas bajo concurrencia.
- Cierre de sesión entre operaciones en curso.

## 7. GitHub Actions

Workflow revisado:

- `actions/checkout@v4`.
- `actions/setup-java@v4`.
- Temurin Java 21.
- Caché Maven.
- Permisos mínimos `contents: read`.
- Checkout sin persistencia de credenciales.
- Ejecución de `mvn -B -Dsica.demo.smoke=false clean verify`.

Estado: configurado localmente. No se declara exitoso hasta una ejecución real del workflow remoto.

## 8. Pruebas ejecutadas

| Comando | Resultado |
|---|---|
| `mvn -B "-Dsica.demo.smoke=false" test` | BUILD SUCCESS; 125 pruebas registradas, 123 aprobadas, 0 fallos, 0 errores, 2 smoke omitidas. |
| `mvn -B exec:java "-Dexec.args=--check-db"` | BUILD SUCCESS; conexión y esquema disponibles; 4 roles encontrados. |
| `git diff --check` | Sin errores de espacios o conflictos. |

## 9. Matriz de usabilidad pendiente

Antigravity debe verificar en ejecución real:

- Pasos por operación y navegación por teclado.
- Exceso de botones y acciones contradictorias.
- Consistencia clara/oscura.
- Contraste y foco.
- Fotografías y miniaturas.
- Tablas largas, paginación y selección.
- Adaptación a 1366×768 y ventanas mínimas.
- Estados de carga, vacío, error y éxito.
- Tutorial una sola vez por usuario.
- Centro de ayuda permanente.
- Cierre limpio de temporizadores y listeners.

## 10. Trabajo posterior recomendado

1. Ejecutar smoke live con MySQL aislado o autorizado.
2. Ejecutar pruebas concurrentes deterministas con dos conexiones JDBC.
3. Ejecutar matriz visual de los cuatro roles.
4. Verificar triggers de auditoría con operaciones controladas en base aislada.
5. Documentar y confirmar vehículos, calendarios, relevos y edificios según su persistencia real.
6. Revisar staging y archivos sin seguimiento antes de una integración por Git Flow.
7. Ejecutar el workflow remoto solo después de autorización de push.
