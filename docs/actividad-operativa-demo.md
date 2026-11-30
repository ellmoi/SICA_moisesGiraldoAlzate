# Diagnóstico de actividad operativa

Consulta de solo lectura en `sica_zona_acme` el 30 de noviembre de 2026. Las cuatro cuentas de demostración están activas. Las asignaciones efectivas de MySQL eran 24 permisos para administración, 9 para supervisión, 7 para vigilancia y 8 para funcionario.

| Perfil o módulo | Datos disponibles | Alcance y motivo de una vista vacía |
| --- | --- | --- |
| Administración | 48 empresas, 76 cuentas y 1.216 personas. La bitácora tenía 1.308 eventos al medirla. | Los módulos comprueban el permiso de cada categoría. Una bandeja administrativa sin asignaciones propias puede estar vacía aunque existan solicitudes en el complejo. |
| Supervisión | 35 visitas dentro, 26 salidas del día y 5 incidentes en las últimas 48 horas. | El reporte usa el intervalo seleccionado. La ocupación refleja el estado registrado. |
| Vigilancia | 35 entradas del día con visita dentro y otras 26 con salida registrada. Había 20 visitas aprobadas en total. | Puede identificar y registrar movimientos. La semilla concede registrar incidentes, no la consulta de su listado ni la aprobación de solicitudes. |
| Funcionario | 12 solicitudes ordinarias y 8 por olvido asignadas a la cuenta demo. 15 visitas aprobadas tenían fecha futura. | La bandeja consulta ambos estados por el ID del anfitrión y no restringe por fecha. La agenda de Inicio selecciona solo las tres primeras visitas aprobadas futuras del anfitrión. |
| Visitante | Estados de visita persistidos, incluidos aprobado, pendiente, rechazado y finalizado. | La cédula sin QR devuelve una respuesta genérica. Para consultar el estado se requiere una credencial verificable vinculada a la visita. |
| Credenciales | La ficha y la validación pueden usar carné por documento y QR emitido para una visita aprobada. | Un QR inválido se rechaza. La persistencia y revocación individual de la credencial requieren la ampliación correspondiente. |
| Expedientes e imágenes | 711 trabajadores y 505 invitados tienen referencias al catálogo local. Las 76 cuentas internas recurren a una alternativa visual. | Una ficha muestra las secciones autorizadas. Las fotos de cuentas y la galería de evidencias requieren un modelo persistente adicional. |

El historial comprendía 188 fechas distintas y siete meses calendario parciales, del 3 de junio al 7 de diciembre de 2026. Había 330 cierres por salida olvidada y 670 visitas rechazadas a lo largo del historial. La cifra de aprobadas próximas era inferior al objetivo orientativo de 30. Los datos existentes ya permiten mostrar el flujo; no se agregaron filas ni se desplazaron fechas para aumentar el recuento.

La bandeja y la agenda son consultas diferentes. Para diagnosticar un cero, identificar primero el módulo y los filtros visibles; comprobar después el estado efectivo de la cuenta, el permiso y la asignación por ID. El diagnóstico confirmado es que la cuenta de funcionario tiene solicitudes propias. Sin identificar una pantalla concreta y su rango de fechas, un cero observado en otra sesión no se puede atribuir a una causa única.

## Contratos para JavaFX

| Vista | Servicio y respuesta |
| --- | --- |
| Bandeja del anfitrión | `VisitaService.buscarPendientesDeAprobacion(actor)` exige `aprobar_visita`. Incluye las dos clases de pendiente asignadas. `buscarMisVisitas` y `buscarMiVisita` usan `consultar_visita` y sirven para agenda y detalle propios. Un ID ajeno o inexistente se informa como indisponible. |
| Próximas aprobadas | `VisitaService.buscarMisProximasAprobadas(actor, limite)` exige `consultar_visita` y un límite positivo. MySQL filtra por cuenta, estado y fecha, y devuelve solo las próximas filas ordenadas. La agenda visual puede usar un límite de tres sin cargar todo el historial. |
| Trabajador o invitado | `ExpedienteDigitalService.consultarPersona(actor, personaId)` requiere `consultar_persona`. Visitas e incidentes se incluyen según permisos. `consultarVisita` requiere `consultar_visita` y devuelve el registro, los movimientos y, cuando procede, incidentes. |
| Permanencias | `consultarPermanencias(actor, personaId)` exige `consultar_persona` y `consultar_visita`. Devuelve ID de visita, estado y entrada, con salida registrada, cierre automático y duración como campos opcionales. Una regularización conserva su fecha propia y excluye la duración de una salida física. Una visita sin entrada queda fuera del historial de permanencias. |
| Cuenta interna | `UsuarioService.consultarExpediente(actor, usuarioId)` exige `consultar_usuario`. Devuelve la referencia de cuenta y los permisos de su rol. Evitar asociar la cuenta con una persona por coincidencia de nombre. |
| Imágenes y evidencias | `FotoPerfilDemoService.resolverRecurso` admite el catálogo de avatares empaquetados. Una referencia ausente o inválida usa el monograma. La galería puede indicar que aún no hay evidencias almacenadas. |
| Directorio e indicadores | `EmpresaService.buscarTodas(actor)` usa `consultar_empresa`. `PersonaService.buscarTodas` y `VisitaService.buscarDentro` requieren sus permisos respectivos. El recuento de personas registradas se obtiene de su vínculo con la empresa. La ocupación registrada debe contar personas distintas con visita dentro y usar la empresa de la persona como agrupación administrativa. |

Un permiso ausente produce `SecurityException`. Un identificador inválido o inexistente produce un error de argumento en las consultas de detalle. Informar los fallos de persistencia como un error temporal y ejecutar las consultas fuera del hilo de JavaFX.

## Edificios propuestos

El esquema vigente dispone de empresas y de la relación `personas.empresa_id`. La relación empresa–edificio requiere autorización. Propuesta aditiva para la demostración:

- Crear `edificios(id, nombre, descripcion)` con nombre único. Crear `empresa_edificio(empresa_id, edificio_id)` con una clave primaria por empresa para la asignación administrativa inicial y claves foráneas a ambas tablas. Indexar `edificio_id` para el directorio.
- Usar los nombres ficticios Edificio A, B, C y D. Tras autorizar la ampliación, conservar un manifiesto con el ID existente de cada empresa y su edificio. Ejecutar la carga de forma idempotente contra la base demo. Con 48 empresas, una propuesta equilibrada asignaría 12 a cada edificio.
- El contrato propuesto `consultarEdificios(actor)` devolvería ID, nombre y número de empresas; `consultarEdificio(actor, edificioId)` devolvería las empresas ya vinculadas. Ambos requerirían `consultar_empresa`. Los conteos de personas, visitas, ocupación e incidentes exigirían además su permiso de consulta y se calcularían desde las relaciones persistidas.

La futura asignación representa una ubicación administrativa de la empresa. La presencia física de una persona en un edificio queda fuera del alcance del modelo. La migración y la carga no se ejecutaron.

## Consultas para la maduración operativa

| Función | Contrato y alcance |
| --- | --- |
| Agenda | `VisitaService.consultarAgenda(actor, desde, hasta, empresaId, anfitrionId, estado)` requiere `consultar_visita`. Las fechas son inclusivas; la interfaz puede enviar un día, una semana o un mes. Los filtros opcionales utilizan la empresa de la persona, no una empresa anfitriona inferida. El funcionario queda limitado al ID de su cuenta actualmente asignada y un anfitrión ajeno produce `SecurityException`. |
| Emergencias | `VisitaService.consultarIngresosAbiertos(actor, tipo)` requiere `consultar_visita` y `consultar_persona`. Devuelve el ID de visita, ficha de persona (incluida referencia de perfil) y hora de entrada. El tipo permite separar trabajadores e invitados. El funcionario solo recibe ingresos de visitas asignadas. La lista representa presencia registrada. |
| Monitoreo diario | `VisitaService.consultarMovimientosDelDia(actor, dia)` requiere `consultar_visita`. Devuelve eventos fechados con su ID de visita y empresa actual de la persona. Consulta las marcas de movimiento, incluso si la visita se programó para otro día. Distinguir `ENTRADA`, `SALIDA` y `CIERRE_POR_SISTEMA` antes de agregar contadores. La ocupación actual se obtiene del listado de ingresos abiertos. |
| Solicitudes y novedades | Reutilizar `buscarPendientesDeAprobacion` con su asignación por anfitrión y las consultas de incidentes existentes con `consultar_incidente`. La fecha de programación y el aprobador de una visita no sustituyen la marca histórica de aprobación. |
| Reporte operativo por empresa | `ReporteService.generarReporteOperativo(actor, desde, hasta, empresaId)` exige `generar_reporte`, mantiene el rango existente y filtra visitas e incidentes por empresa de la persona. El evento de generación registra el filtro. Para contar entradas y salidas diarias usar la consulta de movimientos. |

La vista puede agregar movimientos por empresa o por tipo y aplicar su propio orden visual. Los contratos siguen respetando el esquema vigente. Los filtros, la impresión y CSV en la interfaz, el simulador con controles de ejecución y el diagnóstico administrativo quedan pendientes de integración. Para un simulador futuro, exigir activación explícita, una base demo identificada y operadores ficticios autenticados por los servicios originales. Conservar los eventos históricos y limitar cada ejecución a datos ficticios.

## Respaldo local de demostración

1. Pausar la carga de datos sintéticos y elegir una carpeta privada fuera del repositorio. Crear una subcarpeta nueva con fecha y hora; detenerse si ya existe.
2. Ejecutar `mysqldump --single-transaction --triggers -h localhost -P PUERTO -u USUARIO -p --result-file="RUTA_NUEVA/sica_zona_acme.sql" sica_zona_acme`, reemplazando los valores de conexión local. Introducir la contraseña en el aviso de MySQL.
3. Conservar junto al respaldo la versión de SICA que contiene los catálogos `src/main/resources/avatars` y `src/main/resources/media`. Registrar su revisión de Git y comprobar que el volcado terminó correctamente antes de darle por válido.
4. Probar la recuperación en una instancia o base aislada. Verificar relaciones, cuentas, auditoría y resolución de avatares. El respaldo conserva las visitas y las referencias de foto. La validación de QR entre reinicios requiere la clave de firma previamente configurada, gestionada por separado. El esquema actual carece de un registro independiente de credenciales emitidas o evidencias fotográficas.
