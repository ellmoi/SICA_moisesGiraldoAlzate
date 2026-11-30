# Modo demo y consulta para visitantes

## Inicio rápido

La instalación local de demostración usa el archivo `.sica-demo.properties` en la raíz del proyecto. Está excluido de Git y debe quedar accesible únicamente para los usuarios autorizados del equipo. Sus claves son `demo.enabled=true` y `demo.password`, cuyo valor es la contraseña ficticia de la guía del README. La configuración se lee al iniciar SICA.

Ejecuta `mvn javafx:run`, selecciona un espacio y pulsa **Iniciar sesión**. SICA precarga ambos campos y muestra **Modo demostración**. La contraseña empieza oculta y los campos se pueden editar. Al cerrar sesión se vuelve al selector.

En operación normal, omite el archivo o adopta `demo.enabled=false`. La variable `SICA_MODO_DEMO=false` deshabilita también un archivo activado. Si se usa `SICA_MODO_DEMO=true`, la contraseña se obtiene exclusivamente de `SICA_DEMO_PASSWORD`.

| Espacio | Cuenta semilla |
| --- | --- |
| Superusuario | `admin@sica.local` |
| Supervisor de Seguridad | `supervisor@sica.local` |
| Guarda de Seguridad | `guarda@sica.local` |
| Funcionario de Empresa | `funcionario@sica.local` |

El formulario reutiliza los controles existentes y llama a `AutenticacionService.autenticar` para validar BCrypt, estado activo y auditoría. El panel toma su rol del usuario autenticado. Cambiar de espacio reemplaza los campos y el inicio de sesión exitoso los limpia.

## Consulta para visitantes

Construir una instancia de `ConsultaVisitanteService` por proceso con `JdbcVisitaRepository` y el mismo `CredencialQrService` que emite credenciales. Llamar a `consultar(documento, qr)` fuera del hilo de JavaFX. Mostrar el mensaje de verificación adicional cuando solo se haya introducido el documento. Después de la verificación mostrar únicamente `resultado.mensaje()`. Si MySQL falla, mostrar un mensaje temporal de indisponibilidad y evitar conservar documento, token o resultado al abandonar la pantalla. Mantener la instancia del servicio al volver a la selección para conservar el límite de intentos.

La consulta usa un QR vigente y firmado, vinculado a una visita cuyo documento se confirma con una consulta parametrizada. Devuelve únicamente un estado y una instrucción. El límite compartido es de ocho verificaciones por minuto por proceso. El QR sirve para consultar repetidamente el estado durante su vigencia. Esa consulta jamás registra entradas ni autoriza una nueva visita; la operación efectiva sigue requiriendo el permiso de portería y la transición transaccional original. La revocación individual de un token y la limitación coordinada entre procesos requerirían persistencia compartida. Un QR expirado recibe la misma respuesta genérica que uno inválido. El estado de visita Expirado se distingue solo después de verificar un QR aún vigente.

La emisión actual solo admite visitas aprobadas. Una solicitud pendiente o rechazada desde el principio se consulta con portería, ya que no tiene QR. El servicio puede mostrar esos estados cuando una credencial verificable está asociada a una visita que los presenta. El estado Programada se deriva de la fecha registrada en MySQL. El modelo original no almacena una ventana de autorización separada.

## Datos y sesiones

- `ACM-VIS-002` tiene una visita aprobada programada. Confirmar fecha y estado en la base de demostración antes de emitir un QR.
- `ACM-VIS-001` tiene una solicitud pendiente. `ACM-HIST-003` tiene una visita rechazada. Ambos ilustran la respuesta genérica si no se presenta un QR verificable.
- `ACM-TRAB-001` tiene una entrada en los datos semilla. `ACM-HIST-002` tiene una visita finalizada y `ACM-HIST-004` es una persona restringida.
- Para comprobar sesiones independientes, ejecutar `mvn javafx:run` desde dos terminales con la misma base demo y autenticarse por separado como guarda y funcionario. Para que las instancias acepten credenciales QR entre ellas, deben compartir la configuración local de `SICA_QR_SECRET`. La comprobación simultánea de JavaFX y MySQL sigue pendiente.

La selección de visitantes abre el portal sin solicitar credenciales administrativas. Las pruebas automatizadas de los servicios cubren la activación explícita, la validación de documento, la verificación QR, la privacidad, la limitación y las respuestas de estado. La prueba JavaFX contra la base de demostración se ejecuta con `mvn "-Dsica.demo.smoke=true" "-Dtest=InicioDemoMySqlTest" test` en una sesión con escritorio gráfico. Autentica las cuentas ficticias y genera los eventos de inicio de sesión correspondientes.
