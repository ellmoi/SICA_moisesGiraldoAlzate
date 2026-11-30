# Contratos de servicios de SICA

Los contratos de aplicación se invocan en tareas de fondo en JavaFX. La interfaz conserva el actor autenticado durante la ejecución y descarta resultados de tareas anteriores al cerrar sesión o cambiar de cuenta.

## Conexión y autenticación

- `DatabaseConnection.getConnection()` resuelve `SICA_DB_URL`, `SICA_DB_USER` y `SICA_DB_PASSWORD` antes de consultar las propiedades de la aplicación. Se configura un timeout de conexión de 3 s y uno de lectura del socket de 15 s. Un fallo de comunicación al abrir la conexión permite un segundo intento inmediato. Las sentencias y transacciones tienen su propio resultado y nunca se vuelven a ejecutar desde este mecanismo.
- `DiagnosticoMySql.clasificar(SQLException)` distingue servidor no disponible, credenciales, catálogo inexistente, permisos y consulta. Los repositorios que encapsulan el fallo en `PersistenciaException` conservan la causa SQL. La interfaz puede anunciar el restablecimiento cuando una operación posterior abre la conexión y termina correctamente. Si una escritura falla durante el envío o la confirmación, vuelve a consultar el registro antes de decidir si procede otra acción.
- `AutenticacionService.cuentasDemostracion(demo, rol)` devuelve referencias sin hashes a las cuentas demo conocidas, activas y persistidas para ese rol. Incluye las cuentas activas previstas en el script de simulación cuando están cargadas.
- `AutenticacionService.precargarDemostracion(demo, rol, email)` entrega el correo y la contraseña demo configurada únicamente si la cuenta sigue activa, conserva el rol y pasa BCrypt. El resultado vacío indica que se deben limpiar ambos campos. La verificación BCrypt debe ejecutarse en segundo plano. El ingreso sigue ejecutando `autenticar`, que verifica BCrypt y escribe el evento de auditoría.
- El contrato existente `CredencialesDemostracion.paraRol(rol)` conserva la credencial demo base para el acceso rápido por espacio. El selector visual de múltiples cuentas debe consumir los dos métodos de `AutenticacionService` y usar los controles actuales de contraseña. Con el modo desactivado, el catálogo y la precarga devuelven resultados vacíos.

## Navegación y diagramas

- `SicaApplication` mantiene un `Stage` y una `Scene` por instancia. Antes, `mostrarLogin`, la apertura del panel, el portal y el quiosco asignaban escenas con cuatro tamaños y el login desactivaba pantalla completa. Ahora se cambia la raíz de la escena. Cada raíz conserva su CSS y el panel aplica las preferencias de la cuenta autenticada. El quiosco guarda y restaura el estado de pantalla completa.
- `LoginView` cancela las tareas de precarga que sustituye y limpia los campos de autenticación al salir de la escena. El panel usa su historial por sesión, detiene el monitor y el notificador y quita los aceleradores al cerrar. El quiosco invalida respuestas que llegan después de limpiar la consulta o dejar la escena.

### Identificación y solicitudes

- `PersonaService.resolverInvitadoParaVisita(actor, documento, fichaNueva)` exige permiso de registrar y consultar. Primero consulta la ficha por documento y usa la función de creación únicamente para un documento ausente. La creación exige su propio permiso y conserva la auditoría. Ante una colisión de unicidad se vuelve a leer la ficha sin repetir la escritura. Trabajadores y personas restringidas conservan su flujo de acceso.
- El prerregistro y el invitado no anunciado usan esta operación en JavaFX y consola. En JavaFX el nombre se solicita para una ficha nueva. La creación de persona y el guardado de la visita siguen siendo operaciones auditadas independientes.
- `ResultadoIdentificacion.visitaParaIngreso()` entrega la visita que se puede presentar para ingreso. Una lectura QR conserva su destino específico. Al confirmar en Portería, el token se vuelve a validar antes de llamar a la transición de entrada. Cuando existe un ingreso abierto y el operador puede registrar salida, Portería presenta la salida como acción principal. Un ingreso nuevo aprobado sigue disponible como acción secundaria y conserva la confirmación y las reglas de regularización.

### Integraciones pendientes

Queda por verificar el recorrido completo de login, cierre y cambio repetido de cuenta en una base aislada, junto con las escrituras concurrentes de entrada, salida y solicitudes. El historial actual reconstruye algunas vistas al volver. La conservación de filtros y desplazamiento en todos los destinos, los enlaces por registro desde avisos y la cancelación de las consultas ya enviadas a JDBC requieren completar la integración. El contenido y la persistencia de la bandeja quedan sujetos a los permisos y datos de los módulos existentes.

- `AutorizacionService.permisosDe(actor)` devuelve una colección inmutable de permisos efectivos de la cuenta activa. Vuelve a leer la cuenta y los permisos almacenados en MySQL.
- `VisitaService.consultarContexto(actor, visitaId)` devuelve la visita persistida y las acciones disponibles para el actor. Exige `consultar_visita` y limita a sus propias visitas a los funcionarios. Las decisiones también exigen que el actor sea el anfitrión. La fecha del pase temporal y el estado de acceso de la persona afectan a las acciones de aprobación e ingreso. Cada operación vuelve a validar sus propias condiciones al ejecutarse.
- `ExpedienteDigitalService.consultarVisita`, `consultarHistorial` y `consultarPermanencias` permiten dibujar el estado persistido y sus fechas. El tipo `CIERRE_POR_SISTEMA` representa una regularización por salida olvidada. La hora del cierre es la registrada en el sistema y una salida física requiere su propio registro.
- `UsuarioService.consultarExpediente` devuelve una referencia de cuenta y permisos asignados al rol. `ExpedienteDigitalService.consultarPersona` devuelve una persona y su historial autorizado. Los identificadores de usuario y persona pertenecen a entidades distintas.

## Operación y tableros

| Necesidad | Contrato existente |
| --- | --- |
| Agenda y solicitudes del anfitrión | `VisitaService.consultarAgenda`, `buscarPendientesDeAprobacion`, `buscarMisProximasAprobadas` |
| Monitoreo y emergencias | `VisitaService.consultarMovimientosDelDia` y `consultarIngresosAbiertos`. Las lecturas para funcionarios se filtran por anfitrión en SQL. Un ingreso abierto indica presencia registrada. |
| Operación por empresa y actividad administrativa | `ReporteService.generarReporteOperativo` admite un filtro opcional por empresa, aplicado en SQL para visitas e incidentes. `generarReporteAuditoria` devuelve eventos persistidos con su actor cuando está registrado. Ambos registran la consulta y exigen permiso. |
| Portería y credenciales | `IdentificacionAccesoService.identificarPorDocumento`, `identificarPorCarne` y `identificarPorQr` devuelven identidad, visita, autorización y último movimiento. Los métodos centralizados de ingreso y salida delegan en `VisitaService`. |
| Buscador universal | `BusquedaSicaService.buscar` limita la página y autoriza la categoría. Las solicitudes se filtran por anfitrión. |
| Quiosco | `ConsultaVisitanteService.consultar` devuelve un resultado acotado a la consulta por documento y QR. |
| Alertas de permanencia | `AlertasAccesoService.consultarPermanenciasProlongadas` calcula alertas a partir de entradas abiertas y un umbral. |
| Exportación | `ExportacionSicaService.exportarIngresosAbiertos` escribe un CSV de ingresos abiertos con permiso de exportación operativa. |
| Fotografías demo | `FotoPerfilDemoService` valida referencias de avatares locales. El valor de la ficha de persona es una referencia y la interfaz resuelve el recurso permitido. |

El ingreso bloquea la fila de la persona en MySQL, revalida su estado de acceso y usa la transición esperada. La regularización, el ingreso y su auditoría se escriben en la misma transacción.

## Dependencias de la integración

El esquema disponible contiene placa en la visita y referencias de foto en persona. Para fichas persistidas de edificios, vehículos independientes, relevos y evidencias adjuntas se propone, previa autorización, definir tablas propias con relaciones y permisos granulares. La presencia física verificada y la identidad biométrica requieren fuentes autorizadas. Los indicadores de actividad por operador deben basarse en el actor de los eventos de auditoría, con cobertura limitada a las operaciones auditadas.

La selección de múltiples cuentas, las notificaciones de recuperación, la impresión y la cancelación de tareas en pantalla requieren integración de las vistas. Los indicadores agregados por empresa y operador, la verificación de todos los expedientes y las pruebas de concurrencia con MySQL aislado quedan pendientes. Véase el estado de instalación y la configuración del modo demo en el README.

## Verificación local

- La comprobación gráfica de JavaFX alternó tres veces entre login y portal sin cambiar la escena, el tamaño o la posición. También abrió y cerró el quiosco y verificó que una segunda ventana conservó su escena y su raíz. La comprobación no autenticó cuentas desde la interfaz.
- Se comprobaron por JDBC las cuatro cuentas base con BCrypt, permisos efectivos y auditoría de prueba en memoria. La base local sigue teniendo una cuenta activa por rol y dos solicitudes asignadas al funcionario demo. El catálogo admite más cuentas cuando se carga la simulación en una base aislada.
- Una compilación en una copia temporal ejecutó 120 pruebas con éxito y omitió las dos pruebas optativas de MySQL. La prueba de lectura de MySQL ejecutada por separado pasó y verificó la bandeja, el alcance por anfitrión y los permisos del buscador.

- Connector/J 9.5.0 conectó a `sica_zona_acme` como `sica_app@localhost` en el puerto 3306 y confirmó las 11 tablas. El proceso que atendía el puerto tenía un PID distinto al servicio `MySQL80N`. El servicio duplicado `MySQL80` estaba deshabilitado y detenido.
- La base local tenía una sola cuenta activa por rol. Las cuatro cuentas base pasaron el flujo de autenticación con usuarios y permisos de MySQL y auditoría en memoria. La prueba de lectura en MySQL confirmó dos solicitudes propias del funcionario demo, el filtro por anfitrión y los permisos del buscador.
- Los scripts de simulación y las pruebas que escriben en MySQL requieren una base aislada. La búsqueda de `dummie.pdf` dentro del proyecto y en su carpeta superior quedó sin coincidencias.
- Una verificación de Maven pasó con 106 pruebas y 2 omitidas. Después se incorporó al árbol de trabajo `DiagramasSica.java` y la siguiente compilación integral se detuvo porque su `switch` de estados omite `EXPIRADO`. La representación de ese estado requiere un ajuste en la integración visual.
- El backend actualizado compiló por separado con Java 21 y pasó 75 pruebas de aplicación e infraestructura. En MySQL, el filtro JDBC por empresa coincidió con el filtro de referencia para cuatro visitas y un incidente.
