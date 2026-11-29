# Transformación Visual Integral, Retratos Sintéticos, Fichas Estructuradas y Simulación de 6 Meses

> Documento independiente para consolidación y coordinación con Codex (sin editar `README.md`, `pom.xml`, `schema.sql` ni realizar `commit`/`merge`/`push` sin autorización).

---

## 1. Transformación visual integral y sistema de diseño

Se consolidó la identidad empresarial en [sica.css](../src/main/resources/styles/sica.css) manteniendo compatibilidad total con tema claro, tema oscuro, densidad cómoda/compacta y escalado de texto:

- **Paleta institucional**: azul marino `#142B49` / `#0F2038`, acento primario `#2563EB`, fondo `#F1F5F9`, superficies `#FFFFFF`, texto principal `#0F172A`, secundario `#64748B`, bordes `#DCE3ED`, éxito `#15803D`, alerta `#DC2626`, advertencia `#D97706` y acento `#7C3AED`.
- **Eliminación de cuadros de texto planos (`TextArea`)**:
  - Se reemplazó el `TextArea detalle` de `TablaPaginada<T>` en [ComponentesSica.java](../src/main/java/com/zona_acme/presentation/gui/ComponentesSica.java) por un contenedor estructurado configurable (`configurarDetalleVisual`) con respaldo automático de tarjetas clave-valor (`FichasDetalleSica.fichaTextoEstructurado`).
  - Se reemplazó el `TextArea resultados` en [DashboardView.java](../src/main/java/com/zona_acme/presentation/gui/DashboardView.java) por `StackPane contenedorResultado` renderizando fichas visuales por entidad.
  - Se conserva `TextArea` únicamente donde realmente corresponde editar texto extenso (descripción de incidentes).
- **Iconografía vectorial uniforme**: [IconosSica.java](../src/main/java/com/zona_acme/presentation/gui/IconosSica.java) centraliza 24 iconos `SVGPath` (usuarios, personas, empresas, visitantes, entradas, salidas, fotos, carnés, QR, cámara, incidentes, auditoría, seguridad, configuración, ayuda, notificaciones, reloj, éxito, error, impresión, expediente, correo, vehículo y llave) más emblemas geométricos para empresas ficticias (sin logotipos comerciales reales).

---

## 2. Fotografías corporativas sintéticas realistas y manifiesto local

Se generaron **24 retratos fotográficos corporativos sintéticos** en estudio (12 femeninos y 12 masculinos, fondo neutro `#E8EDF3`, iluminación uniforme, diversidad de edades adultas y vestimentas profesionales; sin personas reales ni fuentes biométricas), optimizados y almacenados localmente:

- **Perfiles de alta nitidez (`320×320` JPEG)**: [src/main/resources/media/profiles/](../src/main/resources/media/profiles/) (`portrait-01.jpg` .. `portrait-24.jpg`).
- **Miniaturas para tablas (`80×80` JPEG, ~2 KB)**: [src/main/resources/media/thumbs/](../src/main/resources/media/thumbs/) (`thumb-01.jpg` .. `thumb-24.jpg`).
- **Respaldo ilustrado sin conexión**: [src/main/resources/avatars/](../src/main/resources/avatars/) (`avatar-01.png` .. `avatar-24.png`) + monogramas automáticos.
- **Manifiesto verificable (procedencia, licencia, tamaños y respaldo)**: [src/main/resources/media/manifest.json](../src/main/resources/media/manifest.json).

### Carga segura y optimizada ([AvataresSica.java](../src/main/java/com/zona_acme/presentation/gui/AvataresSica.java))

- **Lista blanca estricta**: acepta únicamente `classpath:/media/profiles/portrait-01..24.jpg` y `classpath:/avatars/avatar-01..24.png` (totalmente compatible con `FotoPerfilDemoService` de Codex); nunca abre URLs externas ni rutas arbitrarias de disco.
- **Rendimiento**: miniaturas `80×80` con carga instantánea cacheada en tablas paginadas (altura fija uniforme `54 px`) y retratos `320×320` con carga asíncrona en fichas y expedientes.
- **Identidad visual coherente**: cada persona conserva el mismo retrato en tablas, expedientes, visitas, carnés, pases e incidentes; los usuarios reciben un retrato determinista por cuenta/rol sin mezclarlos jamás con `personas` por coincidencia de nombre.

---

## 3. Fichas visuales estructuradas y pantallas actualizadas

| Archivo | Rol y mejoras aplicadas |
| :--- | :--- |
| [FichasDetalleSica.java](../src/main/java/com/zona_acme/presentation/gui/FichasDetalleSica.java) | Fábrica de fichas profesionales para **Usuario** (foto 108–132 px, ID, correo, rol, estado, permisos efectivos en etiquetas sin contraseñas ni hashes + diálogo *"Ver ficha completa"*), **Persona** (foto 108 px, documento, empresa, tipo, acceso, accesos a Expediente y Carné), **Visita** (foto 102 px, QR real si está `Aprobado`, mini-línea de tiempo de 4 etapas: *Programada → Decisión → Entrada → Salida/Cierre*), **Empresa** (emblema SVG geométrico sin marcas reales), **Incidente** (foto, responsable, visita y bloque de descripción sin gravedad inventada) y **Auditoría** (acción, tabla, registro y detalle). |
| [ComponentesSica.java](../src/main/java/com/zona_acme/presentation/gui/ComponentesSica.java) | Nueva columna enriquecida `columnaConFoto` (miniatura + nombre destacado + subtítulo), altura uniforme `54 px` en `TablaPaginada<T>` y reemplazo definitivo del `TextArea` de detalle por `configurarDetalleVisual`. |
| [DashboardView.java](../src/main/java/com/zona_acme/presentation/gui/DashboardView.java) | Retrato del usuario autenticado en la barra superior; tablas enriquecidas con retratos/emblemas y fichas visuales en **Usuarios**, **Personas**, **Empresas**, **Visitas**, **Incidentes**, **Auditoría** y **Ocupación actual**; `mostrarHistorialPersonaAsync` conectado al **Expediente Digital** completo (`ExpedienteDigitalView` + `ExpedienteDigitalService`); `mostrarObjeto` y `mostrarTexto` sin `TextArea`. |
| [ExpedienteDigitalView.java](../src/main/java/com/zona_acme/presentation/gui/ExpedienteDigitalView.java) | Retrato de cabecera `116 px`, pestañas horizontales autorizadas (*Resumen*, *Línea de tiempo*, *Visitas*, *Credenciales*, *Fotografías y evidencias*, *Incidentes*) y tablas internas conectadas a `FichasDetalleSica`. |
| [PlantillasCredencialesView.java](../src/main/java/com/zona_acme/presentation/gui/PlantillasCredencialesView.java) | Carné empresarial imprimible (`PrinterJob`) y pase individual de visita con retratos sintéticos realistas y código QR firmado real (`CredencialQrService`). |
| [CentroIdentificacionView.java](../src/main/java/com/zona_acme/presentation/gui/CentroIdentificacionView.java) | Delegación de fotos de referencia a `AvataresSica.crearAvatar` (elimina carga directa de URLs externas y muestra los retratos locales en Vigilancia y Carné digital). |
| [PortalVisitanteView.java](../src/main/java/com/zona_acme/presentation/gui/PortalVisitanteView.java) | Consulta pública desacoplada de la ficha interna: valida documento + QR firmado fuera del hilo JavaFX mediante `ConsultaVisitanteService`, nunca expone fotos ni datos de terceros y limpia la pantalla al regresar. |
| [AccesoRapidoDemo.java](../src/main/java/com/zona_acme/presentation/gui/AccesoRapidoDemo.java) | Precarga opt-in conectada a `CredencialesDemostracion` con etiqueta visual discreta `Modo demostración local activo` y sin contraseñas en código. |
| [PanelEstadisticasSica.java](../src/main/java/com/zona_acme/presentation/gui/PanelEstadisticasSica.java) | Gráficos nativos JavaFX (actividad mensual de 6 meses, horarios pico y trabajadores vs. invitados) calculados exclusivamente sobre registros reales de MySQL. |

---

## 4. Simulación empresarial de 6 meses verificada en MySQL

Script reproducible (semilla `20261130L`), 100 % aditivo e idempotente (sin `DROP`, `TRUNCATE`, `DELETE` ni tablas temporales, compatible con los permisos granulares de `sica_app`): [src/main/resources/db/simulacion-6-meses.sql](../src/main/resources/db/simulacion-6-meses.sql).

- **Conteos verificados en `sica_zona_acme`**: **48** empresas, **76** usuarios (**12** activos), **1.216** personas (**711** trabajadores, **505** invitados, **20** restringidas, **1.216** con referencia fotográfica local), **8.637** visitas (junio–diciembre 2026, **90** en fecha actual), **67** incidentes y **1.290+** eventos de auditoría.
- **Integridad**: `0` salidas anteriores a entrada, `0` entradas futuras, `0` documentos duplicados, `0` correos duplicados, `0` registros `Dentro` sin `fecha_entrada`.
- **Rendimiento**: listado completo de 8.637 visitas en **47–96 ms**, búsqueda exacta por documento en **1 ms**, historial por persona en **1–2 ms**, ocupación actual en **1 ms**.

---

## 5. Galería de capturas reales verificadas (`1366×768`, tema claro y tema oscuro)

Todas las capturas corresponden a la ejecución real de JavaFX sobre la base MySQL poblada con 8.637 visitas:

### Usuarios — tabla enriquecida con retratos y ficha estructurada (sin `TextArea`)
![Usuarios con tabla fotográfica y ficha estructurada](images/14-usuarios-ficha-y-tabla.png)

### Expediente Digital con retrato corporativo `116 px`
![Expediente Digital con retrato corporativo](images/10-expediente-digital.png)

### Visitas — tabla enriquecida, ficha individual con mini-línea de tiempo y QR firmado real
![Visitas con ficha individual, mini-timeline y QR](images/16-visitas-ficha-timeline-qr.png)

### Plantillas oficiales de Carné Empresarial y Pase de Visita con QR real
![Plantillas de Carné y Pase con retratos realistas](images/11-plantillas-credenciales.png)

### Fichas de Empresas (emblema geométrico), Incidentes y Auditoría
![Fichas de Empresas, Incidentes y Auditoría](images/17-empresas-incidentes-fichas.png)

### Verificación de Tema Oscuro (contraste, permisos, mini-timeline y QR)
![Verificación en Tema Oscuro](images/18-tema-oscuro-fichas.png)

### Portal de Consulta para Visitantes (verificado en vivo con QR firmado)
![Portal de Consulta para Visitantes](images/12-portal-visitante.png)

### Analítica Operativa de 6 Meses sobre las 8.637 visitas reales de MySQL
![Analítica Operativa de 6 Meses](images/13-estadisticas-6-meses.png)

---

## 6. Pruebas automatizadas y limitaciones declaradas

- **Maven (`mvn test -o`)**: **101 pruebas ejecutadas, 0 fallos, 0 errores** (`2` pruebas opcionales de integración MySQL en `InicioDemoMySqlTest` omitidas por defecto), incluyendo las pruebas ampliadas de [AvataresSicaTest.java](../src/test/java/com/zona_acme/presentation/gui/AvataresSicaTest.java) (manifiesto + 24 retratos + 24 miniaturas + 24 respaldos + lista blanca + asignación determinista de usuarios) y [AccesoRapidoDemoTest.java](../src/test/java/com/zona_acme/presentation/gui/AccesoRapidoDemoTest.java).
- **Limitaciones honestas**:
  - Los 24 retratos corporativos son **fotografías sintéticas generadas con IA exclusivamente para demostración** (no personas reales ni capturas de cámara).
  - La captura de evidencias fotográficas de entradas/salidas/incidentes en vivo continúa sujeta a la ampliación autorizada de esquema y hardware de cámara documentada en [expedientes-digitales.md](expedientes-digitales.md).
  - No se ejecutó `git commit`, `git merge` ni `git push`; queda pendiente la consolidación final del `README.md` y autorización de commits.


---

## 7. Fase Final: Centros Ejecutivos, Edificios Isométricos y Modo Presentación

Se añadieron cinco experiencias empresariales integradas directamente en [DashboardView.java](../src/main/java/com/zona_acme/presentation/gui/DashboardView.java) (respetando estrictamente los permisos efectivos de cada rol y sin modificar reglas de negocio ni el esquema de MySQL):

| Módulo | Archivo | Funcionalidad verificada |
| :--- | :--- | :--- |
| **Centro de Monitoreo** | [CentroMonitoreoView.java](../src/main/java/com/zona_acme/presentation/gui/CentroMonitoreoView.java) | 6 indicadores reales (ocupación distinta, entradas hoy, salidas hoy, aprobadas, pendientes, incidentes 48 h), alertas operativas, gráficos de 6 meses, actividad reciente con retratos y actualización discreta configurable cada 15 s fuera del hilo JavaFX (`detener()` automático al cambiar de vista o cerrar sesión). |
| **Centro de Emergencias** | [CentroEmergenciasView.java](../src/main/java/com/zona_acme/presentation/gui/CentroEmergenciasView.java) | Listado de alta legibilidad de personas con ingreso abierto (`VisitaService.buscarDentro`), retratos sintéticos, filtros por búsqueda/tipo/empresa, 4 contadores reales, acceso a ficha/expediente y vista de impresión (`PrinterJob`). Aclara explícitamente que refleja ingresos abiertos registrados y no ubicación física verificada. |
| **Calendario de Visitas** | [CalendarioVisitasView.java](../src/main/java/com/zona_acme/presentation/gui/CalendarioVisitasView.java) | Navegación mensual (`← Mes anterior`, `Hoy`, `Mes siguiente →`), conteos diarios reales por estado con icono + texto + color, panel de agenda del día con retratos, ficha individual de visita con mini-línea de tiempo/QR y retorno inmediato a la vista tabular. |
| **Edificios Interactivos** | [MapaEdificiosView.java](../src/main/java/com/zona_acme/presentation/gui/MapaEdificiosView.java) | Representación isométrica 2.5D en JavaFX puro (`Edificio A`, `B`, `C`, `D`) sin motores 3D pesados, con resaltado y animaciones suaves (respetando preferencias de reducción de movimiento), directorio real de empresas agrupado administrativamente, conteos reales desde MySQL y navegación hacia la ficha empresarial. |
| **Modo Presentación y Actividad en Vivo** | [ModoPresentacionView.java](../src/main/java/com/zona_acme/presentation/gui/ModoPresentacionView.java) | Visible **exclusivamente** cuando el entorno local de demostración está activo (`AccesoRapidoDemo.modoDemoActivo`), sin omitir BCrypt ni RBAC. Incluye botón de pantalla completa (`F11`), cierre seguro de sesión, accesos rápidos a paneles autorizados, 6 escenarios ficticios copiables/verificables, guía de sesiones simultáneas y contrato `ControlSimuladorDemo` (Iniciar/Pausar/Detener) honesto para un eventual simulador backend. |
| **Reportes Visuales e Impresión** | [DashboardView.java](../src/main/java/com/zona_acme/presentation/gui/DashboardView.java) | Enriquecimiento del Reporte Operativo con gráficos de horarios pico, trabajadores vs. invitados y botón de impresión directa (`PrinterJob`), además del consumo de `UsuarioService.consultarExpediente` para mostrar permisos asignados incluso en cuentas inactivas. |

### Capturas reales verificadas de la Fase Final (`1366×768`)

- **Centro de Monitoreo Operativo**: ![Centro de Monitoreo](images/19-centro-monitoreo.png)
- **Centro de Emergencias (ingresos abiertos)**: ![Centro de Emergencias](images/20-centro-emergencias.png)
- **Calendario Empresarial de Visitas**: ![Calendario de Visitas](images/21-calendario-visitas.png)
- **Mapa Isométrico Interactivo de Edificios**: ![Edificios Interactivos](images/22-edificios-interactivos.png)
- **Modo Presentación Local**: ![Modo Presentación](images/23-modo-presentacion.png)


---

## 8. Operación Inteligente (Portería, Ctrl+K, Quiosco, Alertas, Vehículos, Asistencia, Relevos y Exportación)

Módulos autocontenidos y verificados sobre los servicios reales de Codex (sin editar `pom.xml`, migraciones ni repositorios, y sin re-editar simultáneamente `DashboardView.java` para evitar conflictos con Codex):

| Fase / Módulo | Archivo | Servicio real integrado | Estado y punto de enganche |
| :--- | :--- | :--- | :--- |
| **1. Portería Inteligente** | [PorteriaInteligenteView.java](../src/main/java/com/zona_acme/presentation/gui/PorteriaInteligenteView.java) | `IdentificacionAccesoService` (`ResultadoIdentificacion`), `CredencialQrService`, `VisitaService` | **Listo e integrable** — Encabezado operativo con foto del guarda, reloj en vivo, lectura rápida (Documento / Carné / QR + enlace a cámara 1:1 voluntaria), ficha fotográfica `124 px` sin `TextArea`, banner semántico real y movimientos recientes con actualización incremental. |
| **2. Buscador Universal (`Ctrl+K`)** | [BuscadorUniversalDialog.java](../src/main/java/com/zona_acme/presentation/gui/BuscadorUniversalDialog.java) | `BusquedaSicaService` (`JdbcBusquedaSicaRepository`, 9 categorías autorizadas) | **Listo e integrable** — Paleta centrada con debounce de 240 ms, cancelación de respuestas tardías, navegación por teclado (`↑`/`↓`/`Enter`/`Esc`), estados claros y filtrado estricto por permisos (nunca accesible desde visitantes). |
| **3. Modo Quiosco Visitantes** | [ModoQuioscoVisitanteView.java](../src/main/java/com/zona_acme/presentation/gui/ModoQuioscoVisitanteView.java) | `ConsultaVisitanteService` | **Listo e integrable** — Terminal de recepción táctil/teclado de alto contraste, aislada de paneles protegidos, con limpieza automática de privacidad a los 60 s y al finalizar. |
| **4. Centro de Alertas** | [CentroAlertasView.java](../src/main/java/com/zona_acme/presentation/gui/CentroAlertasView.java) | `AlertasAccesoService.consultarPermanenciasProlongadas`, `VisitaService`, `IncidenteService`, `PersonaService` | **Listo e integrable** — Umbral configurable (2 h / 4 h / 8 h / 12 h), KPIs reales, filtros por tipo/prioridad/texto y enlace directo al expediente. |
| **5. Gestión de Vehículos** | [GestionVehiculosView.java](../src/main/java/com/zona_acme/presentation/gui/GestionVehiculosView.java) | `VisitaService` (visitas con `vehiculoPlaca`) | **Listo e integrable** — Directorio y ficha vehicular con placa destacada, icono vehicular neutro (sin fotos aleatorias ni campos inventados), retrato de persona vinculada y distinción entre presencia registrada y ubicación física. |
| **6. Calendario de Asistencia Individual** | [CalendarioAsistenciaView.java](../src/main/java/com/zona_acme/presentation/gui/CalendarioAsistenciaView.java) | `ExpedienteDigitalService.consultarPermanencias` | **Integrado en [ExpedienteDigitalView.java](../src/main/java/com/zona_acme/presentation/gui/ExpedienteDigitalView.java)** — Pestaña *Calendario de asistencia* con resumen verificable del periodo y detalle diario (sin clasificar días vacíos como ausencias laborales ni permanencia como horas trabajadas). |
| **7. Relevo de Turnos** | [RelevoTurnosView.java](../src/main/java/com/zona_acme/presentation/gui/RelevoTurnosView.java) | `VisitaService`, `IncidenteService`, `AlertasAccesoService` | **Parcial / Persistencia bloqueada por esquema** — Preparación en vivo con novedades reales e impresión (`PrinterJob`) operativa; el guardado e historial inmutable de relevos permanece deshabilitado hasta autorizar tabla `relevos_turno`. |
| **8. Exportación e Impresión Documental** | [ExportacionDocumentalDialog.java](../src/main/java/com/zona_acme/presentation/gui/ExportacionDocumentalDialog.java) | `ExportacionSicaService.exportarIngresosAbiertos` + JavaFX `PrinterJob` | **Integrado en `ExpedienteDigitalView` (impresión) y listo para CSV auditado** — Hoja documental clara apta para impresión sin contraseñas ni tokens secretos; CSV UTF-8 con auditoría inmutable; PDF nativo declarado pendiente de librería autorizada. |

### Capturas reales verificadas de Operación Inteligente (`1366×768`)

- **Portería Inteligente (Guarda + visita aprobada real):** ![Portería Inteligente](images/24-porteria-inteligente.png)
- **Buscador Universal (`Ctrl+K`):** ![Buscador Universal](images/25-buscador-universal-ctrlk.png)
- **Modo Quiosco para Visitantes:** ![Modo Quiosco](images/26-modo-quiosco-visitante.png)
- **Centro de Alertas de Seguridad (`AlertasAccesoService`):** ![Centro de Alertas](images/27-centro-alertas.png)
- **Gestión Visual de Vehículos (`1.726` registros reales con placa):** ![Gestión de Vehículos](images/28-gestion-vehiculos.png)
- **Calendario de Asistencia Individual:** ![Calendario de Asistencia](images/29-calendario-asistencia.png)
- **Relevo de Turnos de Vigilancia:** ![Relevo de Turnos](images/30-relevo-turnos.png)

### Pruebas y verificaciones finales

- **Maven (`mvn test -o`)**: **105 pruebas ejecutadas, 0 fallos, 0 errores** (`2` pruebas opcionales de `InicioDemoMySqlTest` omitidas por defecto), incluyendo [OperacionInteligenteGuiTest.java](../src/test/java/com/zona_acme/presentation/gui/OperacionInteligenteGuiTest.java).
- **Verificación Git**: `git diff --check` sin errores; sin `commit`, `merge` ni `push`.
- **Integraciones pendientes en archivos compartidos (coordinación con Codex)**: enlazar en `DashboardView.java` / `LoginView.java` los accesos de menú/botón a `PorteriaInteligenteView`, `BuscadorUniversalDialog` (`Ctrl+K`), `ModoQuioscoVisitanteView`, `CentroAlertasView`, `GestionVehiculosView`, `RelevoTurnosView` y `ExportacionDocumentalDialog.mostrarExportacionCsvOcupacion(...)` una vez consolidados los servicios compartidos en `ServiciosSica`.
