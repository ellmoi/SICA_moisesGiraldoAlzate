# Estado final de recuperación e integración de SICA

**Fecha de consolidación:** 2026-11-30
**Rama Git actual:** `develop` (HEAD base `0951709`, cambios locales sin commit a la espera de autorización)
**Entorno verificado:** Windows · Java 21 · Maven 3.9+ · JavaFX 21.0.6 · MySQL 8 (`sica_zona_acme`)

---

## 1. Resumen ejecutivo

Tras detenerse el agente paralelo (Codex) antes de completar la integración final de sus últimos servicios, pruebas, CI y documentación, se auditó completamente el repositorio local, se conservó íntegramente todo el trabajo válido existente (sin reiniciar ni perder cambios), se completó la integración extremo a extremo entre las capas `application`, `infrastructure` y `presentation.gui`, se reparó el flujo de GitHub Actions, se añadieron las pruebas unitarias faltantes, se verificó la aplicación completa en vivo contra MySQL para los cuatro roles y se consolidó la documentación técnica.

---

## 2. Qué completó Codex antes de detenerse

1. **Servicios y consultas de negocio nuevas y extendidas:**
   - `BusquedaSicaService`, `BusquedaSicaRepository` y `JdbcBusquedaSicaRepository` (búsqueda paginada por 9 categorías con autorización RBAC previa, filtro por anfitrión para `Funcionario de Empresa` y `SOLICITUDES`, y escape seguro de comodines SQL `%` y `_`).
   - `AlertasAccesoService` (detección determinista y sin duplicados de permanencias prolongadas a partir de ingresos abiertos reales en MySQL).
   - `ExportacionSicaService` (exportación CSV UTF-8 de ingresos abiertos con neutralización contra inyección de fórmulas y evento inmutable `SOLICITUD_EXPORTACION_INGRESOS_ABIERTOS` en auditoría).
   - `FotoPerfilDemoService` y `FotoPerfilRepository` (asignación controlada de referencias locales de foto de perfil para personas de demostración).
   - Extensión de `UsuarioService.consultarExpediente(...)` (consulta segura de expediente de usuario incluso para cuentas inactivas sin exponer `passwordHash`).
   - Extensión de `ExpedienteDigitalService.consultarPermanencias(...)` y de `VisitaService` / `JdbcVisitaRepository` (`consultarAgenda`, `consultarMovimientosDelDia`, `consultarIngresosAbiertos`, `buscarMisProximasAprobadas`).
   - Ajustes en `AutorizacionService`, `ReporteService` y `PreferenciasAprendizaje`.
2. **Pruebas y documentación iniciadas por Codex:**
   - `AlertasAccesoServiceTest`, `ExportacionSicaServiceTest`, `FotoPerfilDemoServiceTest`, ampliaciones en `ExpedienteDigitalServiceTest`, `ReporteServiceTest`, `UsuarioServiceTest`, `PreferenciasAprendizajeTest` e `InicioDemoMySqlTest`.
   - `docs/actividad-operativa-demo.md` y actualizaciones en `docs/expedientes-digitales.md`.
   - Borrador inicial de `.github/workflows/ci.yml`.

---

## 3. Qué quedó incompleto al detenerse Codex

1. **Cableado extremo a extremo en la GUI:**
   - `ServiciosSica` no exponía `BusquedaSicaService`, `AlertasAccesoService` ni `ExportacionSicaService`.
   - `SicaApplication` no instanciaba ni inyectaba esos tres servicios ni la ruta al modo quiosco de visitantes (`ModoQuioscoVisitanteView`).
   - `DashboardView` no tenía conectadas las vistas de Operación Inteligente (`PorteriaInteligenteView`, `BuscadorUniversalDialog`, `CentroAlertasView`, `GestionVehiculosView`, `RelevoTurnosView`) ni el diálogo de exportación CSV auditada (`ExportacionDocumentalDialog`) en Centro de Emergencias / Ocupación / Reportes.
   - `PortalVisitanteView` no ofrecía la transición opcional a `ModoQuioscoVisitanteView`.
2. **Pruebas faltantes:**
   - Faltaba la prueba unitaria dedicada `BusquedaSicaServiceTest` para validar permisos RBAC por categoría, filtro por anfitrión y validaciones de consulta/paginación de forma aislada.
3. **Flujo de GitHub Actions con versiones inexistentes:**
   - `.github/workflows/ci.yml` referenciaba `actions/checkout@v7` y `actions/setup-java@v6`, versiones inexistentes que fallarían al ejecutarse en GitHub Actions.
4. **Documentación desincronizada:**
   - `README.md` contenía conteos de pruebas desactualizados y contradictorios (`98`, `69`, `97`), numeración duplicada (`## 12.`), sin documentar la integración final ni el flujo de CI.
   - Faltaba el informe consolidado `docs/estado-final-sica.md`.

---

## 4. Qué recuperó, corrigió, implementó e integró este agente

### 4.1 Integración arquitectónica y funcional
- **`ServiciosSica` y `SicaApplication`:** inyección por constructor de `BusquedaSicaService` (respaldado por `JdbcBusquedaSicaRepository`), `AlertasAccesoService` y `ExportacionSicaService`, además de la navegación de `PortalVisitanteView` hacia `ModoQuioscoVisitanteView` (`mostrarQuioscoVisitantes()`).
- **`DashboardView` y `CentroEmergenciasView`:**
  - Integración completa y estrictamente controlada por permisos RBAC en menú superior y panel de centros ejecutivos de:
    - **Portería Inteligente** (`mostrarPorteriaInteligenteAsync`, con callbacks reales de entrada, salida, invitado no anunciado, pase temporal, expediente, carné, relevo y centro completo de identificación, más limpieza de temporizador en `detenerMonitoreoActivo()`).
    - **Buscador Universal (`Ctrl+K`)** (`mostrarBuscadorUniversal` + `abrirResultadoBusquedaGlobal` redirigiendo cada categoría a su expediente o tabla resaltada) preservando el **Centro de Comandos (`Ctrl+Shift+K`)**.
    - **Centro de Alertas de Seguridad** (`mostrarCentroAlertasAsync` alimentado por `AlertasAccesoService`, visitas, incidentes y personas restringidas).
    - **Gestión Visual de Vehículos** (`mostrarGestionVehiculosAsync`).
    - **Relevo de Turnos de Vigilancia** (`mostrarRelevoTurnosAsync`).
    - **Exportación CSV auditada de ocupación** (`mostrarExportacionCsvOcupacion`) disponible desde **Reportes**, **Centro de Emergencias**, **Ocupación registrada** y barra ejecutiva únicamente con permiso `generar_reporte`.
- **`.github/workflows/ci.yml`:** corregido a versiones estables `actions/checkout@v4` y `actions/setup-java@v4`, conservando `permissions: contents: read`, `persist-credentials: false`, Temurin Java 21 y `mvn -B -Dsica.demo.smoke=false clean verify`.

### 4.2 Experiencia visual, retratos sintéticos y datos de demostración
- **24 retratos corporativos de estudio sintéticos** (`src/main/resources/media/profiles/portrait-01..24.jpg` a `320×320` y `src/main/resources/media/thumbs/thumb-01..24.jpg` a `80×80`, con `manifest.json` y lista blanca estricta local en `AvataresSica`, coherencia por género y compatibilidad con `classpath:/avatars/avatar-01..24.png`).
- **Fichas visuales estructuradas** (`FichasDetalleSica`, `IconosSica`, `ComponentesSica`) eliminando bloques de `TextArea` en tablas paginadas, fijando altura uniforme de filas (`54 px`) y mostrando mini-líneas de tiempo y QR reales.
- **Vistas ejecutivas y operativas completas:** `CentroMonitoreoView`, `CentroEmergenciasView`, `CalendarioVisitasView`, `CalendarioAsistenciaView`, `MapaEdificiosView`, `ModoPresentacionView`, `PorteriaInteligenteView`, `BuscadorUniversalDialog`, `ModoQuioscoVisitanteView`, `CentroAlertasView`, `GestionVehiculosView`, `RelevoTurnosView` y `ExportacionDocumentalDialog`.
- **Simulación realista de 6 meses** (`simulacion-6-meses.sql`) cargada y verificada en `sica_zona_acme`: 48 empresas, 76 usuarios (12 activos), 1.216 personas, 8.637 visitas, 67+ incidentes, 1.290+ eventos de auditoría y 0 anomalías de integridad.

### 4.3 Pruebas y documentación
- Creado `BusquedaSicaServiceTest` (3 pruebas unitarias de RBAC, alcance por anfitrión y validaciones de entrada/paginación).
- Consolidados `README.md` y este informe `docs/estado-final-sica.md`.

---

## 5. Pruebas automatizadas ejecutadas y resultados

| Comando ejecutado | Alcance | Resultado |
|---|---|---|
| `mvn -B -o "-Dsica.demo.smoke=false" clean verify` | Compilación limpia (87 fuentes principales + 30 fuentes de prueba), 28 clases de prueba aisladas y empaquetado JAR | **BUILD SUCCESS** · **Tests run: 108, Failures: 0, Errors: 0, Skipped: 2** (`InicioDemoMySqlTest` omitido intencionalmente en modo CI sin BD) |
| `mvn -B -o exec:java "-Dexec.args=--check-db"` | Conectividad JDBC real y validación de esquema en MySQL `sica_zona_acme` | **BUILD SUCCESS** · `Conexion y esquema disponibles. Roles encontrados: 4` |
| `mvn -B -o "-Dsica.demo.smoke=true" "-Dtest=InicioDemoMySqlTest" test` | Prueba en vivo contra MySQL + JavaFX para los 4 roles, bandeja por anfitrión (20 solicitudes propias), agenda (3 próximas), monitoreo (87 movimientos hoy, 35 ingresos abiertos), `BusquedaSicaService` con escape `%_` y `PortalVisitanteView` | **BUILD SUCCESS** · **Tests run: 2, Failures: 0, Errors: 0, Skipped: 0** |

**Total verificado:** **108 / 108 pruebas en verde** (106 aisladas + 2 smoke en vivo contra MySQL).

---

## 6. Verificaciones visuales realizadas

Todas las vistas principales y nuevas fueron renderizadas en vivo a `1366×768` contra MySQL real y revisadas visualmente sin desbordamientos, textos truncados ni errores de contraste (tema claro y tema oscuro):

- Expedientes, credenciales y portales: `docs/images/10-expediente-digital.png`, `11-plantillas-credenciales.png`, `12-portal-visitante.png`, `26-modo-quiosco-visitante.png`, `29-calendario-asistencia.png`.
- Tablas y fichas estructuradas (claro y oscuro): `14-usuarios-ficha-y-tabla.png`, `16-visitas-ficha-timeline-qr.png`, `17-empresas-incidentes-fichas.png`, `18-tema-oscuro-fichas.png`.
- Centros ejecutivos y mapas: `19-centro-monitoreo.png`, `20-centro-emergencias.png`, `21-calendario-visitas.png`, `22-edificios-interactivos.png`, `23-modo-presentacion.png`.
- Operación inteligente: `24-porteria-inteligente.png`, `25-buscador-universal-ctrlk.png`, `27-centro-alertas.png`, `28-gestion-vehiculos.png`, `30-relevo-turnos.png`.

---

## 7. Ítems que requieren autorización de esquema, arquitectura o dependencias

Ninguno de los siguientes puntos fue alterado unilateralmente para respetar `AGENTS.md`, `dummie.pdf` y la integridad del esquema SQL:

1. **Tablas `edificios` y `empresa_edificio`:** requeridas si se desea persistir la ubicación física por torre/piso de cada empresa (hoy `MapaEdificiosView` declara explícitamente una agrupación organizativa A–D).
2. **Tabla `relevos_turno`:** requerida si se desea almacenar historial inmutable de actas de relevo entre guardas (hoy `RelevoTurnosView` calcula indicadores reales desde MySQL y permite imprimir el acta sin guardar en BD).
3. **Tablas `evidencias` y `carnes_empresariales`:** requeridas para adjuntos de incidentes/visitas y vigencias/revocaciones de carné desacopladas del estado de acceso de `personas`.
4. **Librería PDF en `pom.xml`:** requerida para exportar archivos `.pdf` nativos (hoy la aplicación soporta impresión documental vía `PrinterJob` de JavaFX y exportación CSV UTF-8 auditada).
5. **Hardware / SDK de cámara y biometría 1:1:** requerido para captura en vivo desde webcam o verificación biométrica real (sin simulaciones falsas).
6. **Microservicio HTTPS interno (Escenario B):** requerido para escaneo móvil de visitantes sin exponer MySQL.

---

## 8. Pendientes de ejecución o decisión del usuario

1. **Publicación remota:** la actualización se prepara en la rama local `develop`. El push y el merge requieren autorización explícita.
2. **Primera ejecución remota de GitHub Actions:** `.github/workflows/ci.yml` está validado localmente con `mvn -B -Dsica.demo.smoke=false clean verify`, pero solo se ejecutará en los runners de GitHub cuando el usuario autorice el `push`.
3. **Verificación opcional con hardware físico:** lectores de código de barras/QR tipo *keyboard wedge* y pruebas de impresora física.

---

## 9. Inventario de archivos modificados y creados

### Modificados (29 archivos)
- **Documentación e imágenes:** `README.md`, `docs/expedientes-digitales.md`, `docs/mejoras-visuales-demo.md`, `docs/images/10-expediente-digital.png`, `docs/images/11-plantillas-credenciales.png`
- **Aplicación y dominio:** `AutorizacionService.java`, `ExpedienteDigitalService.java`, `ReporteService.java`, `UsuarioService.java`, `VisitaService.java`, `VisitaRepository.java`
- **Persistencia:** `JdbcPersonaRepository.java`, `JdbcVisitaRepository.java`
- **Interfaz gráfica y estilos:** `AvataresSica.java`, `CentroIdentificacionView.java`, `ComponentesSica.java`, `DashboardView.java`, `ExpedienteDigitalView.java`, `PortalVisitanteView.java`, `PreferenciasAprendizaje.java`, `ServiciosSica.java`, `SicaApplication.java`, `src/main/resources/styles/sica.css`
- **Pruebas existentes ampliadas:** `ExpedienteDigitalServiceTest.java`, `ReporteServiceTest.java`, `UsuarioServiceTest.java`, `AvataresSicaTest.java`, `InicioDemoMySqlTest.java`, `PreferenciasAprendizajeTest.java`

### Creados (nuevos)
- **CI:** `.github/workflows/ci.yml`
- **Documentación:** `docs/actividad-operativa-demo.md`, `docs/estado-final-sica.md`, `docs/images/14..30-*.png` (16 capturas verificadas)
- **Aplicación / Dominio / Persistencia:** `AlertasAccesoService.java`, `BusquedaSicaService.java`, `ExportacionSicaService.java`, `FotoPerfilDemoService.java`, `BusquedaSicaRepository.java`, `FotoPerfilRepository.java`, `JdbcBusquedaSicaRepository.java`
- **Interfaz gráfica:** `BuscadorUniversalDialog.java`, `CalendarioAsistenciaView.java`, `CalendarioVisitasView.java`, `CentroAlertasView.java`, `CentroEmergenciasView.java`, `CentroMonitoreoView.java`, `ExportacionDocumentalDialog.java`, `FichasDetalleSica.java`, `GestionVehiculosView.java`, `IconosSica.java`, `MapaEdificiosView.java`, `ModoPresentacionView.java`, `ModoQuioscoVisitanteView.java`, `PorteriaInteligenteView.java`, `RelevoTurnosView.java`
- **Recursos visuales locales:** `src/main/resources/media/profiles/portrait-01..24.jpg`, `src/main/resources/media/thumbs/thumb-01..24.jpg`, `src/main/resources/media/manifest.json`
- **Pruebas nuevas:** `AlertasAccesoServiceTest.java`, `BusquedaSicaServiceTest.java`, `ExportacionSicaServiceTest.java`, `FotoPerfilDemoServiceTest.java`, `OperacionInteligenteGuiTest.java`

---

## 10. Estado de Build, MySQL y Git

### Continuación incremental del 1 de diciembre de 2026

El trabajo se recuperó en el único worktree de `develop`, con cuatro commits locales sobre `origin/develop` y el índice de Git vacío. La búsqueda de `dummie.pdf` dentro del proyecto quedó sin coincidencias. Se revisaron las integraciones y el historial local junto con la documentación disponible.

| Tarea | Estado encontrado | Solución y componente reutilizado | Archivo | Prueba y estado |
| --- | --- | --- | --- | --- |
| Buscador Ctrl+K | Las categorías y destinos ya estaban integrados. Durante el debounce seguía seleccionable un resultado anterior. | Invalidar lista y selección al editar, cambiar categoría o cerrar. Usar una tarea JavaFX cancelable sobre el ejecutor y servicio existentes. | `BuscadorUniversalDialog.java` | Pruebas dirigidas y comprobación gráfica con MySQL de solo lectura. Editar la búsqueda vació la selección y deshabilitó Abrir inmediatamente. |
| Confirmación de movimientos | Portería ya preparaba la siguiente atención. Un error al releer movimientos podía ocultar que la escritura anterior sí se había confirmado. | Usar la visita devuelta por el servicio transaccional como confirmación. Refrescar movimientos por separado y actualizar solo la instancia original de Portería si sigue activa. | `DashboardView.java` | Compilación y suite aislada. Escrituras reales y fallo de la recarga pendientes de prueba en base aislada. |
| Avisos y ventana | Los avisos de solicitud ya enlazan al registro. La navegación conserva una escena por instancia. | Se conservan `NotificadorGui` y `SicaApplication`. | Integraciones existentes | La comprobación anterior pasó en navegación pública con dos ventanas. El cambio autenticado de roles sigue pendiente en una base aislada. |
| Filtros, medios y estructura | Las tablas ya conservan selección al refrescar. Algunas rutas reconstruyen la tabla al volver. Los recursos de retratos y miniaturas ya están disponibles. | Se conservan archivos y datos existentes. Restaurar filtros entre todos los destinos y validar impresión física siguen pendientes. | `ComponentesSica.java`, `src/main/resources/media/` | Inspección de cambios y verificación de huellas de recursos. |

La verificación local de MySQL usa la configuración existente. `MySQL80` estaba detenido y `MySQL80N` activo. El puerto 3306 estaba atendido por otro PID. Se autenticaron las cuatro cuentas sintéticas con BCrypt y se consultaron sus permisos. La base local tenía una cuenta activa por rol y dos solicitudes propias en la bandeja del funcionario. Las comprobaciones fueron de solo lectura y la auditoría de autenticación se capturó en memoria.

Se comprobaron 24 retratos y 24 miniaturas. Sus huellas coincidieron con las copias de `target/classes`. El esquema y los scripts de datos quedaron fuera de los cambios de esta continuación. El build integral de Maven pasó con 124 pruebas aprobadas y dos integraciones optativas omitidas. Las ocho pruebas dirigidas pasaron y `git diff --check` salió limpio.

#### Ubicaciones para la sustentación

- `infrastructure/database/DatabaseConnection.java` contiene el Singleton JDBC y la precedencia de variables de entorno.
- `presentation/gui/SicaApplication.java`, método `crearServicios`, compone la aplicación e inyecta repositorios en los servicios.
- `domain/repository` contiene los contratos Repository. `infrastructure/persistence/JdbcVisitaRepository.java` implementa transacciones, bloqueo de filas y auditoría. `JdbcAuditoriaTransaccion.java` agrupa persistencia y auditoría de otras entidades.
- `application/AutenticacionService.java` valida BCrypt. `AutorizacionService.java` consulta la cuenta y sus permisos efectivos. `TransicionesVisita.java` define las transiciones compartidas.
- `presentation/gui/BuscadorUniversalDialog.java` usa `ExecutorService` y `Task`. `application/automation/ProgramadorTareasSica.java` contiene el programador de tareas. `VisitaService.java` contiene ejemplos de lambdas y Stream API en agenda, movimientos e historial.

### Registro anterior

- **Maven Build:** `BUILD SUCCESS` (`mvn -B -o -Dsica.demo.smoke=false clean verify`, Java 21, JAR `target/sica-1.0-SNAPSHOT.jar` generado sin errores).
- **MySQL local (`sica_zona_acme`):** la ejecución previa verificó las cuatro cuentas y la actividad demo. En la comprobación más reciente, el servidor rechazó la conexión TCP. Compilación, empaquetado y 106 pruebas aisladas pasaron. Queda pendiente repetir las dos pruebas en vivo cuando la conexión esté disponible.
- **Git:** verificación local en la rama `develop` con `git diff --check`. La publicación se realiza por separado.
