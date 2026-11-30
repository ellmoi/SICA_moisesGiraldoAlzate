# Guía técnica de sustentación

## Arquitectura y flujo de acceso

```mermaid
flowchart LR
    Operador --> FX[JavaFX]
    Operador --> CLI[Consola]
    FX --> Servicios[Servicios de aplicación]
    CLI --> Servicios
    Servicios --> RBAC[AutorizacionService]
    Servicios --> Contratos[Repositorios de dominio]
    RBAC --> Contratos
    Contratos --> JDBC[Implementaciones JDBC]
    JDBC --> DB[(MySQL)]
    JDBC --> Auditoria[Bitácora en la misma transacción]
    Auditoria --> DB
```

```mermaid
sequenceDiagram
    participant G as Guarda
    participant F as Funcionario
    participant S as VisitaService
    participant M as MySQL
    G->>S: Solicitar ingreso no anunciado
    S->>M: Guardar Pendiente de Aprobación y auditoría
    F->>S: Consultar solicitudes propias y decidir
    S->>M: Verificar permiso y anfitrión, decidir y auditar
    G->>S: Confirmar ingreso
    S->>M: Verificar permiso, estado y acceso bajo bloqueo
    alt Visita aprobada y verificación válida
        M-->>S: Commit de ingreso y auditoría
        S-->>G: Ingreso confirmado
    else Validación fallida o conflicto
        M-->>S: Operación rechazada
    end
```

| Flujo | Estado o condición efectiva |
| --- | --- |
| Invitado prerregistrado | El funcionario prerregistra una visita aprobada. El guarda registra el ingreso cuando verifica la autorización. |
| Invitado no anunciado | El guarda crea una solicitud pendiente. El funcionario asignado decide y el guarda ejecuta el ingreso solo tras aprobación. |
| Olvido de carné | El trabajador activo tiene una solicitud temporal. La aprobación exige el día de la solicitud. |
| Salida olvidada | Una llegada nueva autorizada permite cerrar el ingreso anterior bajo bloqueo y registrar el nuevo en la misma transacción. |

```mermaid
flowchart TD
    Pre[Prerregistro por el anfitrión] --> A[Aprobado]
    NoAn[Invitado no anunciado] --> P[Pendiente de aprobación]
    Pase[Olvido de carné] --> PO[Pendiente de aprobación por olvido]
    P -->|Anfitrión aprueba| A
    PO -->|Anfitrión aprueba el mismo día| A
    P -->|Anfitrión rechaza| R[Rechazado]
    PO -->|Anfitrión rechaza| R
    A -->|Registro de ingreso| D[Dentro]
    D -->|Salida registrada| F[Fuera]
    D -->|Nuevo ingreso autorizado de la persona| C[Cerrada por sistema por salida olvidada]
```

```mermaid
flowchart LR
    L[Correo y contraseña] --> B[Comprobar cuenta activa y BCrypt]
    B -->|Credencial válida| S[Sesión del usuario]
    B -->|Credencial inválida| E[Rechazar inicio]
    B --> AUD[Auditar el intento]
    S --> O[Solicitar operación]
    O --> R[Revalidar cuenta y permiso efectivo]
    R -->|Autorizada| N[Aplicar reglas de negocio y alcance]
    R -->|Denegada| D[Rechazar operación]
```

## Ubicaciones en el código

| Concepto | Clase, método y fragmento | Aplicación |
| --- | --- | --- |
| JDBC, Singleton, variables de entorno | [DatabaseConnection.java](../src/main/java/com/zona_acme/infrastructure/database/DatabaseConnection.java#L24), `getConnection`, `getRequiredSetting`, `DriverManager.getConnection(url, opciones)`, `System.getenv(environmentVariable)` | Una instancia administra la configuración. Cada operación abre su propia conexión. |
| Composición e inyección | [SicaApplication.java](../src/main/java/com/zona_acme/presentation/gui/SicaApplication.java#L100), `crearServicios`, `new JdbcUsuarioRepository()` | Método de ensamblaje que crea servicios e inyecta dependencias. Una fábrica simple, sin jerarquía GoF Factory Method. |
| Repository y Data Mapper | [VisitaRepository.java](../src/main/java/com/zona_acme/domain/repository/VisitaRepository.java) y [JdbcVisitaRepository.java](../src/main/java/com/zona_acme/infrastructure/persistence/JdbcVisitaRepository.java) | Contrato de acceso, SQL parametrizado y mapeo de filas a entidades Java. |
| DTO y alcance | [VisitaService.java](../src/main/java/com/zona_acme/application/VisitaService.java), `consultarContexto` y `ContextoVisita` | La interfaz recibe datos de visita y acciones permitidas a la cuenta. |
| Lambdas y Stream API | [AutorizacionService.java](../src/main/java/com/zona_acme/application/AutorizacionService.java#L83), `buscarPorRolId(rolId).stream()` | Proyecta y reúne los permisos vigentes. `VisitaService` filtra movimientos y expedientes con lambdas. |
| Hilos y JavaFX | [BuscadorUniversalDialog.java](../src/main/java/com/zona_acme/presentation/gui/BuscadorUniversalDialog.java#L45), `Executors.newSingleThreadExecutor`, `Task`, `Platform.runLater` | Ejecuta consultas en segundo plano y actualiza los controles en el hilo de JavaFX. |
| ScheduledExecutorService | [ProgramadorTareasSica.java](../src/main/java/com/zona_acme/application/automation/ProgramadorTareasSica.java#L64), `newSingleThreadScheduledExecutor` | Programa tareas periódicas y cancela el trabajo asociado al cerrar. |
| Unidad de trabajo y ACID | [JdbcVisitaRepository.java](../src/main/java/com/zona_acme/infrastructure/persistence/JdbcVisitaRepository.java#L281), `guardarConAuditoria`, `setAutoCommit(false)` | La visita y su auditoría comparten una conexión, commit y rollback. InnoDB aplica aislamiento y durabilidad. |
| Concurrencia | [JdbcVisitaRepository.java](../src/main/java/com/zona_acme/infrastructure/persistence/JdbcVisitaRepository.java#L481), `FOR UPDATE` y `AND estado_visita_id = ?` | Bloqueo pesimista de persona e ingreso abierto. La actualización condicional rechaza un estado que cambió durante la operación. |
| BCrypt y RBAC | [AutenticacionService.java](../src/main/java/com/zona_acme/application/AutenticacionService.java#L45), `BCrypt.checkpw`, y [AutorizacionService.java](../src/main/java/com/zona_acme/application/AutorizacionService.java), `exigirPermiso` | Autentica la cuenta y valida su rol activo y permisos al invocar operaciones. |
| MVC y SOLID | [SicaApplication.java](../src/main/java/com/zona_acme/presentation/gui/SicaApplication.java), [VisitaService.java](../src/main/java/com/zona_acme/application/VisitaService.java) y [VisitaRepository.java](../src/main/java/com/zona_acme/domain/repository/VisitaRepository.java) | La presentación recibe acciones, el servicio aplica reglas y el acceso a datos depende de un contrato. |

## Cronología verificable

Horas de Bogotá, UTC−5. El registro distingue los commits de la actividad de desarrollo y de la publicación.

| Evidencia | Fecha registrada | Alcance |
| --- | --- | --- |
| Commit `121f459` | 25 de noviembre de 2026, 09:48:11 | README inicial. |
| Historial local de VS Code | 26 de noviembre de 2026, 11:18:50 | Entrada local de `pom.xml`. Es evidencia de edición local. |
| Commit `91af40a` | 27 de noviembre de 2026, 09:35:19 | Configuración de Maven. Último commit de `develop` hasta el cierre del domingo 29 a las 23:59. |
| Commits posteriores en Git | 30 de noviembre de 2026 en adelante | Integración del código, documentación y correcciones posteriores. Sus fechas de commit se conservan. |

La consulta de Git y del historial local de VS Code no mostró actividad fechada el 28 ni el 29. Las fechas de publicación de los commits anteriores no se infieren de la fecha de autoría o de commit.
