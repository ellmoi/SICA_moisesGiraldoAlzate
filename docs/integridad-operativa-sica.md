# Integridad operativa de SICA

## Transiciones de visitas

JavaFX y consola ejecutan las operaciones mediante `VisitaService`. La política `TransicionesVisita` se aplica en el servicio y vuelve a verificarse antes de escribir en el repositorio JDBC. MySQL conserva el estado y las horas efectivas.

| Origen | Destino | Condiciones y efectos |
| --- | --- | --- |
| Creación | Aprobado | Prerregistro por el anfitrión activo con permiso `registrar_visita`. Persiste la visita y su auditoría. |
| Creación | Pendiente de Aprobación | Solicitud no anunciada con `registrar_visita`, invitado habilitado y funcionario anfitrión activo. |
| Creación | Pendiente de Aprobación por Olvido | Solicitud de pase de trabajador con `check_in`, acceso activo y anfitrión activo. |
| Pendiente, incluido por olvido | Aprobado o Rechazado | Permiso correspondiente y coincidencia del anfitrión persistido. Aprobar exige acceso activo. Un pase por olvido se aprueba el día de la solicitud. |
| Aprobado | Dentro | Operador activo con `check_in` y persona habilitada. El pase por olvido con aprobación auditada conserva vigencia durante el día de la solicitud. El QR comparte la misma transición de entrada. |
| Dentro | Fuera | Operador activo con `check_out`. Persiste la salida y su auditoría. |
| Dentro | Cerrada por Sistema (Salida Olvidada) | Se regulariza junto con el ingreso nuevo y sus respectivos eventos, tras comprobar que el ingreso abierto sigue siendo el observado por el servicio. |

Fuera, Rechazado, Expirado y Cerrada por Sistema son terminales. El estado Expirado existente se puede consultar. Esta política carece de un proceso que lo asigne automáticamente. El origen, la persona y el anfitrión, cuando corresponde, forman parte de la condición de actualización. El cambio de estado conserva los datos de programación, placa y titularidad.

## Concurrencia, permisos y fallos

- La transacción relee y bloquea en modo compartido la cuenta y el permiso vigente. En creaciones comprueba el rol y estado del anfitrión. En creaciones, aprobaciones y entradas bloquea la fila de persona para comprobar su estado de acceso.
- Registrar una entrada compara bajo bloqueo el ingreso abierto con el que observó el servicio. Si otra operación cambió ese ingreso entre ambas lecturas, devuelve un conflicto y pide recargar. Cambiar dos veces la misma visita falla por el estado esperado. La regularización y la nueva entrada comparten el mismo commit.
- Las consultas generales de visitas, historial de persona y presencia registrada aplican alcance de anfitrión para funcionarios. Consola y JavaFX heredan el mismo control.
- El diagnóstico JDBC distingue timeout, interbloqueo, conexión interrumpida y resultado incierto. Si falla la comunicación al confirmar una transacción de visitas, se informa que hay que consultar el estado persistido antes de repetir. Solo se reintenta la apertura inicial cuando el diagnóstico es servidor no disponible. El repositorio intenta rollback y conserva el error original.
- Una creación nueva carece de una clave de idempotencia persistida. La protección se aplica a las decisiones y movimientos por ID y estado. Distinguir un reenvío de una solicitud nueva requiere un identificador de operación y un contrato de persistencia autorizado.

## Patrones y archivos

- `VisitaService` mantiene la orquestación, la autorización inicial y la configuración de auditoría. `TransicionesVisita` centraliza las transiciones sin instanciar clases por estado. Una tabla de decisiones expresada como `switch` cubre estas reglas.
- `VisitaRepository` es un Repository. `JdbcVisitaRepository` implementa el acceso y actúa como Data Mapper. La unidad de trabajo es la conexión JDBC compartida por el cambio y sus eventos. La inyección de dependencias mantiene aislables los servicios en las pruebas.
- `DiagnosticoMySql` clasifica excepciones SQL manteniendo la causa para diagnóstico. `TransicionesVisitaTest` cubre estados iniciales, decisiones, saltos, repeticiones y estados terminales.

## Comprobaciones de la base local

En `sica_zona_acme`, en el puerto 3306, las consultas de diagnóstico devolvieron cero documentos y correos duplicados, salidas con fechas inválidas, personas con varios ingresos abiertos, ingresos abiertos con fechas contradictorias, visitas huérfanas y aprobaciones sin responsable. Se verificó también una consulta de permisos con `FOR SHARE` y rollback. MySQL80 estaba detenido y MySQL80N activo. El proceso que atendía el puerto tenía un PID diferente al del servicio MySQL80N.

Queda pendiente reproducir escrituras, fallos de commit y carreras entre conexiones en un esquema aislado. La vigencia de pases históricos depende de que exista su evento de aprobación. La cancelación de tareas en JavaFX, el bloqueo por inactividad y el ciclo de sesión de módulos nuevos requieren coordinación con sus responsables. Las condiciones horarias de una visita ordinaria siguen dependiendo del flujo original y del vencimiento del QR cuando se usa una credencial QR.

## Verificación de compilación

La línea base de Maven pasó 108 pruebas y omitió las dos pruebas optativas de MySQL. La compilación integral posterior encontró un error de integración en `CentroDiagnosticoService.java:56`. El módulo de automatización usa una referencia estática para un método de instancia. La referencia compatible con la API actual es `DatabaseConnection.getInstance()::getConnection`.

El núcleo de dominio, aplicación e infraestructura se compiló por separado con Java 21. Pasaron las 77 pruebas seleccionadas del núcleo, incluidas las dos nuevas de transiciones. Las comprobaciones en la base local fueron de solo lectura.
