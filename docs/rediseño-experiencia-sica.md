# SICA — Rediseño de Experiencia de Usuario y Arquitectura Visual Empresarial

**Fecha:** 2026-11-30
**Responsable:** Antigravity (Vistas JavaFX, componentes visuales y CSS)
**Coordinación:** Sin modificaciones sobre backend/servicios de Codex (`application/`, `domain/`, `infrastructure/`, `db/`), ni sobre `README.md` o `src/test/` asignados a Copilot.

---

## 1. Auditoría de experiencia de usuario (antes del rediseño)

Al inspeccionar la aplicación en vivo (`docs/images/02-dashboard-superusuario.png` y `05-dashboard-guarda.png`) y el código fuente de la interfaz gráfica, se detectaron los siguientes problemas estructurales:

| Hallazgo auditado | Impacto observado antes | Solución aplicada |
|---|---|---|
| **Saturación de botones en Inicio** | El panel de Superusuario mostraba más de **40 botones simultáneos** repartidos entre 6 KPIs, 9 botones multicolores en *Flujo rápido*, ~20 botones en el mosaico de *Módulos* y 10 botones extra en *Centros ejecutivos*. | Se eliminaron las paredes de botones redundantes de Inicio y se organizó el espacio con **1 acción principal (`.btn-primary-cta`)** + **1 menú compacto `Más acciones ▾`** y navegación superior persistente por rol. |
| **Barra superior congestionada** | 9–10 botones en la cabecera (`Inicio`, `Avisos`, `Buscar`, `Preferencias`, `Ayuda`, `⛶`, `Presentación`, usuario y `Cerrar sesión`). | Se consolidaron las utilidades secundarias en un menú discreto **`Opciones ▾`** (`Comandos`, `Preferencias`, `Ayuda`, `Pantalla completa`, `Modo presentación`), dejando visibles solo marca, `Buscar (Ctrl+K)`, `Avisos`, `Opciones`, perfil y `Cerrar sesión`. |
| **Navegación oculta en Inicio y sobrecargada** | `barraModulos` permanecía oculta en Inicio y agrupaba 18+ opciones en un único desplegable genérico de *Control de acceso*. | Se implementó una **barra horizontal persistente de Nivel 1 adaptada al rol** (4–5 secciones claras, sin menú lateral permanente) con indicador de sección activa y filtrado estricto por permisos RBAC. |
| **Filas largas de botones en tablas** | Las tablas de *Personas* y *Visitas* mostraban entre 6 y 8 botones en fila (incluyendo `Eliminar` junto a acciones cotidianas). | Reducción a **1 acción principal + 1 acción frecuente + `Más acciones ▾`** (`MenuButton` con acciones secundarias y destructivas protegidas por confirmación). |
| **Duplicación en agenda de Funcionario** | `crearAgendaFuncionario` repetía botones de *Prerregistrar invitado* y *Bandeja asignada* ya presentes en la cabecera y el banner de atención. | Se limpió la tarjeta para mostrar exclusivamente la lista accionable de próximas visitas a cargo. |
| **Complejo empresarial desconectado de personas** | Al seleccionar una empresa en `MapaEdificiosView` solo se mostraba su ficha básica y un salto al módulo de empresas. | Ahora muestra el diagrama interactivo **Edificios ↔ Empresas**, personas vinculadas con miniatura local y navegación directa al `ExpedienteDigitalView` (aclarando que afiliación empresarial ≠ ubicación física). |
| **Expediente personal sin franja de indicadores** | Faltaba un resumen inmediato de última entrada, última salida, presencia y credencial, y las pestañas superaban 7 elementos. | Se añadió la franja de 4 indicadores clave, se consolidó `Línea de tiempo` + `Visitas` dentro de `Movimientos` y se redujeron las acciones de cabecera a `Ver carné` + `Más acciones ▾`. |
| **Procesos de múltiples etapas sin guía visual** | *Invitado no anunciado* y *Pase temporal por olvido* abrían formularios planos sin indicar en qué fase del flujo se encontraba el operador. | Se creó e integró **`StepperSica`** con secuencia visual reactiva respetando 100 % las validaciones originales de `VisitaService`. |

---

## 2. Arquitectura de información en cuatro niveles

1. **Nivel 1 — Navegación horizontal principal del rol (`.role-nav-bar`):** siempre visible bajo la barra institucional, sin menú lateral permanente, adaptada al rol y filtrada estrictamente por los permisos reales en MySQL:
   - **Superusuario:** `Inicio` · `Complejo empresarial ▾` · `Directorios ▾` · `Actividad ▾` · `Configuración ▾`
   - **Supervisor de Seguridad:** `Centro de control` · `Movimientos ▾` · `Alertas ▾` · `Incidentes ▾` · `Reportes ▾`
   - **Guarda de Seguridad:** `Portería` · `Control de acceso ▾` · `Movimientos ▾` · `Solicitudes ▾` · `Novedades y relevo ▾`
   - **Funcionario de Empresa:** `Inicio` · `Agenda ▾` · `Invitados ▾` · `Solicitudes ▾` · `Historial ▾`
   - **Visitante (vista pública):** secuencia clara `1. Bienvenida · 2. Consulta · 3. Verificación · 4. Instrucciones` en `PortalVisitanteView` + opción `Modo Quiosco`.
2. **Nivel 2 — Módulos y centros especializados:** Portería Inteligente, Centro de Identificación, Centro de Monitoreo, Centro de Alertas, Centro de Emergencias, Calendario de Visitas, Gestión de Vehículos, Complejo Empresarial (Edificios), Relevo de Turnos y Reportes.
3. **Nivel 3 — Directorios, expedientes y actividad:** tablas paginadas con preservación de filtros al volver, fichas visuales estructuradas (`FichasDetalleSica`) y expedientes digitales completos (`ExpedienteDigitalView`).
4. **Nivel 4 — Acciones contextuales del elemento seleccionado:** botón principal único (`.btn-primary-cta`), acción frecuente y menú compacto `Más acciones ▾` (`.btn-more-menu`) con estados `disableProperty()` vinculados a la selección y permisos reales.

---

## 3. Nuevos componentes visuales y mejoras implementadas

### 3.1 `AnimacionesSica.java`
Biblioteca centralizada de animaciones nativas JavaFX (`FadeTransition`, `TranslateTransition`, `ScaleTransition`, `ParallelTransition`, `SequentialTransition`, `Timeline`) con duraciones sobrias de **130 a 230 ms** (`Interpolator.EASE_OUT`) y respeto total por la preferencia del usuario (`configuracionVisual.animacionesSuaves()`). Aplicada a cambios de módulo, selección de edificios isométricos, apertura de expedientes, paneles de detalle, diálogo `Ctrl+K`, confirmaciones y transiciones de `LoginView` y `PortalVisitanteView`.

### 3.2 `StepperSica.java`
Componente horizontal de etapas numeradas con nodos completados (`✓`), etapa activa, conectores progresivos y texto guía dinámico. Integrado en:
- **Invitado no anunciado (`DashboardView.registrarInvitadoNoAnunciadoAsync`):** `1. Identificar → 2. Datos → 3. Solicitud → 4. Autorización → 5. Entrada`.
- **Pase temporal por olvido de carné (`DashboardView.registrarPaseTemporalAsync`):** `1. Trabajador → 2. Anfitrión → 3. Solicitud → 4. Autorización`.

### 3.3 `DiagramasSica.java`
Diagramas funcionales alimentados exclusivamente con estados y conteos reales de MySQL (sin datos ficticios):
- **Ciclo de vida de visitas del complejo (`cicloDeVidaVisitas`):** muestra conteos reales en `1. Solicitudes (Pendiente / Olvido) → 2. Autorizadas (Aprobado / Rechazado) → 3. En complejo (Dentro) → 4. Finalizadas (Fuera / Regularizadas)`, con clic interactivo para filtrar las visitas directamente.
- **Estado individual de visita (`diagramaEstadoVisitaIndividual`):** cubre los 8 estados del dominio incluyendo `EXPIRADO`, integrado en el *Resumen* del expediente personal.
- **Relación complejos ↔ empresas y actividad (`relacionEdificiosEmpresas`):** barras proporcionales interactivas por edificio (A–D) integradas en `MapaEdificiosView`.
- **Secuencia de relevo de turno (`flujoRelevoTurno`):** flujo real de 4 etapas integrado en `RelevoTurnosView`.

### 3.4 Mejoras sobre vistas existentes
- **`DashboardView.java`:** topbar depurada, barra horizontal Nivel 1 por rol, dashboards enfocados en preguntas operativas por rol, reducción de botones en tablas (`Personas`, `Visitas`, `Empresas`, `Usuarios`), integración de Steppers y diagramas.
- **`MapaEdificiosView.java`:** diagrama interactivo Edificios ↔ Empresas, animación centralizada en torres isométricas (`AnimacionesSica.resaltarSeleccionEdificio`), sección de personas vinculadas en formato `FlowPane` con miniaturas locales y acceso directo al expediente (con aviso explícito de que afiliación empresarial no equivale a ubicación física actual).
- **`ExpedienteDigitalView.java`:** franja de 4 indicadores clave (`Última entrada`, `Última salida`, `Presencia registrada`, `Credencial`), cabecera con acción principal `Ver carné` + `Más acciones ▾`, pestañas normalizadas (`Resumen`, `Movimientos`, `Calendario`, `Credenciales`, `Evidencias`, `Incidentes`) y diagrama del estado de la última visita.
- **`BuscadorUniversalDialog.java`:** mantiene las 9 categorías RBAC de `BusquedaSicaService` e incorpora accesos directos a `Edificio A–D` (cuando aplica `consultar_empresa`) y a `Operaciones autorizadas (Ctrl+Shift+K)`.
- **`src/main/resources/styles/sica.css`:** tokens centralizados para `.role-nav-bar`, `.btn-primary-cta`, `.btn-more-menu`, `.topbar-menu-quiet`, `.role-hero-card`, `.stepper-*`, `.diagram-*` y `.dossier-indicator-strip`, con soporte completo en **tema claro y tema oscuro**.

---

## 4. Comparativa visual profunda (referencias Linear · Verkada · Nexus · SenseHR · Shadcn UI · Envoy)

### Evolución Antes → v1 → v2 (Superusuario)

| Antes (40+ botones, doble barra oscura) | v2 — Inspiración Shadcn / Linear / Nexus (`1366×768`) |
|---|---|
| ![Antes Superusuario](images/02-dashboard-superusuario.png) | ![v2 Superusuario 1366](images/40-v2-admin-1366.png) |

### Adaptabilidad multi-resolución y tema oscuro (`1280×720` · `1366×768` · `1920×1080`)

| Portátil compacto (`1280×720`, cero recortes) | Tema oscuro panorámico (`1920×1080`, inspiración Nexus) |
|---|---|
| ![v2 Admin 1280x720](images/41-v2-admin-1280.png) | ![v2 Admin oscuro 1920x1080](images/42-v2-admin-oscuro-1920.png) |

### Dashboards especializados por rol

| Supervisor — Centro de operaciones (`1366×768`) | Guarda — Control de portería (`1366×768`) |
|---|---|
| ![v2 Supervisor](images/43-v2-supervisor-1366.png) | ![v2 Guarda](images/44-v2-guarda-1366.png) |

| Funcionario — Tarjetas compactas con foto y Aprobar/Rechazar (`1366×768`) | Visitantes — Portal minimalista estilo Envoy (`1280×720`) |
|---|---|
| ![v2 Funcionario](images/45-v2-funcionario-1366.png) | ![v2 Visitante Envoy](images/48-v2-visitante-envoy.png) |

### Complejo arquitectónico isométrico (Nexus) y Expediente Bento (SenseHR)

| Complejo arquitectónico con retícula isométrica y leyenda | Expediente personal Bento con banda superior y 4 KPIs |
|---|---|
| ![v2 Complejo Nexus](images/46-v2-complejo-nexus.png) | ![v2 Expediente SenseHR](images/47-v2-expediente-sensehr.png) |

### Sistema visual v2 incorporado sobre la iteración anterior
- **Topbar unificada de una sola fila (56 px, `.unified-topbar`):** elimina la doble barra superior oscura y coloca los módulos del rol con indicador inferior de 2 px junto a la píldora `Buscar… Ctrl+K`, `Avisos`, `Opciones ▾`, avatar y `Cerrar sesión`.
- **`GraficosSica.java` (Canvas JavaFX nativo):** reemplaza el `BarChart` por defecto con curvas suaves Bezier con degradado translúcido y escalas enteras limpias (`crearSparkline` en cada KPI y `crearAreaEntradasSalidas` de 14 días).
- **Tarjetas KPI hairline (`.kpi-modern-card`):** superficies `#FFFFFF` (`#141821` oscuro) con bordes `1px`, sparkline real de 7 días y enlace de detalle en pie, eliminando los bloques pastel saturados.
- **Tabla minimalista de actividad reciente (`crearTablaActividadReciente`):** filas hairline con retratos circulares, fechas alineadas y *dot pills* semánticos suaves (`.dot-pill-*`).
- **Selector multicuenta en `LoginView`:** consume en segundo plano `AutenticacionService.cuentasDemostracion` y `precargarDemostracion` entregados por Codex cuando existen múltiples cuentas demo activas para un rol.

---

## 5. Verificación funcional y técnica

- **Compilación y pruebas aisladas:** `mvn -B -o "-Dsica.demo.smoke=false" clean verify` → **BUILD SUCCESS** (`92` clases principales + `31` clases de prueba; **110 pruebas: 108 OK, 0 fallos, 0 errores, 2 omitidas**).
- **Prueba en vivo contra MySQL y JavaFX (`InicioDemoMySqlTest`):** `mvn -B -o "-Dsica.demo.smoke=true" "-Dtest=InicioDemoMySqlTest" test` → **BUILD SUCCESS · 2/2 OK** verificando autenticación, apertura y cierre de sesión de los 4 roles, bandeja por anfitrión, monitoreo, buscador `BusquedaSicaService` y `PortalVisitanteView`.
- **Revisión visual comparativa (`40`–`48`):** las 9 capturas v2 (`1280×720`, `1366×768` y `1920×1080`, claro y oscuro) fueron renderizadas en vivo contra MySQL e inspeccionadas directamente; tras la inspección se corrigieron la alineación de columnas en `Actividad reciente` (`1920×1080`), el radio de `.dossier-avatar-ring` en el expediente y la coherencia de género en `AvataresSica` para nombres femeninos como `Beatriz`.
- **Integridad de Git:** `git diff --check` sin errores; no se modificaron archivos de backend ni `README.md`, y no se realizó commit, merge ni push.

---

## 6. Contratos coordinados y limitaciones documentadas

1. **Multiplicidad de cuentas demo en Login (§15):** integrado en `LoginView` mediante `AutenticacionService.cuentasDemostracion` y `precargarDemostracion` (con ejecución fuera del hilo JavaFX); con la base semilla mínima (`data.sql`, 1 cuenta por rol) el selector permanece oculto automáticamente y aparece cuando hay múltiples cuentas activas cargadas (por ejemplo `simulacion-6-meses.sql`).
2. **Edificios físicos y relevos persistentes:** `MapaEdificiosView` mantiene la nota explícita de agrupación administrativa A–D mientras no exista esquema autorizado (`edificios` / `empresa_edificio`), y `RelevoTurnosView` mantiene el aviso sobre la tabla `relevos_turno`.
3. **Verificación de `src/test/` y `README.md`:** reservadas a Copilot conforme a las reglas de coordinación.
