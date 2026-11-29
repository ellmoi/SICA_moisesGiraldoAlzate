# Expedientes digitales

## Consulta disponible en la capa de aplicación

`ExpedienteDigitalService` combina registros de los servicios existentes. Antigravity puede instanciarlo con `PersonaService`, `VisitaService`, `IncidenteService` y `AutorizacionService`.

| Método | Resultado y permisos |
| --- | --- |
| `consultarPersona(actor, personaId)` | Requiere `consultar_persona`. La ficha incorpora visitas con `consultar_visita` e incidentes con ambos permisos de consulta correspondientes. |
| `consultarVisita(actor, visitaId)` | Requiere `consultar_visita`. Incluye anfitrión, aprobador, estado actual y movimientos registrados. Los incidentes requieren `consultar_incidente`. |
| `consultarHistorial(actor, personaId, filtro)` | Requiere `consultar_persona` y `consultar_visita`. Orden descendente por fecha. Acepta fecha inicial y final inclusivas, tipo de movimiento, visita, empresa y estado. Un campo nulo omite ese filtro. |

En las fichas, `Optional.empty()` representa una sección restringida. Una lista presente y vacía representa una sección autorizada sin registros. La empresa para el filtro es la empresa actual de la persona. La visita original carece de una empresa histórica independiente. Las marcas de cierre automático se identifican de forma explícita. La interfaz puede abrir la ficha de la visita a partir del identificador devuelto por el historial.

El campo `personas.url_foto` conserva la referencia heredada. El contrato no implica que la imagen exista o esté autorizada. Evitar cargar automáticamente esa referencia como URL o ruta de archivo. El modelo actual ofrece fechas y estados de visita y una bitácora indexada por tabla e identificador. La consulta de auditoría contextual, el método de identificación y la entrega de imágenes requieren integración adicional.

## Ampliación aditiva propuesta para autorización

Reutilizar las claves de personas, visitas, incidentes y usuarios. Las relaciones propuestas son:

| Tabla nueva | Relaciones y restricciones |
| --- | --- |
| `fotografias` | Identificador, FK a titular y operador, finalidad, fecha, tipo de archivo, tamaño y SHA-256. Contenido BLOB protegido, con versión de clave y referencia a la autorización. Una nueva captura crea una fila independiente. |
| `perfiles_fotograficos` | Una fila por persona con FK compuesta que valida que la foto de perfil corresponde al titular. El reemplazo actualiza el puntero. |
| `movimientos_identificados` | FK a visita y operador, método de identificación, fecha del evento y clave única por visita y tipo de movimiento. Los registros heredados siguen consultables a partir de las marcas de visita. |
| `evidencias_movimiento` | FK al movimiento y a la foto. Restricción de una foto por movimiento en la primera versión. El servicio deriva el titular de la visita bloqueada y vincula la imagen en la misma transacción. |
| `evidencias_incidente` | FK a incidente y foto. El servicio valida el titular por medio de la visita del incidente. |
| `credenciales_acceso` | Titular para carné o visita para QR, FK a quien emite, identificador público único, estado, emisión, vigencia y revocación. Para QR guardar solo la huella del token firmado. La reemisión genera un identificador distinto. |
| `autorizaciones_fotograficas` | Titular, finalidad, alcance, versión del aviso, fecha, constancia de autorización y revocación. Validar vigencia antes de capturar o recuperar una imagen. |

Usar permisos granulares de lectura y escritura por finalidad para estas tablas. La plantilla del carné puede versionarse como recurso de la aplicación y generar la representación con nombre, empresa, categoría, foto autorizada y un código de credencial opaco. La vigencia se muestra cuando está registrada. Una plantilla biométrica requeriría una autorización y un diseño propios.

La opción propuesta es BLOB en MySQL con tamaño y dimensiones máximos, formatos JPEG o PNG validados y metadatos innecesarios eliminados. Permite confirmar en una sola transacción la visita, el movimiento, la evidencia y la auditoría, y respaldar datos y relaciones juntos. Aumenta el tamaño de MySQL y de sus respaldos, por lo que las fichas deben consultar metadatos y solicitar el contenido en una operación separada. Una carpeta protegida reduciría el tamaño de MySQL, con el costo de coordinar respaldos, comprobar integridad de referencias y compensar fallos entre disco y base. Mantener `url_foto` para compatibilidad y migrar referencias heredadas solo tras verificar origen, titular y autorización.

La entrada por QR debe consumir la credencial y confirmar el movimiento bajo las protecciones transaccionales existentes. La falla al guardar una evidencia exigida debe revertir todo el cambio. Mantener la opción manual del flujo cuando la evidencia sea opcional. Registrar en auditoría identificadores y acciones, excluyendo imágenes y tokens. Probar en una base aislada la concurrencia, el rollback, las restricciones referenciales, el acceso por rol y la conservación de evidencias al cambiar la foto de perfil.

## Privacidad y despliegue

Zona Acme debe aprobar las finalidades, los plazos de retención por categoría y el procedimiento de autorización, consulta, revocación y supresión. La eliminación autorizada del contenido fotográfico debe poder ejecutarse independientemente de la bitácora. La verificación biométrica 1:1 requiere tratamiento de datos sensibles y una alternativa manual. [Ley 1581 de 2012](https://sedeelectronica.sic.gov.co/sites/default/files/normatividad/Ley_1581_2012.pdf) · [Políticas de tratamiento de datos personales de la SIC](https://sedeelectronica.sic.gov.co/publicaciones/boletin-juridico/concepto/politicas-de-tratamiento-de-datos-personales)

La ampliación está pendiente de autorización. El esquema instalado sigue siendo el de `src/main/resources/db/schema.sql`. Las pruebas automatizadas de la consulta existente no validan captura, almacenamiento de imágenes ni transacciones de evidencia.
