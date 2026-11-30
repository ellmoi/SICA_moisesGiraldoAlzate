# Auditoría lógica, calidad y estrés de SICA

Fecha: 2026-12-01

## 1. Alcance

Esta auditoría revisó `dummie.pdf`, `AGENTS.md`, el código Java, el esquema MySQL,
JUnit, Maven, GitHub Actions y el estado local de Git sin modificar producción.
No se ejecutaron pruebas destructivas ni escrituras en la base operativa.

Se comprobó la conexión JDBC con `--check-db`, pero no se realizó el smoke live
en la base operativa. Las pruebas con la propiedad `sica.demo.smoke=true`
quedan pendientes para una base aislada o autorización explícita.

## 2. Evidencia de ejecución

| Comando | Resultado verificable |
|---|---|
| `mvn -B "-Dsica.demo.smoke=false" "-Dtest=ConsultaVisitanteServiceTest" test` | 4 pruebas, 0 fallos, 0 errores. |
| `mvn -B "-Dsica.demo.smoke=false" test` | 119 pruebas, 0 fallos, 0 errores, 2 smoke omitidos. |
| `mvn -B exec:java "-Dexec.args=--check-db"` | Conexión y esquema disponibles; 4 roles encontrados. |
| `mvn -B dependency:list -DincludeScope=runtime -DexcludeTransitive=false` | Dependencias directas y transitivas inventariadas. |
| `git diff --check` | Sin errores de espacios o conflictos. |

## 3. Matriz de trazabilidad

| Requisito | Funcionalidad | Evidencia de código | Prueba | Resultado |
|---|---|---|---|---|
| Invitado prerregistrado | Solicitud aprobada | `VisitaService.preRegistrarInvitado` | `VisitaServiceTest` | Unitario aprobado |
| Invitado no anunciado | Solicitud pendiente | `VisitaService.registrarSolicitudNoAnunciada` | `VisitaServiceTest` | Unitario aprobado |
| Pase temporal | Solicitud puntual por olvido | `VisitaService.registrarPaseTemporal` | `VisitaServiceTest` | Unitario aprobado |
| Entrada y salida | Check-in/check-out | `VisitaService.registrarEntrada/registrarSalida` | `VisitaServiceTest` | Unitario aprobado |
| Salida olvidada | Regularización de entrada nueva | `JdbcVisitaRepository.registrarEntradaConRegularizacion` | `VisitaServiceTest.cierraAutomaticamente...` | Unitario aprobado; MySQL vivo pendiente |
| RBAC | Permisos granulares | `AutorizacionService`, `rol_permisos` | `AutorizacionServiceTest`, `BusquedaSicaServiceTest` | Unitario aprobado |
| Cuenta inactiva | Denegar login y operación | `AutenticacionService`, `AutorizacionService` | Pruebas de autenticación/autorización | Aprobado |
| Auditoría | Operaciones críticas y eventos | `JdbcAuditoriaTransaccion`, triggers SQL | `JdbcAuditoriaTransaccionTest` | Diseño aprobado; trigger live pendiente |
| Concurrencia | Bloqueo y estado esperado | `FOR UPDATE`, `UPDATE ... AND estado_visita_id = ?` | Prueba simulada de transición concurrente | No sustituye dos sesiones MySQL |
| Consola | Entrada alternativa | `presentation.Main`, `presentation.console` | `ConsolaSicaTest` | Aprobado |
| MVC / SOLID | Separación por paquetes | `domain`, `application`, `infrastructure`, `presentation` | Compilación y suite JUnit | Cumple en estructura |
| Lambdas / Stream | Consultas y proyecciones | Servicios y vistas JavaFX | Compilación y pruebas | Uso real identificado |
| Git Flow | Rama de integración | Rama `develop`, remotes configurados | Estado Git | Configurado; no se hizo merge/push |
| Conventional Commits | Entregable documental | README y historial local | Inspección Git | Pendiente validar solo en commits futuros |

## 4. Prueba concurrente añadida

Se añadió una prueba determinista en
`ConsultaVisitanteServiceTest.limitaIntentosConcurrentesSinDejarPasarMasDeOchoConsultas`.

Método:

- 20 tareas iniciadas simultáneamente con `CountDownLatch`.
- Mismo token válido y mismo documento.
- Ejecutor fijo de 20 hilos.
- Timeout de 5 segundos por respuesta.

Resultado:

- 8 consultas devuelven `APROBADA`.
- 12 consultas devuelven `INTENTOS_AGOTADOS`.
- Ejecución aprobada en 4 pruebas de la clase.

Esta prueba verifica el límite compartido dentro de una instancia de servicio.
No verifica dos procesos o dos equipos consultando al mismo tiempo.

## 5. Hallazgos clasificados

### P0

No se confirmó un P0. Esto no significa que el sistema haya sido probado en
concurrencia MySQL real o en hardware de producción.

### P1

1. **Concurrencia real MySQL no ejecutada**
   - Evidencia: existen bloqueos `FOR UPDATE` y estados esperados en
     `JdbcVisitaRepository`, pero las pruebas concurrentes de servicios usan
     repositorios simulados.
   - Riesgo: aprobar/rechazar o registrar entradas simultáneamente puede mostrar
     resultados no comparables con el comportamiento real de InnoDB.
   - Corrección propuesta: ejecutar en una base aislada dos conexiones JDBC
     concurrentes con latches; validar estado final y auditoría.
   - Responsable: Codex + Copilot.

2. **Smoke live MySQL/JavaFX omitido**
   - Evidencia: `InicioDemoMySqlTest` contiene dos pruebas, ambas omitidas al
     desactivar `sica.demo.smoke`.
   - Riesgo: login, paneles por rol y notificaciones no tienen evidencia live
     de la ejecución actual.
   - Corrección propuesta: ejecutar en base aislada con
     `-Dsica.demo.smoke=true` y datos sintéticos.
   - Responsable: Copilot + Antigravity.

3. **Inmutabilidad live de auditoría no comprobada**
   - Evidencia: el esquema define triggers `BEFORE UPDATE/DELETE`, pero no se
     ejecutó un intento controlado de modificación.
   - Riesgo: una diferencia SQL, permisos o triggers no instalados impediría
     demostrar el requisito.
   - Corrección propuesta: verificar en base aislada UPDATE/DELETE y la relación
     commit-operación/auditoría.
   - Responsable: Codex.

4. **La contraseña de aplicación existe en un archivo local**
   - Evidencia: `src/main/resources/config.properties` contiene `db.password`
     local y está excluido por `.gitignore`.
   - Riesgo: exposición si el archivo se empaqueta o comparte.
   - Corrección propuesta: usar `SICA_DB_PASSWORD`, permisos mínimos sobre el
     archivo local y rotación si fue expuesta.
   - Responsable: usuario/Codex.

### P2

1. **Ejecutores estáticos no compartidos con una rutina de cierre global**
   - Evidencia: varias vistas usan `ExecutorService` estáticos con hilos daemon
     y no todas exponen `shutdown`.
   - Riesgo: trabajo pendiente al cambiar de sesión o mantener vistas reemplazadas.
   - Corrección propuesta: agrupar ejecutores en una clase administrada por
     `SicaApplication` y cerrar al cerrar ventana/sesión.
   - Responsable: Antigravity + Codex.
   - Estado: no confirmado como fuga; requiere medición en proceso.

2. **Dashboard y vistas siguen concentrando responsabilidades**
   - Evidencia: `DashboardView.java` es extremadamente grande y mezcla navegación,
     composición visual, consultas y operaciones.
   - Riesgo: costo de mantenimiento y errores durante cambios simultáneos.
   - Corrección propuesta: mantener extracciones incrementales y reutilizables.
   - Responsable: Antigravity.

3. **Sin medición automatizada de cobertura**
   - Evidencia: no existe JaCoCo ni reporte de cobertura en el workflow.
   - Riesgo: pasar muchas pruebas no demuestra qué rutas críticas están cubiertas.
   - Corrección propuesta: incorporar JaCoCo solo después de coordinar `pom.xml`,
     generando reportes sin bloquear el umbral inicial.
   - Responsable: Copilot.

4. **Pruebas reales de carga no ejecutadas**
   - Evidencia: no hay entorno aislado ni métrica de 5, 10, 20 y 50 sesiones.
   - Riesgo: no se conocen tiempos, deadlocks, agotamiento de conexiones ni
     errores bajo carga.
   - Responsable: Copilot + Codex.

### P3

1. README y documentación consolidada deben seguir verificaciones posteriores.
2. Capturas visuales no son sustituto de una ejecución visual automatizada.
3. Los logs deben seguir evitando tokens QR y contraseñas reales.

## 6. Seguridad y datos

Resultados revisados:

- Las sentencias críticas usan `PreparedStatement`.
- Las contraseñas nuevas usan BCrypt.
- Los servicios comprueban permisos y estado de cuenta vigente.
- Las consultas de solicitudes filtran por funcionario anfitrión.
- Los QR usan HMAC-SHA256 y el token no contiene nombre ni documento.
- Las exportaciones neutralizan fórmulas al iniciar una celda con caracteres
  peligrosos.
- `config.properties` está excluido de Git.

Limitaciones:

- No se realizó un escaneo externo de vulnerabilidades por falta de una herramienta
  de dependencia instalada y una base actualizada en este entorno.
- No se pudo probar escalada entre empresas contra MySQL vivo sin una base aislada.
- No se verificó una API externa ni hardware físico.

## 7. Rendimiento y recursos

Diseño observado:

- Las consultas principales usan filtros SQL y parámetros.
- La búsqueda usa paginación y límites.
- Las vistas usan tareas en segundo plano y actualización discreta.
- La notificación GUI usa un scheduler con cierre explícito.
- Los ejecutores estáticos no tienen una rutina global de cierre.

Sin medición real:

- No se reportan tiempos de respuesta ni operaciones por segundo.
- No se declara consumo de memoria.
- No se declara cantidad real de consultas SQL por pantalla.
- No se declara ausencia de N+1 sin medición y EXPLAIN.

## 8. Automatizaciones

Las automatizaciones revisadas separan demostración y producción mediante
componentes y banderas existentes. Las pruebas no deben modificarse para
ocultar fallos. La ejecución live requiere datos aislados.

Pendiente:

- Verificar cancelación y cierre de tareas JavaFX.
- Verificar deduplicación bajo múltiples actualizaciones.
- Verificar que el reloj de monitoreo se detiene al cambiar de vista.
- Verificar que no queden temporizadores después de cerrar sesión.

## 9. GitHub Actions

Estado revisado:

- Java 21 de Temurin.
- Maven con caché.
- Permisos `contents: read`.
- Checkout sin credenciales persistidas.
- Smoke deshabilitado en CI.

No se declaró éxito remoto. Solo una ejecución real de GitHub Actions puede
confirmar el workflow.

## 10. Base de datos aislada y carga

Plan mínimo no ejecutado por falta de base aislada:

1. Crear base temporal con el esquema y datos sintéticos.
2. Ejecutar dos guardas sobre el mismo documento y visita.
3. Ejecutar aprobación y rechazo concurrentes sobre una solicitud.
4. Reutilizar el mismo pase temporal en dos sesiones.
5. Cambiar permisos entre sesiones y repetir una operación crítica.
6. Cerrar sesión mientras una consulta está activa.
7. Ejecutar regularización de salida olvidada con dos guardas.
8. Registrar estados finales, eventos de auditoría y errores.

Carga recomendada:

- 5, 10, 20 y 50 sesiones concurrentes.
- Operaciones mixtas de consulta, entrada, salida y aprobación.
- Medir tiempo medio, percentil 95, errores, timeouts, conexiones activas,
  deadlocks y uso de memoria.
- Detener al detectar bloqueo prolongado o errores de recursos.

## 11. Estado final

Evidencia completa disponible:

- Compilación de 92 fuentes principales y 30 fuentes de prueba.
- Suite aislada actual: 119 pruebas, 0 fallos, 0 errores, 2 smoke omitidos.
- Nueva prueba concurrente determinista aprobada.
- Conexión JDBC y 4 roles confirmados.
- `git diff --check` aprobado.

No declarados:

- Concurrencia real en MySQL.
- Pruebas live de los cuatro roles.
- Auditoría trigger live.
- Prueba visual de todas las ventanas.
- Métricas de carga.
- Existencia remota exitosa de GitHub Actions.
