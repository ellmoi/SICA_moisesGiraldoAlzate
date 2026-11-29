## Cuentas de demostración

> **Solo para desarrollo local.** No utilizar estas credenciales en producción.

| Rol | Correo | Contraseña |
| --- | --- | --- |
| Superusuario | `admin@sica.local` | `SicaDemo2026!` |
| Supervisor de Seguridad | `supervisor@sica.local` | `SicaDemo2026!` |
| Guarda de Seguridad | `guarda@sica.local` | `SicaDemo2026!` |
| Funcionario de Empresa | `funcionario@sica.local` | `SicaDemo2026!` |

<div align="center">

# SICA
### Sistema Integrado de Control de Acceso · Zona Acme

<p>
  <strong>Aplicación empresarial de escritorio en Java 21, JavaFX 21 y MySQL 8</strong><br/>
  Gestión de accesos, solicitudes en portería, control RBAC, incidentes de seguridad y auditoría inmutable.
</p>

<p>
  <img src="https://img.shields.io/badge/Java-21-162641?style=for-the-badge&logo=openjdk&logoColor=white" alt="Java 21"/>
  <img src="https://img.shields.io/badge/JavaFX-21.0.6-264a7b?style=for-the-badge" alt="JavaFX 21"/>
  <img src="https://img.shields.io/badge/MySQL-8.0-176b56?style=for-the-badge&logo=mysql&logoColor=white" alt="MySQL 8"/>
  <img src="https://img.shields.io/badge/Seguridad-RBAC%20%2B%20BCrypt-6544a5?style=for-the-badge" alt="RBAC y BCrypt"/>
  <img src="https://img.shields.io/badge/JUnit%205-96%20pruebas%20OK-18734d?style=for-the-badge&logo=junit5&logoColor=white" alt="96 pruebas JUnit 5"/>
</p>

<p>
  <a href="#2-recorrido-visual-de-la-interfaz">Recorrido visual</a> ·
  <a href="#3-arquitectura-mvc-solid-y-patrones-de-diseño">Arquitectura</a> ·
  <a href="#6-cuatro-flujos-obligatorios-de-acceso">Flujos obligatorios</a> ·
  <a href="#8-instalación-y-ejecución">Instalación</a> ·
  <a href="#9-datos-de-demostración-y-guía-paso-a-paso">Guía demo</a> ·
  <a href="#10-pruebas-automatizadas">Pruebas</a>
</p>

<br/>

<img src="docs/images/02-dashboard-superusuario.png" alt="Portada SICA — Panel de control" width="92%"/>

<p><em>Interfaz principal JavaFX conectada en tiempo real a MySQL · Incluye tema oscuro, centro de comandos (Ctrl+K), tutorial guiado y alternativa completa por consola.</em></p>

</div>

---

## Tabla de contenidos

1. [Resumen técnico y pila tecnológica](#1-resumen-técnico-y-pila-tecnológica)
2. [Recorrido visual de la interfaz](#2-recorrido-visual-de-la-interfaz)
3. [Arquitectura MVC, SOLID y patrones de diseño](#3-arquitectura-mvc-solid-y-patrones-de-diseño)
4. [Modelo de datos](#4-modelo-de-datos)
5. [Seguridad, RBAC, concurrencia y auditoría](#5-seguridad-rbac-concurrencia-y-auditoría)
6. [Cuatro flujos obligatorios de acceso](#6-cuatro-flujos-obligatorios-de-acceso)
7. [Productividad, experiencia de usuario y preferencias locales](#7-productividad-experiencia-de-usuario-y-preferencias-locales)
8. [Instalación y ejecución](#8-instalación-y-ejecución)
9. [Datos de demostración y guía paso a paso](#9-datos-de-demostración-y-guía-paso-a-paso)
10. [Pruebas automatizadas](#10-pruebas-automatizadas)
11. [Git Flow y Conventional Commits](#11-git-flow-y-conventional-commits)
12. [Limitaciones conocidas](#12-limitaciones-conocidas)

---

## 1. Resumen técnico y pila tecnológica

| Componente | Tecnología / Estándar |
|---|---|
| Lenguaje | Java 21 |
| Construcción y dependencias | Maven 3.9+ |
| Interfaz principal | JavaFX 21.0.6 (`javafx-controls` + CSS propio) |
| Interfaz alternativa | Consola interactiva (`com.zona_acme.presentation.Main`) |
| Base de datos | MySQL 8 (`InnoDB`, `utf8mb4`) |
| Persistencia | JDBC nativo (`mysql-connector-j` 9.5.0) con consultas parametrizadas |
| Cifrado de contraseñas | BCrypt (`jbcrypt` 0.4) |
| Pruebas automatizadas | JUnit 5 (`junit-jupiter` 5.13.4) — **69 pruebas en verde** |
| Preferencias locales | `java.util.prefs.Preferences` (por usuario, sin alterar el esquema SQL) |

---

## 2. Recorrido visual de la interfaz

Todas las capturas corresponden a la aplicación en ejecución real conectada a MySQL con los datos de demostración.

### Inicio de sesión institucional

Autenticación BCrypt con foco automático, conmutador para mostrar/ocultar contraseña, validación asíncrona sin bloquear la interfaz y vista informativa para visitantes (sin permitir auto-registro).

![Inicio de sesión de SICA](docs/images/01-login.png)

---

### Panel personalizado — Superusuario (tema claro y tema oscuro compacto)

El espacio de trabajo conserva navegación superior sin menú lateral permanente, indicadores calculados en tiempo real desde MySQL, flujo rápido, mosaico de módulos autorizados y barra inferior de estado del sistema (`MySQL conectado`, hora de última actualización y atajos).

| Tema claro institucional (densidad cómoda) | Tema oscuro institucional (densidad compacta) |
|---|---|
| ![Dashboard Superusuario claro](docs/images/02-dashboard-superusuario.png) | ![Dashboard Superusuario oscuro compacto](docs/images/03-dashboard-oscuro-compacto.png) |

---

### Vistas adaptadas dinámicamente según permisos efectivos (RBAC)

Cada rol visualiza únicamente los indicadores, alertas de atención, accesos rápidos y módulos autorizados en la base de datos:

#### Supervisor de Seguridad
Muestra alerta de supervisión activa (ocupación y personas con restricción), incidentes, reportes operativos/auditoría y control de estado de acceso, ocultando operaciones administrativas no autorizadas.

![Dashboard Supervisor de Seguridad](docs/images/04-dashboard-supervisor.png)

#### Guarda de Seguridad
Prioriza el buscador rápido **Verificar acceso por documento**, las visitas aprobadas listas para ingreso y las acciones de portería (entrada, salida, visitante no anunciado, pase temporal e incidentes).

![Dashboard Guarda de Seguridad](docs/images/05-dashboard-guarda.png)

#### Funcionario de Empresa (ventana compacta `980×680`)
Destaca la alerta **Requiere tu atención** con acceso directo a la bandeja de solicitudes pendientes asignadas como anfitrión, adaptándose limpiamente a resoluciones compactas sin recortar controles.

![Dashboard Funcionario de Empresa](docs/images/06-dashboard-funcionario.png)

---

### Tablas unificadas con ordenamiento, filtros, paginación y acciones contextuales

Todas las consultas comparten un componente unificado con ruta jerárquica (**← Volver**), búsqueda insensible a acentos, filtros combinados, ordenamiento global, paginación, etiquetas de estado tipo píldora, panel de detalle y acciones autorizadas por fila seleccionada.

| Consulta de Personas | Consulta de Visitas |
|---|---|
| ![Tabla unificada de Personas](docs/images/07-tabla-personas.png) | ![Tabla unificada de Visitas](docs/images/08-tabla-visitas.png) |

---

## 3. Arquitectura MVC, SOLID y patrones de diseño

El proyecto separa estrictamente el dominio, las reglas de negocio, la persistencia y las vistas:

```text
src/main/java/com/zona_acme/
├── domain/
│   ├── entity/         Entidades inmutables del modelo (Modelo MVC)
│   └── repository/     Contratos de persistencia desacoplados de JDBC
├── application/        Servicios de negocio, RBAC y auditoría (Controlador MVC)
├── infrastructure/
│   ├── database/       Singleton de conexión y carga de configuración
│   └── persistence/    Adaptadores JDBC y transacciones atómicas
└── presentation/
    ├── Main.java       Entrada de consola y composición de dependencias
    ├── console/        Interfaz de terminal y sondeo de avisos
    └── gui/            Interfaz JavaFX modular (Vista MVC)
        ├── SicaApplication.java
        ├── LoginView.java
        ├── DashboardView.java
        ├── ComponentesSica.java
        ├── DialogosSica.java
        ├── CatalogoOperacionesSica.java
        ├── PreferenciasAprendizaje.java
        ├── TemaSica.java
        └── NotificadorGui.java
```

### Relación con MVC
- **Modelo (`domain.entity`):** `Usuario`, `UsuarioReferencia`, `Rol`, `Permiso`, `Empresa`, `Persona`, `Visita`, `Incidente`, `BitacoraAuditoria`.
- **Controlador (`application`):** servicios de casos de uso (`AutenticacionService`, `AutorizacionService`, `VisitaService`, `PersonaService`, `EmpresaService`, `UsuarioService`, `IncidenteService`, `ReporteService`) que coordinan validaciones, autorización y transacciones.
- **Vista (`presentation.gui` y `presentation.console`):** interfaz gráfica JavaFX y consola interactiva.

### Principios SOLID aplicados
- **S (Responsabilidad única):** cada servicio atiende un agregado; la GUI divide catálogo, componentes reutilizables, diálogos, tema y notificaciones en clases cohesivas.
- **O (Abierto/Cerrado):** nuevos roles/permisos se gestionan desde MySQL; componentes como `TablaPaginada<T>` y `FormularioDialogo<R>` son extensibles por composición.
- **L (Sustitución de Liskov):** las implementaciones JDBC sustituyen limpiamente a los contratos de `domain.repository` y a los dobles en pruebas.
- **I (Segregación de interfaces):** repositorios independientes por entidad (`PersonaRepository`, `VisitaRepository`, `EmpresaRepository`, etc.).
- **D (Inversión de dependencias):** los servicios dependen de interfaces del dominio; `SicaApplication` y `Main` inyectan las implementaciones concretas por constructor.

### Patrones de diseño aplicados (6)
1. **Singleton:** `DatabaseConnection` centraliza la configuración de conexión JDBC; cada operación abre y cierra su propia conexión.
2. **Repository:** contratos en `domain.repository` que aíslan el negocio de SQL/JDBC.
3. **Data Mapper:** repositorios JDBC que convierten `ResultSet` en entidades del dominio.
4. **Unit of Work / Transacción atómica:** `JdbcAuditoriaTransaccion` y repositorios JDBC confirman o revierten en una sola transacción los cambios de negocio junto con su auditoría.
5. **DTO / Proyección:** `UsuarioReferencia` expone datos seguros de usuario sin incluir `passwordHash`.
6. **Inyección de dependencias por constructor:** facilita pruebas unitarias aisladas y desacoplamiento total.

> **Lambdas y API Stream:** utilizados en filtros, ordenamientos, agregaciones de reportes, búsqueda normalizada y mapeo de permisos/estados.

---

## 4. Modelo de datos

Definido en [schema.sql](src/main/resources/db/schema.sql). `visitas` conserva `fecha_visita_programada` y `funcionario_anfitrion_id` para gestionar solicitudes y decisiones del anfitrión.

```mermaid
erDiagram
    roles ||--o{ usuarios : asigna
    roles ||--o{ rol_permisos : agrupa
    permisos ||--o{ rol_permisos : incluye
    empresas o|--o{ personas : registra
    persona_estados_acceso ||--o{ personas : clasifica
    personas ||--o{ visitas : tiene
    visita_estados ||--o{ visitas : clasifica
    usuarios o|--o{ visitas : anfitrion
    usuarios o|--o{ visitas : aprobador
    visitas ||--o{ incidentes : origina
    usuarios ||--o{ incidentes : reporta
    usuarios o|--o{ bitacora_auditoria : ejecuta

    roles {
        int id PK
        string nombre_rol UK
    }
    permisos {
        int id PK
        string nombre_permiso UK
        string descripcion
    }
    rol_permisos {
        int rol_id PK, FK
        int permiso_id PK, FK
    }
    usuarios {
        int id PK
        string nombre
        string email UK
        string password_hash
        int rol_id FK
        boolean esta_activo
    }
    empresas {
        int id PK
        string nombre
        string contacto_principal
    }
    personas {
        int id PK
        string documento_identidad UK
        int empresa_id FK
        string tipo_persona
        int estado_acceso_id FK
        string url_foto
    }
    visitas {
        int id PK
        int persona_id FK
        datetime fecha_visita_programada
        datetime fecha_entrada
        datetime fecha_salida
        int estado_visita_id FK
        string vehiculo_placa
        int funcionario_anfitrion_id FK
        int visita_aprobada_por FK
    }
    incidentes {
        int id PK
        int visita_id FK
        int reportado_por_id FK
        datetime fecha
        string descripcion
    }
    bitacora_auditoria {
        bigint id PK
        int usuario_id FK
        datetime fecha_hora
        string accion_realizada
        string tabla_afectada
        int registro_id_afectado
        string detalles
    }
```

---

## 5. Seguridad, RBAC, concurrencia y auditoría

- **RBAC sin caché de permisos:** `AutorizacionService` consulta en MySQL el estado activo, rol actual y permisos antes de ejecutar cualquier operación protegida; ocultar un botón en la UI nunca sustituye la verificación en la capa de servicio.
- **Autenticación BCrypt:** contraseñas cifradas con BCrypt; las proyecciones (`UsuarioReferencia`) nunca exponen hashes.
- **Auditoría inmutable:** los triggers `trg_bitacora_auditoria_no_update` y `trg_bitacora_auditoria_no_delete` en `schema.sql` bloquean modificaciones y borrados en `bitacora_auditoria`.
- **Concurrencia y consistencia transaccional:**
  - Las transiciones de estado en `visitas` validan el `estado_visita_id` esperado para evitar sobrescrituras por decisiones simultáneas.
  - El registro de entrada utiliza bloqueo pesimista (`SELECT ... FOR UPDATE`) sobre la persona y su visita abierta dentro de la misma transacción JDBC.
  - En JavaFX, las consultas y escrituras se ejecutan en `Task` fuera del hilo gráfico, cancelando vistas obsoletas al navegar o cerrar sesión.
  - El sondeo de avisos (`NotificadorGui`) corre cada 2 segundos en un hilo daemon con deduplicación atómica por evento (`tipo:visitaId:estado`).

---

## 6. Cuatro flujos obligatorios de acceso

1. **Prerregistro de invitado (Funcionario de Empresa):** crea el invitado y la visita directamente en estado `Aprobado`, asociada al funcionario anfitrión y aprobada por él.
2. **Invitado no anunciado en portería (Guarda → Funcionario):** el guarda registra al invitado y la solicitud queda en `Pendiente de Aprobacion` para el funcionario anfitrión, quien recibe aviso y decide aprobar o rechazar; el guarda recibe la actualización de la decisión en su comprobante y en **Avisos**.
3. **Pase temporal por olvido de carné (Guarda → Funcionario):** aplica exclusivamente a trabajadores activos; queda en `Pendiente de Aprobacion por Olvido` y **solo puede aprobarse el mismo día de la solicitud**.
4. **Control de entrada, salida y regularización por salida olvidada:** al verificar acceso por documento, SICA valida que la persona esté `Activo` y tenga visita `Aprobado`; si al registrar una nueva entrada existe una visita previa aún en estado `Dentro`, el sistema la cierra automáticamente como `Cerrada por Sistema (Salida Olvidada)` auditando tanto el cierre (`CIERRE_SALIDA_OLVIDADA`) como la nueva entrada (`REGISTRO_ENTRADA_VISITA`) en la misma transacción.

---

## 7. Productividad, experiencia de usuario y preferencias locales

- **Centro de comandos (`Ctrl+K`):** busca operaciones autorizadas por nombre, módulo o palabras relacionadas sin distinguir acentos; con el campo vacío muestra primero tus favoritos y recientes autorizados. `Enter` abre el primer resultado y `Esc` cierra.
- **Favoritos y accesos recientes:** accesibles desde `Ctrl+K` y como accesos directos en el panel de Inicio; filtrados siempre contra permisos vigentes.
- **Preferencias visuales por usuario:** desde **Preferencias** en la cabecera permite alternar **tema claro / oscuro**, **densidad cómoda / compacta**, **tamaño de texto normal / grande**, **transiciones suaves** y **restaurar predeterminados** sin perder el estado del tutorial ni los favoritos.
- **Formularios modales unificados:** organización en cuadrícula, campos obligatorios marcados con `*`, validación contextual en línea, selectores con búsqueda para empresas/roles/trabajadores/anfitriones/visitas, selectores nativos de fecha y hora, protección contra cambios sin guardar y prevención de envíos duplicados.
- **Tablas profesionales unificadas:** ordenamiento real global (incluyendo orden numérico de IDs), búsqueda, filtros combinados, paginación con contador, chips de estado, detalle del registro, acciones contextuales y preservación de filtros y selección al volver o actualizar.
- **Tutorial interactivo y centro de ayuda:** el recorrido guiado inicia automáticamente solo la primera vez por usuario, resalta controles reales posicionándose cerca del objetivo, soporta teclado (`←`/`→`/`Enter`/`Esc`) y se adapta a los permisos del rol. **Finalizar** guarda `COMPLETADO`; **Omitir** o **Cerrar** mientras está en progreso guarda `OMITIDO` para no repetirse automáticamente. Puede reabrirse en cualquier momento desde **Ayuda → Repetir tutorial**. Las ayudas contextuales de módulo también aparecen una sola vez por usuario y módulo.
- **Notificaciones inteligentes:** diferencian `AYUDA` (educativa de primer uso), `INFO` (confirmación temporal), `OPERATIVA` (eventos reales en **Avisos**) y `CRÍTICA` (errores de conexión o acceso denegado, con reintento). Marcar avisos como vistos es puramente visual y no modifica estados en MySQL.
- **Diagnóstico operativo y navegación:** barra inferior con estado verificado de conexión MySQL, última actualización y actividad en curso; barra superior con ruta jerárquica, botón **← Volver** y modo pantalla completa (`F11`).

---

## 8. Instalación y ejecución

### Prerrequisitos
- **JDK 21** o superior
- **Maven 3.9** o superior
- **MySQL 8** en ejecución

### Paso a paso (PowerShell en la raíz del proyecto)

1. **Crear el esquema y cargar los datos base de demostración:**
   ```powershell
   cmd /c "mysql -u root -p < src\main\resources\db\schema.sql"
   cmd /c "mysql -u root -p < src\main\resources\db\data.sql"
   ```

2. **(Opcional) Cargar simulación aditiva de 8 semanas (incluye salidas olvidadas y visita expirada):**
   ```powershell
   cmd /c "mysql --default-character-set=utf8mb4 -u root -p < src\main\resources\db\actividad-demo.sql"
   ```

3. **Crear un usuario exclusivo de MySQL para SICA** (no usar `root` desde la aplicación):
   ```sql
   CREATE USER 'sica_app'@'localhost' IDENTIFIED BY RANDOM PASSWORD;
   GRANT SELECT, INSERT, UPDATE, DELETE
       ON sica_zona_acme.* TO 'sica_app'@'localhost';
   ```

4. **Configurar la conexión local** copiando la plantilla (excluida de Git por `.gitignore`):
   ```powershell
   Copy-Item .\src\main\resources\config.properties.example .\src\main\resources\config.properties
   ```
   Edita `db.user` y `db.password` en `src/main/resources/config.properties`, o define variables de entorno (tienen prioridad):
   ```powershell
   $env:SICA_DB_URL = "jdbc:mysql://localhost:3306/sica_zona_acme"
   $env:SICA_DB_USER = "sica_app"
   $env:SICA_DB_PASSWORD = "tu_password_local"
   ```

5. **Compilar y ejecutar las pruebas automatizadas:**
   ```powershell
   mvn clean test
   ```

6. **Verificar conexión y esquema:**
   ```powershell
   mvn exec:java "-Dexec.args=--check-db"
   ```

7. **Ejecutar la aplicación:**
   - **Interfaz gráfica JavaFX (principal):**
     ```powershell
     mvn javafx:run
     ```
   - **Alternativa de consola:**
     ```powershell
     mvn exec:java
     ```

---

## 9. Datos de demostración y guía paso a paso

En el equipo de la demostración, SICA precarga los campos al elegir uno de los cuatro espacios cuando la configuración local `.sica-demo.properties` está habilitada. Pulsa **Iniciar sesión** para autenticar la cuenta. El espacio de visitantes abre la consulta por documento y QR. Consulta cómo habilitar o deshabilitar la precarga y probar el flujo en [Modo demo y consulta para visitantes](docs/demo-y-consulta-visitante.md).

### Cuentas de desarrollo (`data.sql`)

Consulta las [cuentas de demostración](#cuentas-de-demostración) al principio de este documento.

Abre SICA con `mvn javafx:run` y elige un espacio. La elección orienta el
formulario. La cuenta autenticada y sus permisos en MySQL determinan el
panel y las operaciones disponibles. Si elegiste otro espacio, Inicio
indica cuál abrió la aplicación.

| Espacio | Prioridad en Inicio |
|---|---|
| Administración | Empresas, cuentas registradas y cuentas activas. |
| Supervisión de Seguridad | Incidentes del día y salidas regularizadas. |
| Vigilancia | Verificación por documento, ocupación y movimientos de portería. |
| Funcionario de Empresa | Bandeja asignada y próximas visitas aprobadas a su cargo. |
| Información para visitantes | Orientación para presentarse en portería. |

Para demostrar la concurrencia, ejecuta `mvn javafx:run` en dos terminales,
o usa **APP · SICA JavaFX** y **APP · Segunda sesión SICA** en VS Code.
Inicia sesión como guarda en una ventana y como funcionario en la otra.
Registra un invitado no anunciado en portería y procesa la solicitud en
la bandeja del anfitrión. Ambas sesiones usan la misma configuración local.
**Ayuda** permite repetir el tutorial del espacio autenticado.

### Documentos clave para demostrar escenarios

| Documento | Escenario cargado | Qué comprobar |
|---|---|---|
| `ACM-TRAB-001` | Trabajadora con visita `Dentro` | Ocupación registrada o registro de salida |
| `ACM-TRAB-002` | Trabajadora con `Pendiente de Aprobacion por Olvido` | Aprobación/rechazo de pase temporal como anfitrión |
| `ACM-VIS-001` | Invitado con `Pendiente de Aprobacion` | Decisión de invitado no anunciado en bandeja |
| `ACM-VIS-002` | Invitada con visita `Aprobado` | Verificación por documento y registro de entrada |
| `ACM-HIST-001` | Visita `Fuera` con placa e incidente | Historial completo de persona e incidentes |
| `ACM-HIST-003` | Visita `Rechazado` | Trazabilidad de rechazo en auditoría |
| `ACM-HIST-004` | Persona `Con Prohibicion de Ingreso` | Bloqueo automático de entrada en portería |
| `ACM-SIM-101`..`103` | Visitas `Cerrada por Sistema (Salida Olvidada)` *(en `actividad-demo.sql`)* | Indicador y gráfica en Reporte operativo + evento `CIERRE_SALIDA_OLVIDADA` |

### Recorrido sugerido de demostración
1. **Superusuario (`admin@sica.local`):** explorar Inicio, probar **Preferencias** (tema oscuro y densidad compacta), usar `Ctrl+K`, revisar tablas paginadas de Personas/Visitas/Empresas/Usuarios y generar el **Reporte operativo** (botón rápido *Últimas 8 semanas*) y el **Reporte de auditoría**.
2. **Funcionario de Empresa (`funcionario@sica.local`):** revisar la alerta de solicitudes pendientes, abrir la bandeja, aprobar o rechazar `ACM-VIS-001` / `ACM-TRAB-002` y probar **Prerregistrar invitado**.
3. **Guarda de Seguridad (`guarda@sica.local`):** verificar `ACM-HIST-004` (acceso denegado) y `ACM-VIS-002` (acceso autorizado), registrar un invitado no anunciado o pase temporal, consultar **Ocupación registrada** y comprobar el cierre automático de visita abierta al registrar una nueva entrada.
4. **Supervisor de Seguridad (`supervisor@sica.local`):** revisar ocupación, registrar/consultar incidentes, cambiar estado de acceso de una persona y consultar auditoría; verificar que no tiene acceso a administración de usuarios/empresas.

---

## 10. Identificación facial asistida, carnés empresariales y códigos QR

SICA incorpora un **Centro unificado de identificación** en *Control de acceso* con cuatro mecanismos que conducen **todos** al mismo flujo centralizado (`IdentificacionAccesoService` → `PersonaService` / `VisitaService` / `AutorizacionService`), sin duplicar reglas de negocio ni alterar el esquema de MySQL:

| Funcionalidad | Estado real | Alcance y medidas de seguridad |
|---|---|---|
| **Búsqueda por documento** | **Implementada y verificada** | Alternativa manual permanente; consulta estado de acceso, presencia, último movimiento y visitas aprobadas. |
| **Carnés empresariales digitales y lectura por teclado** | **Implementada y verificada** *(lector físico pendiente de hardware)* | Formato `SICACARNE:V1:<documento>` compatible con lectores de barras/QR tipo teclado (*keyboard wedge*, envío automático con `Enter`) e ingreso manual. Vista de carné digital desde *Personas* y la ficha identificada con foto/monograma, empresa, tipo, estado vigente y QR real sin contraseñas ni vigencias inventadas. |
| **Códigos QR firmados para visitas (Escenario A)** | **Implementada y verificada** *(escáner físico pendiente de hardware)* | Generación de QR ISO/IEC 18004 en `Canvas` JavaFX puro sin dependencias externas. Token opaco `SICAQR1.<carga>.<hmac>` firmado con **HMAC-SHA256** (sin datos personales sensibles, con expiración y verificación en tiempo constante). Valida en vivo contra MySQL que la persona siga `Activo` y la visita siga `Aprobado` (detecta manipulación, expiración, rechazo y reutilización tras ingreso/cierre). Configura opcionalmente `SICA_QR_SECRET` (>= 16 caracteres) para persistir la firma entre reinicios. |
| **Identificación facial asistida (1:1)** | **Implementada pendiente de hardware / SDK nativo** *(sin biometría falsa)* | Flujo 1:1 con **consentimiento explícito**, aviso de datos sensibles (**Ley 1581 de 2012 — Colombia**), guía de encuadre e iluminación, referencia visual informativa y confirmación del operador. **No inventa porcentajes de coincidencia**, no hace vigilancia facial masiva ni almacena imágenes/plantillas biométricas. La integración de cámara en vivo y motor biométrico requiere autorización previa de una librería nativa/SDK. |
| **Escaneo desde teléfono del visitante (Escenario B)** | **Propuesta técnica pendiente de autorización** | JavaFX de escritorio no publica interfaz web para teléfonos y MySQL no debe exponerse a Internet. Para habilitar Escenario B se propone un microservicio HTTPS aislado en red interna que únicamente cree avisos de llegada pendientes (nunca auto-autorización), sujeto a aprobación de arquitectura. |
| **Gestión independiente de vigencia/revocación de carnés** | **Propuesta de esquema pendiente de autorización** | El esquema obligatorio actual vincula la vigencia del carné al estado de acceso de `personas`. Si se autoriza ciclo de vida independiente, se requerirá una tabla `carnes_empresariales` (`id`, `persona_id`, `codigo_carne`, `fecha_emision`, `fecha_vencimiento`, `estado`). |

> **Principio fundamental:** Ningún rostro, carné ni código QR concede ingreso automáticamente. Antes de confirmar una entrada, SICA verifica identidad, estado `Activo`, ausencia de prohibición, visita `Aprobado`, presencia previa (cierre automático de salida olvidada), permisos RBAC y auditoría atómica.

---

## 11. Pruebas automatizadas

La suite de JUnit 5 incluye **95 pruebas que se ejecutan por defecto** con `mvn test` y una prueba de integración opcional que autentica las cuatro cuentas de demostración en JavaFX contra MySQL.

| Módulo de pruebas | Cobertura principal |
|---|---|
| `application` (`Autenticacion`, `Autorizacion`, `Empresa`, `Persona`, `Usuario`, `Visita`, `Incidente`, `Reporte`, `CredencialQr`, `IdentificacionAcceso`) | BCrypt, RBAC, 4 flujos obligatorios, concurrencia, QR firmado/manipulado/expirado/reutilizado, carnés, consentimiento facial 1:1, bloqueos, persistencia y auditoría |
| `infrastructure.persistence` (`JdbcAuditoriaTransaccionTest`) | Atomicidad de transacciones con auditoría y rollback ante errores |
| `presentation.console` (`ConsolaSicaTest`, `NotificadorConsolaTest`) | Menú dinámico por permisos y avisos por terminal |
| `presentation.gui` (`CatalogoOperacionesSicaTest`, `NotificadorGuiTest`, `PreferenciasAprendizajeTest`, `PreferenciasVisualesTest`, `GeneradorQrSicaTest`) | Búsqueda `Ctrl+K`, filtrado RBAC, deduplicación, tutorial, favoritos, preferencias visuales, matrices QR ISO y diagnóstico honesto de cámara |

---

## 12. Git Flow y Conventional Commits

- `main`: rama estable de entrega.
- `develop`: rama principal de integración.
- Ramas temporales recomendadas: `feature/<nombre>`, `fix/<nombre>`, `docs/<nombre>`.
- Mensajes de commit bajo **Conventional Commits** (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).

---

## 12. Limitaciones conocidas

- Las preferencias visuales, favoritos, accesos recientes y estado del tutorial se guardan localmente mediante `java.util.prefs.Preferences` (por usuario y equipo) para no modificar el esquema relacional de MySQL.
- Las notificaciones entre sesiones funcionan mediante sondeo periódico a MySQL cada 2 segundos, sin servidor push ni WebSockets.
- El indicador de sincronización se actualiza tras una consulta completada. Cuando el guarda no tiene solicitudes en seguimiento, el sondeo no modifica ese indicador.
- El ingreso vuelve a validar la restricción de la persona dentro de la transacción, con su fila bloqueada, antes de cambiar la visita o registrar auditoría.
- En modo consola, si la terminal no provee `System.console()`, la contraseña escrita puede mostrarse en pantalla.
