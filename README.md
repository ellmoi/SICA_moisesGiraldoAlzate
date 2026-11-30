# SICA

Sistema Integrado de Control de Acceso para Zona Acme. Aplicación de escritorio en JavaFX con alternativa de consola, persistencia en MySQL y auditoría de las operaciones críticas.

## Problema y objetivos

Un mismo complejo debe coordinar el ingreso de trabajadores, invitados y visitantes no anunciados. Vigilancia debe identificar a la persona y registrar el movimiento, mientras el funcionario anfitrión decide las solicitudes que le corresponden. SICA reúne ambos recorridos y conserva la trazabilidad entre la autorización y el acceso registrado.

- Aplicar permisos por rol y alcance por anfitrión.
- Registrar ingresos, salidas, incidentes y decisiones con integridad transaccional.
- Facilitar la consulta de expedientes y actividad operativa según permisos.

## Características principales

- Portería por documento, carné o QR de visita. Consulta pública separada.
- Bandeja de solicitudes, agendas, monitoreo, alertas y expedientes.
- Auditoría de cambios, validación BCrypt y control de actualizaciones concurrentes.

[Instalación](#instalación-y-ejecución) · [Credenciales demo](#credenciales-de-demostración) · [Guía por rol](#guía-de-uso-por-rol) · [Sustentación técnica](docs/sustentacion-sica.md) · [Pruebas](#pruebas-automatizadas-e-integración-continua)

## Resumen técnico y pila tecnológica

| Componente | Tecnología / Estándar |
|---|---|
| Lenguaje | Java 21 |
| Construcción y dependencias | Maven 3.9+ |
| Interfaz principal | JavaFX 21.0.6 (`javafx-controls` + CSS modular `sica.css`) |
| Interfaz alternativa | Consola interactiva (`com.zona_acme.presentation.Main`) |
| Base de datos | MySQL 8 (`InnoDB`, `utf8mb4`) |
| Persistencia | JDBC nativo (`mysql-connector-j` 9.5.0) con consultas parametrizadas |
| Cifrado de contraseñas | BCrypt (`jbcrypt` 0.4) |
| Pruebas automatizadas | JUnit 5 (`junit-jupiter` 5.13.4) — **126 pruebas registradas**: 124 aprobadas en la suite aislada y 2 integraciones optativas |
| Integración continua | GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) |
| Preferencias locales | `java.util.prefs.Preferences` (por usuario y equipo, sin alterar el esquema SQL) |

## Ejecución rápida

Con Java 21, Maven y MySQL instalados, sigue la [instalación inicial](#instalación-inicial) una vez. En las siguientes sesiones basta con ejecutar `mvn javafx:run` desde la raíz. Para comprobar la conexión usa `mvn compile exec:java "-Dexec.args=--check-db"` y para abrir la consola usa `mvn compile exec:java`. Las [credenciales sintéticas](#credenciales-de-demostración) son para iniciar sesión en SICA.

## Recorrido visual de la interfaz

Todas las capturas corresponden a la aplicación en ejecución real (`1366×768`) conectada a MySQL con los datos de demostración de 6 meses.

### Inicio de sesión institucional

![Inicio de sesión de SICA](docs/images/01-login.png)

### Credenciales de demostración

> **Solo para desarrollo local y una base sintética.** No utilizar estas credenciales en producción ni publicar secretos privados.

| Rol | Nombre de cuenta | Correo electrónico | Contraseña ficticia | Empresa | Descripción |
|---|---|---|---|---|---|
| Superusuario | Administracion SICA | `admin@sica.local` | `SicaDemo2026!` | — | Administración y consulta global. |
| Supervisor de Seguridad | Sofia Martinez | `supervisor@sica.local` | `SicaDemo2026!` | — | Movimientos, incidentes y novedades autorizadas. |
| Guarda de Seguridad | Carlos Gomez | `guarda@sica.local` | `SicaDemo2026!` | — | Identificación, entrada, salida y solicitudes. |
| Funcionario de Empresa | Laura Torres | `funcionario@sica.local` | `SicaDemo2026!` | Acme Innovacion (contacto demo) | Prerregistro y decisión de solicitudes asignadas a la cuenta. |

Las cuatro cuentas se comprobaron mediante el servicio de autenticación de SICA con usuarios y permisos de MySQL y auditoría de prueba en memoria. La tabla de usuarios carece de una relación directa con empresas. La empresa, cuando existe, pertenece a la ficha de la persona.

#### Cuentas sintéticas adicionales

Estas cuentas se definen en `simulacion-6-meses.sql` con la misma contraseña ficticia de la tabla principal. La base local consultada tenía únicamente las cuatro cuentas principales activas. En una demostración con funcionarios, comprueba la asignación individual de cada solicitud antes de iniciar ambos perfiles.

| Uso | Nombre | Correo | Estado en el script | Rol |
|---|---|---|---|---|
| Administración adicional | Lucía Ramírez | `sim6m-01@sim6m.sica.local` | Activa | Superusuario |
| Administración adicional | Juan Escobar | `sim6m-02@sim6m.sica.local` | Activa | Superusuario |
| Supervisor adicional | Elena Delgado | `sim6m-05@sim6m.sica.local` | Activa | Supervisor de Seguridad |
| Supervisor adicional | Fernando Peña | `sim6m-06@sim6m.sica.local` | Activa | Supervisor de Seguridad |
| Concurrencia/relevo de guardas | Mariana Rojas | `sim6m-15@sim6m.sica.local` | Activa | Guarda de Seguridad |
| Concurrencia/relevo de guardas | Felipe Montoya | `sim6m-16@sim6m.sica.local` | Activa | Guarda de Seguridad |
| Funcionario activo adicional | Sofía Duarte | `sim6m-35@sim6m.sica.local` | Activa | Funcionario de Empresa |
| Funcionario activo adicional | Nicolás Valencia | `sim6m-36@sim6m.sica.local` | Activa | Funcionario de Empresa |

### Panel del Superusuario

![Dashboard Superusuario claro](docs/images/02-dashboard-superusuario.png)

### Inicio rápido de sesión

1. Activa el modo demo local con `.sica-demo.properties` o `SICA_MODO_DEMO=true` y una `SICA_DEMO_PASSWORD` deliberadamente ficticia.
2. Ejecuta `mvn javafx:run`.
3. Selecciona el espacio del rol y confirma que correo y contraseña se rellenan solo cuando el modo demo está activo.
4. Pulsa **Iniciar sesión**. Usa una cuenta activa.
5. Para cambiar de cuenta, utiliza **Cerrar sesión** y vuelve al selector; no abras una segunda ventana como sustituto del cierre de sesión.

| Tema oscuro compacto | Supervisor de Seguridad |
|---|---|
| ![Dashboard Superusuario oscuro compacto](docs/images/03-dashboard-oscuro-compacto.png) | ![Dashboard Supervisor de Seguridad](docs/images/04-dashboard-supervisor.png) |

| Guarda de Seguridad | Funcionario de Empresa (`980×680`) |
|---|---|
| ![Dashboard Guarda de Seguridad](docs/images/05-dashboard-guarda.png) | ![Dashboard Funcionario de Empresa](docs/images/06-dashboard-funcionario.png) |

### Guía rápida por rol

| Rol | Acciones disponibles |
|---|---|
| Superusuario | Administrar empresas, personas y usuarios; consultar expedientes, movimientos y reportes según los permisos vigentes. |
| Supervisor de Seguridad | Consultar movimientos e incidentes, gestionar novedades autorizadas, revisar alertas y generar reportes permitidos. |
| Guarda de Seguridad | Identificar personas; registrar entrada y salida; crear solicitudes; registrar incidentes; consultar ingresos abiertos y realizar el relevo autorizado. |
| Funcionario de Empresa | Crear invitaciones y prerregistros; consultar sus visitas y expedientes propios; aprobar o rechazar solicitudes asignadas a su cuenta. |
| Visitante | Consultar la visita por documento o credencial verificable y seguir las instrucciones públicas del quiosco. El visitante no obtiene rol interno ni acceso administrativo. |

### Operación inteligente y centros ejecutivos

| Portería Inteligente (escaneo rápido) | Buscador Universal (`Ctrl+K`) |
|---|---|
| ![Portería Inteligente](docs/images/24-porteria-inteligente.png) | ![Buscador Universal](docs/images/25-buscador-universal-ctrlk.png) |

| Centro de Monitoreo Operativo | Centro de Emergencias (ingresos abiertos) |
|---|---|
| ![Centro de Monitoreo](docs/images/19-centro-monitoreo.png) | ![Centro de Emergencias](docs/images/20-centro-emergencias.png) |

| Centro de Alertas de Seguridad | Gestión Visual de Vehículos |
|---|---|
| ![Centro de Alertas](docs/images/27-centro-alertas.png) | ![Gestión de Vehículos](docs/images/28-gestion-vehiculos.png) |

| Calendario Empresarial de Visitas | Mapa Isométrico Interactivo de Edificios |
|---|---|
| ![Calendario de Visitas](docs/images/21-calendario-visitas.png) | ![Edificios Interactivos](docs/images/22-edificios-interactivos.png) |

| Expediente Digital con Retrato de Estudio | Calendario de Asistencia Individual |
|---|---|
| ![Expediente Digital](docs/images/10-expediente-digital.png) | ![Calendario de Asistencia](docs/images/29-calendario-asistencia.png) |

| Relevo de Turnos de Vigilancia | Modo Quiosco Visitante (consulta pública) |
|---|---|
| ![Relevo de Turnos](docs/images/30-relevo-turnos.png) | ![Modo Quiosco Visitante](docs/images/26-modo-quiosco-visitante.png) |

| Fichas Visuales en Tablas (Visitas + QR) | Modo Presentación Local |
|---|---|
| ![Visitas con Ficha y QR](docs/images/16-visitas-ficha-timeline-qr.png) | ![Modo Presentación](docs/images/23-modo-presentacion.png) |

## Datos de demostración y guía paso a paso

Los contratos de aplicación para la nueva interfaz y el diagnóstico JDBC están en [Contratos de servicios de SICA](docs/contratos-servicios-sica.md).

En el prerregistro y la solicitud de invitado no anunciado, indica primero el documento. SICA reutiliza la ficha existente y solicita los datos de alta cuando el documento es nuevo. En Portería, el comprobante confirma el movimiento guardado y la lista se actualiza por separado. El quiosco restaura el modo de ventana al salir.

Con la simulación de 6 meses cargada en `sica_zona_acme` (`simulacion-6-meses.sql`), la base demo dispone de **48 empresas**, **76 usuarios** (12 activos), **1.216 personas** (711 trabajadores, 505 invitados, 20 restringidas, todas con referencia local de retrato), **8.637 visitas** (35 con ingreso abierto `Dentro`, 20 `Aprobado`, 20 solicitudes pendientes asignadas al anfitrión demo y 1.726 con placa vehicular), **67+ incidentes** y **1.290+ eventos de auditoría**, sin anomalías de integridad.

En el entorno local de demostración, habilitar `.sica-demo.properties` activa la precarga de los cuatro espacios en `LoginView` y el acceso al **Modo presentación** (consulta [Modo demo y consulta para visitantes](docs/demo-y-consulta-visitante.md)).

### Documentos clave para demostración

| Documento o placa | Escenario | Cuenta para probarlo |
|---|---|---|
| `ACM-TRAB-001` | Trabajadora habilitada con visita 1 en estado Dentro | Guarda para identificar y registrar la salida en una copia de pruebas. |
| `ACM-VIS-002` | Invitada prerregistrada con visita 2 Aprobada | Funcionario para consultarla y Guarda para registrar la entrada en una copia de pruebas. |
| `ACM-VIS-001` | Invitado no anunciado con solicitud 3 Pendiente de Aprobación | Funcionario anfitrión para abrir la bandeja y decidir. |
| `ACM-TRAB-002` | Solicitud 4 por olvido de carné | Guarda para generar un pase nuevo y Funcionario para decidir el mismo día. La solicitud existente puede haber vencido. |
| `ACM-6M-T061` | Trabajadora restringida, definida en la simulación de seis meses | Guarda para verificar la restricción. |
| `ACM-HIST-001` / `DEMO101` | Expediente con visita finalizada, entrada, salida, vehículo e incidente, definido en la semilla | Supervisor o Superusuario para consultar el expediente. |
| `ACM-HIST-003` | Visita rechazada, definida en la semilla | Funcionario anfitrión o Supervisor para consultar su trazabilidad. |
| `ACM-6M-T553` / `SM9753` | Cierre por salida olvidada, definido en la simulación de seis meses | Supervisor para consultar el historial. |

El 1 de diciembre de 2026 se confirmaron las visitas 1–4 en la base local. Los identificadores restantes se verificaron en los scripts y requieren que la carga correspondiente esté presente. Los estados cambian tras cada operación. Usa una base aislada para probar escrituras.

### Guía de uso por rol

- **Superusuario.** Abre **Complejo** para gestionar empresas y **Directorios** para personas, usuarios y expedientes.
- **Supervisor.** Abre **Movimientos**, **Incidentes** o **Alertas** según la operación.
- **Guarda.** Identifica a la persona en **Portería** y revisa la autorización antes de registrar el movimiento. Usa **Solicitudes** para invitados o pases, y **Relevo** para consultar el corte operativo.
- **Funcionario.** Usa **Invitados** para el prerregistro y **Solicitudes** para decidir las asignadas a tu cuenta. Consulta las visitas desde **Agenda** o **Historial**.
- **Visitante.** Abre el portal público, introduce el documento y el QR de visita y sigue las instrucciones mostradas.

Consulta los recorridos y su evidencia en [Usabilidad y estabilidad](docs/usabilidad-y-estabilidad.md).

### Documentación técnica complementaria

- [Estado final de recuperación e integración](docs/estado-final-sica.md)
- [Roles y permisos](docs/roles-y-permisos.md)
- [Identificación facial, carnés y QR](docs/identificacion-acceso.md)
- [Expedientes digitales](docs/expedientes-digitales.md)
- [Diagnóstico de actividad operativa demo](docs/actividad-operativa-demo.md)
- [Mejoras visuales y simulación demo](docs/mejoras-visuales-demo.md)
- [Modo demo y consulta para visitantes](docs/demo-y-consulta-visitante.md)

## Cuatro flujos obligatorios de acceso

1. **Prerregistro de invitado (Funcionario de Empresa):** crea el invitado y la visita directamente en estado `Aprobado`, asociada al funcionario anfitrión y aprobada por él.
2. **Invitado no anunciado en portería (Guarda → Funcionario):** el guarda registra al invitado y la solicitud queda en `Pendiente de Aprobacion` para el funcionario anfitrión, quien recibe aviso y aprueba o rechaza; el guarda recibe la decisión en su comprobante y en **Avisos**.
3. **Pase temporal por olvido de carné (Guarda → Funcionario):** exclusivo para trabajadores activos; queda en `Pendiente de Aprobacion por Olvido` y **solo puede aprobarse el mismo día de la solicitud**.
4. **Control de entrada, salida y regularización por salida olvidada:** valida estado `Activo` y visita `Aprobado`; si existe una visita previa aún en `Dentro`, la cierra automáticamente como `Cerrada por Sistema (Salida Olvidada)` auditando `CIERRE_SALIDA_OLVIDADA` y `REGISTRO_ENTRADA_VISITA` en la misma transacción.

## Operación inteligente, centros ejecutivos y UX

Conservando la navegación superior sin menú lateral permanente, el diseño compartido y la alternativa de consola:

- **Portería Inteligente:** verificación rápida orientada a teclado (`Enter`) para documento, carné `SICACARNE:V1:<doc>` y código QR firmado `SICAQR1.<carga>.<hmac>`, ficha fotográfica estructurada, acciones directas según RBAC y lista incremental de movimientos recientes.
- **Buscador Universal (`Ctrl+K`) y Centro de Comandos (`Ctrl+Shift+K`):**
  - `Ctrl+K` abre `BuscadorUniversalDialog` conectado a `BusquedaSicaService` (categorías filtradas por permisos: Personas, Trabajadores, Invitados, Empresas, Usuarios, Visitas, Solicitudes, Vehículos e Incidentes, con *debounce* de 240 ms y navegación directa a cada expediente o tabla).
  - `Ctrl+Shift+K` abre el centro de comandos para saltar rápidamente a módulos, favoritos y accesos recientes.
- **Centro de Monitoreo Operativo:** indicadores de ocupación, entradas/salidas, pendientes, gráficos y actualización discreta desde MySQL.
- **Centro de Alertas de Seguridad:** conectado a `AlertasAccesoService`, consolida permanencias prolongadas (umbral configurable 2 h / 4 h / 8 h / 12 h), incidentes recientes (48 h), solicitudes pendientes y personas restringidas.
- **Centro de Emergencias y Exportación CSV:** listado de alta legibilidad de personas con ingreso abierto registrado (aclarando que no constituye ubicación física verificada), vista de impresión documental (`PrinterJob`) y exportación CSV UTF-8 auditada (`ExportacionSicaService`) cuando la cuenta posee `generar_reporte`.
- **Calendario de Visitas y Calendario de Asistencia:** vista mensual/diaria de visitas autorizadas en el complejo y pestaña mensual de asistencia individual dentro de cada `ExpedienteDigitalView`.
- **Gestión Visual de Vehículos:** tabla y ficha estructurada únicamente con los atributos persistidos (`vehiculo_placa`, persona, empresa, entrada, salida y estado).
- **Mapa Isométrico Interactivo de Edificios:** representación visual del complejo (Torres A–D) con selección interactiva y directorio real de las empresas persistidas (aclarando que la agrupación por torre es organizativa mientras no exista esquema de edificios).
- **Relevo de Turnos de Vigilancia:** corte operativo real desde MySQL (ingresos abiertos, pendientes, incidentes recientes y alertas) e impresión de acta de entrega sin solicitar contraseñas de terceros.
- **Portal y Modo Quiosco Visitante:** consulta pública informativa por documento o QR firmado (sin convertir al visitante en un quinto rol protegido) con modo quiosco a pantalla completa y autolimpieza tras inactividad.
- **Fichas visuales estructuradas:** todas las tablas paginadas reemplazan bloques de texto plano por tarjetas visuales (`FichasDetalleSica`) con retratos locales, línea de tiempo y QR real.
- **Preferencias locales, tutorial y accesibilidad:** tema claro/oscuro, densidad cómoda/compacta, texto normal/grande, animaciones suaves opcionales, tutorial guiado interactivo de primer uso y pantalla completa (`F11`).

## Identificación facial asistida, carnés, QR y retratos sintéticos

SICA incluye un **Centro unificado de identificación** (`IdentificacionAccesoService` → `PersonaService` / `VisitaService` / `AutorizacionService`) más 24 retratos corporativos de estudio generados sintéticamente:

| Capacidad | Estado real | Alcance y salvaguardas |
|---|---|---|
| **Búsqueda por documento** | **Implementada y verificada** | Alternativa manual permanente con verificación vigente en MySQL. |
| **Carnés digitales y lectura por teclado** | **Implementada y verificada** *(lector físico pendiente de hardware)* | Formato `SICACARNE:V1:<documento>` para lectores *keyboard wedge* y visualización de carné digital. |
| **Códigos QR firmados (Escenario A)** | **Implementada y verificada** *(escáner físico pendiente de hardware)* | Matriz ISO/IEC 18004 en `Canvas` JavaFX puro + token opaco `SICAQR1.<carga>.<hmac>` firmado con **HMAC-SHA256** (opcional `SICA_QR_SECRET` ≥ 16 caracteres). Valida expiración, integridad y vigencia en MySQL. |
| **Identificación facial asistida (1:1)** | **Implementada pendiente de hardware / SDK nativo** *(sin biometría falsa)* | Flujo 1:1 con consentimiento explícito y aviso de **Ley 1581 de 2012 (Colombia)**. No inventa puntajes biométricos ni guarda plantillas faciales. |
| **Retratos corporativos de estudio (demo)** | **Implementados y verificados** | 24 retratos sintéticos locales en [`src/main/resources/media/profiles/`](src/main/resources/media/profiles/) (`320×320`) y [`src/main/resources/media/thumbs/`](src/main/resources/media/thumbs/) (`80×80`), documentados en [`manifest.json`](src/main/resources/media/manifest.json). Ninguna persona real; `AvataresSica` aplica lista blanca local estricta (sin descargas externas). |

> **Principio fundamental:** Ningún rostro, carné ni código QR concede ingreso automáticamente. Toda entrada valida identidad, estado `Activo`, ausencia de prohibición, visita `Aprobado`, presencia previa, permisos RBAC y auditoría atómica.

## Arquitectura MVC, SOLID y patrones de diseño

El proyecto separa estrictamente dominio, servicios de aplicación, infraestructura JDBC y vistas (JavaFX + Consola):

```text
src/main/java/com/zona_acme/
├── domain/
│   ├── entity/         Entidades inmutables del modelo (Modelo MVC)
│   └── repository/     Contratos de persistencia desacoplados de JDBC
├── application/        Casos de uso, RBAC, búsqueda, alertas, exportación y auditoría (Controlador MVC)
├── infrastructure/
│   ├── database/       Singleton de conexión y carga de configuración
│   └── persistence/    Adaptadores JDBC y transacciones atómicas
└── presentation/
    ├── Main.java       Entrada de consola, --check-db y composición de dependencias
    ├── console/        Interfaz de terminal y sondeo de avisos
    └── gui/            Interfaz JavaFX modular (Vista MVC)
        ├── SicaApplication.java          Composición de servicios y escenas
        ├── LoginView.java                Autenticación y acceso rápido demo local
        ├── PortalVisitanteView.java      Consulta pública por documento/QR
        ├── ModoQuioscoVisitanteView.java Modo quiosco a pantalla completa para recepción
        ├── DashboardView.java            Orquestador principal y navegación superior
        ├── PorteriaInteligenteView.java  Operación rápida por teclado/carné/QR
        ├── BuscadorUniversalDialog.java  Paleta global Ctrl+K con debounce y RBAC
        ├── CentroIdentificacionView.java Facial 1:1, carné, QR firmado y documento
        ├── CentroMonitoreoView.java      Monitoreo operativo en vivo con gráficos
        ├── CentroAlertasView.java        Alertas de permanencia, incidentes y restricciones
        ├── CentroEmergenciasView.java    Listado de ingresos abiertos imprimible y CSV
        ├── CalendarioVisitasView.java    Calendario mensual/diario de visitas reales
        ├── CalendarioAsistenciaView.java Historial mensual individual en expediente
        ├── GestionVehiculosView.java     Gestión visual de placas vinculadas a visitas
        ├── MapaEdificiosView.java        Complejo isométrico interactivo y directorio
        ├── ExpedienteDigitalView.java    Expediente individual completo
        ├── RelevoTurnosView.java         Corte de turno e impresión de acta
        ├── ModoPresentacionView.java     Guía de demostración local (solo modo demo)
        ├── ExportacionDocumentalDialog.java Exportación CSV auditada e impresión documental
        ├── FichasDetalleSica.java        Fichas estructuradas por entidad (sin TextArea)
        ├── ComponentesSica.java          Tablas paginadas, formularios y selectores
        ├── AvataresSica.java             Retratos de estudio locales 320×320 / 80×80 con caché
        ├── IconosSica.java               Iconografía vectorial SVGPath y emblemas geométricos
        ├── DialogosSica.java             Comandos, tutorial, ayuda y preferencias visuales
        ├── TemaSica.java                 Tema claro/oscuro, densidad y escala tipográfica
        └── NotificadorGui.java           Sondeo concurrente deduplicado en hilo daemon
```

### Relación con MVC
- **Modelo (`domain.entity`):** `Usuario`, `UsuarioReferencia`, `Rol`, `Permiso`, `Empresa`, `Persona`, `Visita`, `Incidente`, `BitacoraAuditoria`.
- **Controlador (`application`):** `AutenticacionService`, `AutorizacionService`, `VisitaService`, `PersonaService`, `EmpresaService`, `UsuarioService`, `IncidenteService`, `ReporteService`, `CredencialQrService`, `IdentificacionAccesoService`, `ExpedienteDigitalService`, `ConsultaVisitanteService`, `BusquedaSicaService`, `AlertasAccesoService`, `ExportacionSicaService`, `FotoPerfilDemoService`.
- **Vista (`presentation.gui` y `presentation.console`):** interfaz gráfica JavaFX y alternativa completa por consola.

## Modelo de datos

Definido en [`src/main/resources/db/schema.sql`](src/main/resources/db/schema.sql) (esquema inalterado y compatible 100 % con los requisitos originales).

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
    persona_estados_acceso {
        int id PK
        string nombre_estado UK
    }
    visita_estados {
        int id PK
        string nombre_estado UK
    }
    empresas {
        int id PK
        string nombre
        string contacto_principal
    }
    personas {
        int id PK
        string nombre
        string documento_identidad UK
        int empresa_id FK
        enum tipo_persona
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
        text descripcion
    }
    bitacora_auditoria {
        bigint id PK
        int usuario_id FK
        timestamp fecha_hora
        string accion_realizada
        string tabla_afectada
        int registro_id_afectado
        text detalles
    }
```

## Fundamentos de implementación

### Programación orientada a objetos, lambdas y flujos de datos

`Visita`, `Persona` y `Usuario` encapsulan datos y validaciones del dominio. Las implementaciones JDBC cumplen las interfaces de repositorio y los servicios coordinan las operaciones. `VisitaService` usa lambdas y Stream API para filtrar y ordenar consultas operativas. La [guía de sustentación](docs/sustentacion-sica.md) enlaza los métodos y sus fragmentos.

### Principios SOLID aplicados
- **S (Responsabilidad única):** cada servicio gestiona un agregado o caso de uso específico; la GUI separa cada centro operativo, ficha, diálogo, motor de avatares y tema en clases dedicadas.
- **O (Abierto/Cerrado):** nuevos roles y permisos se administran desde MySQL; `TablaPaginada<T>`, `FormularioDialogo<R>` y `FichasDetalleSica` se extienden por composición.
- **L (Sustitución de Liskov):** las implementaciones JDBC sustituyen de forma transparente a los contratos de `domain.repository` y a los repositorios falsos en JUnit 5.
- **I (Segregación de interfaces):** contratos específicos por agregado (`PersonaRepository`, `VisitaRepository`, `BusquedaSicaRepository`, `FotoPerfilRepository`, etc.).
- **D (Inversión de dependencias):** todos los servicios dependen de interfaces del dominio; `SicaApplication` y `Main` inyectan implementaciones concretas por constructor.

### Patrones de diseño aplicados (6)
1. **Singleton:** `DatabaseConnection` centraliza la configuración JDBC; cada consulta abre y cierra su propia conexión.
2. **Repository:** interfaces en `domain.repository` que aíslan el negocio de SQL/JDBC.
3. **Data Mapper:** repositorios JDBC que traducen `ResultSet` en entidades inmutables.
4. **Unit of Work / Transacción atómica:** `JdbcAuditoriaTransaccion` y los repositorios JDBC confirman o revierten en una sola transacción los cambios operativos junto con su registro en `bitacora_auditoria`.
5. **DTO / Proyección:** `UsuarioReferencia`, `ExpedientePersona`, `ExpedienteUsuario`, `IngresoAbierto` y `Resultado` exponen únicamente datos autorizados sin filtrar `passwordHash`.
6. **Inyección de dependencias por constructor:** desacopla servicios, repositorios y vistas, habilitando pruebas aisladas sin base de datos.

> **Lambdas y API Stream:** utilizados en filtros, ordenamientos, agregaciones de reportes, agrupación de ocupación, normalización de búsqueda y cálculo de métricas en los centros ejecutivos.

## Seguridad, RBAC, concurrencia y auditoría

- **RBAC verificado en tiempo real:** `AutorizacionService` consulta en MySQL el estado activo, rol y permisos vigentes del usuario antes de cualquier lectura o escritura; la visibilidad en la interfaz nunca reemplaza el control del servidor de aplicación.
- **Filtro obligatorio por anfitrión:** el rol `Funcionario de Empresa` y la categoría `SOLICITUDES` quedan acotados automáticamente al `usuario.id` del anfitrión en `VisitaService` y `BusquedaSicaService`.
- **Autenticación BCrypt:** contraseñas verificadas con BCrypt; las fichas, proyecciones (`UsuarioReferencia`) y exportaciones jamás exponen hashes ni credenciales.
- **Auditoría inmutable:** los triggers `trg_bitacora_auditoria_no_update` y `trg_bitacora_auditoria_no_delete` impiden `UPDATE` y `DELETE` sobre `bitacora_auditoria`.
- **Neutralización de fórmulas en CSV:** `ExportacionSicaService` neutraliza celdas con `=`, `+`, `-`, `@`, `\t` o `\r`, escapa comillas/saltos de línea y audita cada exportación (`SOLICITUD_EXPORTACION_INGRESOS_ABIERTOS`).
- **Concurrencia y transacciones:**
  Consulta las reglas de transición, bloqueos y manejo de resultados inciertos en [Integridad operativa de SICA](docs/integridad-operativa-sica.md).
  - Transiciones condicionales verificando `estado_visita_id` esperado para evitar sobrescrituras por decisiones simultáneas.
  - Bloqueo pesimista (`SELECT ... FOR UPDATE`) sobre la persona y su visita abierta durante el registro de entrada.
  - Consultas, búsqueda global, alertas y escrituras fuera del hilo de JavaFX (`Task` / `ExecutorService` daemon) con cancelación de vistas obsoletas.
  - Sondeo de avisos (`NotificadorGui`) cada 2 segundos en hilo daemon con deduplicación atómica.

## Instalación y ejecución

### Prerrequisitos
- **JDK 21** o superior
- **Maven 3.9** o superior
- **MySQL 8** en ejecución en el puerto configurado

### Instalación inicial

1. **Crear el esquema y cargar los datos base de demostración:**
   ```powershell
   cmd /c "mysql -u root -p < src\main\resources\db\schema.sql"
   cmd /c "mysql -u root -p < src\main\resources\db\data.sql"
   ```

2. **(Opcional) Cargar simulación operativa realista de 6 meses (aditiva e idempotente):**
   ```powershell
   cmd /c "mysql --default-character-set=utf8mb4 -u root -p < src\main\resources\db\simulacion-6-meses.sql"
   ```
   *(También está disponible la simulación ligera de 8 semanas en `src\main\resources\db\actividad-demo.sql`.)*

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

5. **Compilar y ejecutar las pruebas automatizadas aisladas:**
   ```powershell
   mvn -B "-Dsica.demo.smoke=false" clean verify
   ```

6. **Verificar conexión y esquema en MySQL:**
   ```powershell
   mvn compile exec:java "-Dexec.args=--check-db"
   ```

7. **Ejecutar la aplicación:**
   - **Interfaz gráfica JavaFX (principal):**
     ```powershell
     mvn javafx:run
     ```
   - **Alternativa de consola:**
     ```powershell
     mvn compile exec:java
     ```

### Ejecución habitual

Después de la instalación inicial no es necesario recrear la base:

```powershell
mvn compile exec:java "-Dexec.args=--check-db"
mvn javafx:run
```

Para diagnosticar el servicio MySQL sin modificar registros:

```powershell
Get-Service *mysql*
Get-NetTCPConnection -LocalPort 3306 -State Listen
```

El nombre del servicio de Windows puede variar. No asumas que `MySQL80` es el servicio activo: identifica el servicio que atiende el puerto configurado y revisa su ruta de datos. En este entorno se observó `MySQL80N`, pero no es un requisito universal. No inicies dos instancias que apuntan a los mismos archivos de datos.

Compara el PID que escucha en el puerto con `sc.exe queryex NOMBRE_DEL_SERVICIO`. Consulta `sc.exe qc NOMBRE_DEL_SERVICIO` para localizar su archivo de configuración. Verifica que la URL JDBC, el puerto y la base correspondan a esa instancia.

| Error | Qué comprobar |
|---|---|
| Conexión rechazada o agotada | Comprueba que MySQL escucha en el host y puerto de `SICA_DB_URL` o `db.url`. |
| `1045` | Comprueba la cuenta de conexión de MySQL y su contraseña local. |
| `1049` | Comprueba el nombre de la base y si ejecutaste la instalación inicial. |
| `1044` o `1142` | Comprueba los permisos SQL de la cuenta de conexión. |
| Credenciales inválidas en la pantalla de SICA | Comprueba el correo, la contraseña y el estado de la cuenta de SICA. |

### Variables de entorno

| Variable | Uso |
| --- | --- |
| `SICA_DB_URL`, `SICA_DB_USER`, `SICA_DB_PASSWORD` | Configuración JDBC por proceso. Tiene prioridad sobre cada valor equivalente del archivo local. |
| `SICA_MODO_DEMO`, `SICA_DEMO_PASSWORD` | Activación explícita y contraseña ficticia para precarga en una base de demostración. |
| `SICA_QR_SECRET` | Clave local para firmar y validar QR de visita. Configura la misma clave en las instancias que comparten credenciales. |

## Pruebas automatizadas e integración continua

### Suite JUnit 5 (126 pruebas registradas; 124 aisladas y 2 integraciones optativas)

- **124 pruebas aisladas** (sin requerir MySQL ni credenciales) ejecutadas con `mvn -B -Dsica.demo.smoke=false test`.
- **Dos pruebas de integración optativas** en `InicioDemoMySqlTest`. La prueba de bandeja, monitoreo y buscador se puede ejecutar en modo de solo lectura. La prueba gráfica de los cuatro roles registra auditoría y debe ejecutarse contra una base aislada con las credenciales demo configuradas.

| Paquete de pruebas | Clases y cobertura principal |
|---|---|
| `application` (16 clases) | `Autenticacion`, `Autorizacion`, `BusquedaSica`, `AlertasAcceso`, `ExportacionSica`, `ExpedienteDigital`, `FotoPerfilDemo`, `ConsultaVisitante`, `CredencialQr`, `IdentificacionAcceso`, `CredencialesDemostracion`, `Empresa`, `Persona`, `Usuario`, `Visita`, `Incidente`, `Reporte` |
| `infrastructure.persistence` (1 clase) | `JdbcAuditoriaTransaccionTest` — atomicidad y rollback con auditoría |
| `presentation.console` (2 clases) | `ConsolaSicaTest`, `NotificadorConsolaTest` — menú dinámico RBAC y avisos |
| `presentation.gui` (10 clases) | `AccesoRapidoDemoTest`, `AvataresSicaTest`, `CatalogoOperacionesSicaTest`, `GeneradorQrSicaTest`, `InicioDemoMySqlTest`, `NotificadorGuiTest`, `OperacionInteligenteGuiTest`, `PreferenciasAprendizajeTest`, `PreferenciasVisualesTest`, `SimplificacionUxTest` |

### Integración continua (GitHub Actions)

El flujo [`.github/workflows/ci.yml`](.github/workflows/ci.yml) compila y verifica el proyecto con Temurin Java 21, permisos mínimos (`contents: read`, `persist-credentials: false`) y `mvn -B -Dsica.demo.smoke=false clean verify` en ramas `main`, `develop`, `release/**` y `hotfix/**`.

> **Nota de estado:** El comando de CI fue verificado localmente con éxito; la ejecución remota en GitHub Actions quedará pendiente hasta que el usuario autorice realizar commit y push al repositorio remoto.

## Git Flow y Conventional Commits

- `main`: rama estable de entrega.
- `develop`: rama principal de integración.
- Ramas temporales recomendadas: `feature/<nombre>`, `fix/<nombre>`, `docs/<nombre>`.
- Mensajes de commit bajo **Conventional Commits** (`feat:`, `fix:`, `refactor:`, `test:`, `docs:`, `chore:`).

## Limitaciones conocidas y propuestas pendientes de autorización

### Limitaciones técnicas actuales
- Preferencias visuales, favoritos, accesos recientes y estado del tutorial se almacenan localmente en `java.util.prefs.Preferences` para no modificar el esquema de MySQL.
- Las notificaciones entre sesiones funcionan mediante sondeo periódico a MySQL cada 2 segundos, sin servidor push ni WebSockets.
- La ocupación y el Centro de Emergencias reflejan ingresos abiertos registrados en SICA, no ubicación física verificada ni telemetría en tiempo real.
- La Gestión de Vehículos muestra exclusivamente atributos persistidos en `visitas.vehiculo_placa`, sin marca, modelo, color ni rastreo GPS.
- La impresión documental utiliza `PrinterJob` nativo de JavaFX; la exportación directa a archivo PDF requiere autorizar una librería dedicada en `pom.xml`.
- En modo consola, si la terminal no provee `System.console()`, la contraseña escrita puede mostrarse en pantalla.

### Propuestas que requieren autorización explícita de esquema o arquitectura
- **Mapa físico de edificios:** tablas `edificios` y `empresa_edificio` para vincular empresas a torres/pisos persistidos (actualmente `MapaEdificiosView` usa agrupación organizativa A–D).
- **Historial inmutable de relevos de turno:** tabla `relevos_turno` para persistir actas firmadas entre operadores (actualmente `RelevoTurnosView` muestra datos en vivo y permite impresión).
- **Evidencias documentales y ciclo de vida de carnés:** tablas `evidencias` y `carnes_empresariales` para adjuntos de incidentes/visitas y vigencias independientes del estado de persona.
- **Biometría nativa y cámara en vivo:** integración de librería de cámara/SDK biométrico con evaluación de privacidad.
- **Escenario B (escaneo desde teléfono del visitante):** microservicio HTTPS aislado en red interna sin exponer MySQL.

## Autoría y créditos

Proyecto presentado por Moisés Giraldo Alzate. Las contribuciones y sus fechas se conservan en el historial de Git. Consulta la [guía técnica y cronología verificable](docs/sustentacion-sica.md).
