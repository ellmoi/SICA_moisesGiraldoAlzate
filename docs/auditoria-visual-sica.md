# Auditoría visual de SICA

Las referencias adjuntas orientan la jerarquía y densidad de tablas, el acceso rápido por teclado, los filtros con acciones de recuperación, las preferencias y la lectura cronológica. La revisión usa los controles y estilos institucionales de JavaFX. Las capturas históricas de `docs/images` documentan el contexto del rediseño.

| Pantalla | Hallazgo y referencia | Corrección o integración | Archivo y evidencia | Responsable |
| --- | --- | --- | --- | --- |
| Centro de comandos | El estado sin coincidencias carecía de una salida directa. Las referencias de tablas ofrecen limpiar el filtro junto al estado. | Se distingue una cuenta sin operaciones de una búsqueda sin coincidencias. «Limpiar búsqueda» restablece los resultados y devuelve el foco al campo. La ayuda distingue Ctrl+Shift+K de Ctrl+K. | `DialogosSica.java`, revisión de código. | Copilot, componentes auxiliares. |
| Preferencias | Al restaurar valores, los listeners podían guardar configuraciones intermedias. Las referencias agrupan los ajustes de apariencia y movimiento. | Restaurar ejecuta su callback una vez y actualiza los controles en un bloque. Se puede redimensionar el diálogo. | `DialogosSica.java`, revisión de código. | Copilot. |
| Tutorial | La guía se posicionaba siempre con los límites del monitor primario. | Usa el área visible del monitor del objetivo y acota la posición en ambos ejes. | `DialogosSica.java` y `DialogosSicaTest.java`. La prueba cubre coordenadas negativas y un diálogo mayor que el área útil. | Copilot. |
| Reportes | Al faltar una fecha, el mensaje aparecía sin llevar al usuario al campo. | El foco vuelve al selector de la primera fecha faltante. | `DialogosSica.java`, revisión de código. | Copilot. |
| Tablas | `ComponentesSica.TablaPaginada` ya reúne filtro, orden global antes de paginar, contador, selección, detalle y barra contextual. Las referencias muestran acciones compactas junto al registro. | Validar en los llamadores qué acciones se ofrecen por permiso y cómo se abre el expediente de la fila seleccionada. | `ComponentesSica.java`, inspección estática. | Antigravity y Codex, integración compartida. |
| Buscador universal | El diálogo diferencia categorías, pero puede conservar una selección anterior durante el debounce y el mensaje de fallo siempre se atribuye a la conexión. La referencia de búsqueda separa consulta, resultados y estado. | Invalidar la selección al editar, cancelar trabajo pendiente al cerrar y distinguir fallos de acceso y conexión con el diagnóstico existente. | `BuscadorUniversalDialog.java`, lectura de handlers y recorrido de estados. | Codex, integración del componente. |
| Fotografías | `AvataresSica` conserva proporciones y resuelve recursos locales. | Comprobar en pantalla el recorte, los recursos alternativos y la asociación persistida de fotos. | `AvataresSica.java`, inspección estática. | Codex y Antigravity. |
| Historiales y calendarios | Las referencias separan los movimientos con fecha y hora de los periodos vacíos. | Revisar el foco, el recorrido mensual y la representación de salida registrada, abierta y regularizada con datos conocidos. | `CalendarioAsistenciaView.java`, `CalendarioVisitasView.java` y `FichasDetalleSica.java`. | Antigravity y Codex. |
| Integración continua | La ejecución existente compila, prueba y empaqueta. | Se guardan XML de Surefire durante siete días para revisar resultados incluso tras un fallo. | `.github/workflows/ci.yml`. Ejecución en GitHub pendiente. | Copilot. |

## Verificación local

La ejecución local de `mvn -B -Dsica.demo.smoke=false verify` compiló y empaquetó SICA. Pasaron 108 pruebas, incluidas las dos nuevas pruebas de posicionamiento. Las dos pruebas optativas de MySQL quedaron omitidas. `git diff --check` pasó.

- El diálogo real de preferencias quedó dentro del área útil, recibió foco inicial en el selector y restauró los valores con una sola llamada en los tres tamaños. Se usó densidad compacta y texto grande. Evidencias de la versión actual en [1280 × 720, claro](images/auditoria-preferencias-1280.png), [1366 × 768, claro](images/auditoria-preferencias-1366.png) y [1920 × 1080, oscuro](images/auditoria-preferencias-1920.png).
- La captura oscura muestra un indicador de foco menos visible que en la clara. La confirmación con teclado y el ajuste del estilo compartido quedan a cargo de Antigravity. La prueba comprobó el propietario del foco, sin medir contraste.

## Verificación pendiente

- Ejecutar recorridos completos por rol en los tres tamaños, con escalado de Windows y navegación Tab. Las capturas corresponden al diálogo de preferencias. Los recorridos completos y la comparación con una captura previa siguen pendientes.
- Medir tiempos de carga y validar el enlace de expedientes, menús, impresión y cambios de cuenta.
- Usar una base aislada con la simulación para verificar varias cuentas por rol, sesiones independientes, auditoría, permisos, concurrencia y las escrituras de los cuatro flujos. La ejecución de CI por defecto desactiva las pruebas optativas contra MySQL.
