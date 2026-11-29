# Usabilidad y estabilidad de SICA

## Alcance

Se revisaron documentación, controles JavaFX, pruebas JUnit y capturas existentes. La comprobación JDBC del 1 de diciembre de 2026 fue de solo lectura. La prueba gráfica disponible de la sesión anterior navegó entre pantallas públicas.

## Credenciales sintéticas verificadas

Las cuatro cuentas principales están definidas en `src/main/resources/db/data.sql` con el mismo hash BCrypt ficticio y pueden usarse solo en una base de demostración:

| Rol | Nombre | Correo | Contraseña deliberadamente ficticia | Verificación |
|---|---|---|---|---|
| Superusuario | Administración SICA | `admin@sica.local` | `SicaDemo2026!` | Hash presente en SQL y prueba equivalente de autenticación |
| Supervisor | Sofia Martinez | `supervisor@sica.local` | `SicaDemo2026!` | Hash presente en SQL y prueba equivalente de autenticación |
| Guarda | Carlos Gomez | `guarda@sica.local` | `SicaDemo2026!` | Hash presente en SQL y prueba equivalente de autenticación |
| Funcionario | Laura Torres | `funcionario@sica.local` | `SicaDemo2026!` | Hash presente en SQL y prueba equivalente de autenticación |

El servicio de SICA autenticó las cuatro cuentas base con BCrypt y consultó sus permisos en MySQL. La auditoría de esa prueba se capturó en memoria. Las ocho alternativas del README están definidas como activas en el script de simulación y usan el mismo hash BCrypt de las cuentas base. La base local consultada tenía una sola cuenta activa por rol.

## Escenarios disponibles

| Escenario | Documento o dato | Cuenta recomendada | Evidencia |
|---|---|---|---|
| Trabajador habilitado | `ACM-TRAB-001` | Guarda | `data.sql` |
| Trabajadora restringida | `ACM-6M-T061` | Guarda/Supervisor | `simulacion-6-meses.sql` |
| Invitado prerregistrado | `ACM-VIS-002` | Funcionario/Guarda | `data.sql` |
| Visitante no anunciado | `ACM-VIS-001` | Guarda → Funcionario | `data.sql` |
| Solicitud pendiente | `ACM-VIS-001`, `ACM-TRAB-002` | Funcionario | `data.sql` |
| Visita aprobada | `ACM-VIS-002` | Guarda | `data.sql` |
| Visita activa | `ACM-TRAB-001` | Guarda/Supervisor | `data.sql` |
| Visita finalizada | `ACM-HIST-001/002` | Expediente/Supervisor | `data.sql` |
| Olvido de carné | `ACM-TRAB-002` | Guarda → Funcionario | `data.sql` |
| Salida olvidada | `ACM-6M-T553` / `SM9753` | Supervisor | Cierre definido en `simulacion-6-meses.sql` |
| Vehículo asociado | `DEMO101` / `ACM-HIST-001` | Guarda/Supervisor | `data.sql` |
| Expediente con historial | `ACM-HIST-001/003/004` | Funcionario/Supervisor | `data.sql` |

Las visitas locales 1–4 corresponden, respectivamente, a `ACM-TRAB-001` (Dentro), `ACM-VIS-002` (Aprobado), `ACM-VIS-001` (pendiente ordinaria) y `ACM-TRAB-002` (pendiente por olvido). El catálogo histórico y la simulación se verificaron en los scripts. Las fichas `ACM-HIST-*` no aparecieron en la consulta local.

## Recorridos y pasos esperados

| Operación | Pasos funcionales mínimos | Resultado observado o pendiente |
|---|---|---|
| Identificar persona | Abrir portería → escribir documento/código → buscar → revisar estado | Recorriendo unitariamente; falta validación visual |
| Registrar entrada | Identificar → confirmar autorización → `Registrar entrada` | Probado por JUnit; falta automatizar el clic end-to-end |
| Registrar salida | Identificar visita dentro → `Registrar salida` | Probado por JUnit; falta automatizar el clic end-to-end |
| Crear invitación | Invitar → introducir documento y fecha → guardar | El funcionario autenticado actúa como anfitrión. Un documento conocido reutiliza su ficha. Recorrido pendiente de medición visual. |
| Aprobar solicitud | Bandeja del funcionario → solicitud → aprobar | JUnit verifica autorización y conflicto; el smoke verifica la bandeja por anfitrión |
| Rechazar solicitud | Bandeja del funcionario → solicitud → rechazar | JUnit verifica transición; falta automatización visual de clic y rechazo |
| Consultar expediente | Buscador → persona → ficha | Capturas existentes; ejecución visual pendiente |
| Consultar empresa | Complejo → Directorio de empresas → seleccionar empresa | 3 pasos previstos. Pendiente de medición visual. |
| Consultar edificio | Complejo → mapa o lista → seleccionar edificio | 3 pasos previstos. La relación usa la proyección disponible. |
| Consultar vehículo | Movimientos → Gestión vehicular → filtrar placa → seleccionar registro | 4 pasos previstos. Datos derivados de visitas. |
| Registrar incidente | Identificar visita → incidente → descripción → guardar | JUnit del servicio aprobado |
| Realizar relevo | Seleccionar Relevo de Turnos → corte o acta | Persistencia no confirmada como tabla independiente |
| Exportar expediente | Abrir expediente → exportar/imprimir → confirmar | Servicio unitario aprobado; autorización visual pendiente |
| Cambiar cuenta | Cerrar sesión → selector → otra cuenta → iniciar sesión | Inicio y cierre de las cuatro cuentas confirmado por smoke JavaFX; falta medir todos los tamaños |

## Problemas y mejoras

P2 — Cambios autenticados de cuenta pendientes de comprobación visual. Ejecutar en 1366×768, 1280×720 y 1920×1080 y verificar:

- cierre de sesión previo;
- cancelación de tareas pendientes;
- eliminación de notificaciones;
- limpieza de datos y navegación;
- ausencia de tamaños, posiciones o maximización inesperados;
- ausencia de ventanas duplicadas, parpadeos o pantallas congeladas.

P2 — El modo demo puede precargar correo y contraseña solo fuera de producción. El modo normal debe dejar ambos campos vacíos; el placeholder no es una credencial real.

P2 — La revisión visual estática no puede medir legibilidad, contraste, foco de teclado, animaciones ni adaptación a pantallas. Las capturas existentes sirven como evidencia histórica, no como prueba de todos los flujos.

P2 — El listado de operaciones puede mostrar acciones contextuales; se deben evitar botones redundantes y mantener acciones peligrosas detrás de confirmación y permiso vigente.

P3 — Documentar una sola salida en estados vacíos, una acción de recuperación y un foco inicial consistente en buscador, tablas y fichas.

## Pruebas realizadas

- Maven aislado: 126 pruebas registradas, 124 aprobadas y 2 integraciones optativas omitidas en esa ejecución.
- La prueba de integración de solo lectura confirmó bandeja del anfitrión y alcance del buscador en MySQL.
- Diagnóstico MySQL: conexión y esquema disponibles, con cuatro roles. El CLI terminó correctamente, pero Maven informó que el hilo de limpieza de Connector/J seguía activo tras 15 segundos. Revisar el cierre de JDBC del comando de diagnóstico en Main.java.
- `git diff --check`: sin errores.
- Concurrencia: una prueba nueva en JUnit con dos decisiones simultaneas sobre repositorio falso; sirve como prueba de prevención de doble decisión, no como concurrencia real de MySQL.

## Comportamiento de ventana

La comprobación gráfica anterior confirmó tres cambios entre login y portal sin cambios de escena, tamaño ni posición. También confirmó la salida del quiosco y la independencia de la segunda ventana. Queda por ejecutar la prueba visual autenticada en base aislada y confirmar:

- maximización/restauración al cambiar de cuenta;
- tamaño estable entre selecciones de rol;
- parpadeo de escena;
- cierre limpio de temporizadores;
- aislamiento de datos y preferencias entre cuentas;
- navegación por teclado en todos los tamaños.

### Protocolo de cambio de cuenta

1. En una base aislada con los datos demo, abre SICA y ajusta la ventana al tamaño de prueba. Anota posición, tamaño, tema y estado maximizado.
2. Entra como Guarda, abre Portería y deja una consulta en curso. Abre una segunda instancia para comprobar que sigue operativa durante el cambio.
3. Cierra sesión en la primera instancia. Entra como Funcionario, comprueba sus solicitudes asignadas y abre un expediente. Verifica que Atrás y los avisos solo contienen información de esta sesión.
4. Repite con Supervisor y Superusuario. Comprueba foco, tema por cuenta, ausencia de resultados tardíos, geometría y permisos. Prueba la restauración desde maximizado y la salida de pantalla completa por separado.
5. Repite con `SICA_MODO_DEMO=false`. Comprueba que correo y contraseña estén vacíos. Con modo demo activo, confirma valor real en ambos campos, enmascaramiento y funcionamiento de Mostrar/Ocultar. Usa una cuenta ficticia inactiva para comprobar el rechazo.

Registra cada tamaño y transición en una fila con valores antes y después y marca los casos omitidos. El protocolo gráfico autenticado queda pendiente de ejecución en una base aislada.

## Limitaciones y pendientes

- Automatizar más recorridos visuales en una base aislada con MySQL y JavaFX.
- Medir pasos y tiempos con el evaluador real sin usar datos privados.
- Ejecutar pruebas reales de dos sesiones independientes para aprobación, entrada, cierre de sesión y notificaciones.
- Verificar que fuera del modo demo no se precargue contraseña.
- Confirmar que cada relevo persiste o documentarlo como mejora autorizada.
