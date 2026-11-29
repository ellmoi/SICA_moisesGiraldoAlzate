# Mejoras Visuales Premium, Expedientes, Portal Visitante y Simulación de 6 Meses

> Documento independiente para coordinación con Codex (sin modificar `README.md`, `pom.xml`, `schema.sql`, `LoginView.java`, `DashboardView.java` ni los servicios/repositorios centrales).

---

## 1. Resumen de mejoras visuales y paleta institucional

Se actualizó [sica.css](../src/main/resources/styles/sica.css) de forma aditiva manteniendo compatibilidad con tema claro, tema oscuro, densidad cómoda/compacta y tamaño de texto normal/grande:

- **Paleta institucional ejecutiva**: azul marino `#142B49` / `#0F2038`, acento primario `#2563EB`, fondo neutro `#F1F5F9`, superficies blancas `#FFFFFF`, texto principal `#0F172A`, secundario `#64748B`, bordes `#DCE3ED`, y estados semánticos `#15803D` (éxito), `#DC2626` (alerta), `#D97706` (advertencia) y `#7C3AED` (acento).
- **Nuevas clases reutilizables**: `.expediente-header`, `.timeline-item`, `.timeline-dot-*`, `.evidence-card`, `.pass-card`, `.pass-card-header`, `.visitor-portal-root` y `.demo-mode-pill`, con soporte completo para `.sica-ui.theme-dark`.
- **Accesibilidad**: ningún estado depende únicamente del color; todos combinan icono, etiqueta textual e insignia semántica.

---

## 2. Fotografías sintéticas locales y política de seguridad

Se generaron **24 avatares corporativos ilustrados sintéticos** (`160x160` PNG) en [src/main/resources/avatars/](../src/main/resources/avatars/) (`avatar-01.png` a `avatar-24.png`), sin rostros de personas reales, sin descargas de internet y sin biometría simulada.

- **Componente**: [AvataresSica.java](../src/main/java/com/zona_acme/presentation/gui/AvataresSica.java)
- **Seguridad**: valida estrictamente `^classpath:/avatars/avatar-(0[1-9]|1[0-9]|2[0-4])\.png$` mediante lista blanca antes de cargar recursos locales empaquetados (nunca abre URLs externas ni rutas arbitrarias del sistema de archivos almacenadas en `personas.url_foto`).
- **Rendimiento y respaldo**: caché acotada en memoria (`ConcurrentHashMap`) y respaldo automático con iniciales legibles cuando la persona no tiene referencia válida.

---

## 3. Componentes visuales modulares y guía de integración para Codex

Todos los componentes nuevos residen en `com.zona_acme.presentation.gui` y consumen directamente los contratos creados por Codex sin duplicar lógica de negocio ni permisos:

| Componente | Archivo | Contrato que consume | Punto de integración sugerido para Codex |
| :--- | :--- | :--- | :--- |
| **Avatares locales seguros** | [AvataresSica.java](../src/main/java/com/zona_acme/presentation/gui/AvataresSica.java) | `Persona` | `AvataresSica.crearAvatar(persona, 56)` y `AvataresSica.crearMiniaturaTabla(persona)` en tablas de personas/visitas y tarjetas del Centro de Identificación. |
| **Expediente Digital** | [ExpedienteDigitalView.java](../src/main/java/com/zona_acme/presentation/gui/ExpedienteDigitalView.java) | `ExpedienteDigitalService` (`consultarPersona`, `consultarVisita`, `consultarHistorial`, `FiltroHistorial`) y `CredencialQrService` | Botón o doble clic *"Ver expediente"* en tabla de Personas / Centro de Identificación llamando a `ExpedienteDigitalView.construirExpediente(...)` (muestra únicamente las secciones presentes en los `Optional` autorizados). |
| **Plantillas de Carné y Pase** | [PlantillasCredencialesView.java](../src/main/java/com/zona_acme/presentation/gui/PlantillasCredencialesView.java) | `IdentificacionAccesoService.generarCodigoCarne`, `CredencialQrService`, `GeneradorQrSica`, `PrinterJob` | `crearTarjetaCarne(persona)`, `mostrarVistaImpresionCarne(owner, persona, config)` y `crearPlantillaPaseVisita(visita, qrService)` (el QR solo se emite cuando la visita está en estado `Aprobado`). |
| **Portal de Visitantes** | [PortalVisitanteView.java](../src/main/java/com/zona_acme/presentation/gui/PortalVisitanteView.java) | `ConsultaVisitanteService` (`consultar(documento, qr)` + 12 estados de `Resultado` + error de conexión) | En `LoginView` al seleccionar `EspacioTrabajo.VISITANTES`, mostrar `new PortalVisitanteView(consultaVisitanteService, this::volverASeleccion).nodo()` reutilizando una única instancia por proceso de `ConsultaVisitanteService` para conservar el límite de 8 consultas/minuto. Ejecuta la consulta fuera del hilo JavaFX, muestra únicamente `resultado.mensaje()` y limpia los campos al regresar. |
| **Acceso Rápido Demo (opt-in)** | [AccesoRapidoDemo.java](../src/main/java/com/zona_acme/presentation/gui/AccesoRapidoDemo.java) | `CredencialesDemostracion` (`SICA_MODO_DEMO=true` + `SICA_DEMO_PASSWORD`) | En `LoginView`: mostrar `AccesoRapidoDemo.crearBadgeModoDemo()` solo si `AccesoRapidoDemo.modoDemoActivo(cred)` es `true`; al elegir espacio protegido llamar a `AccesoRapidoDemo.aplicarPrecarga(espacio, cred, campoCorreo, campoContrasena)` (el usuario sigue pulsando **Ingresar** y validando con BCrypt + auditoría); llamar a `AccesoRapidoDemo.limpiarCampos(...)` al cambiar espacio o cerrar sesión. |
| **Analítica 6 Meses** | [PanelEstadisticasSica.java](../src/main/java/com/zona_acme/presentation/gui/PanelEstadisticasSica.java) | `List<Visita>` persistidas en MySQL | `PanelEstadisticasSica.crearFilaAnaliticaCompleta(visitas)` en los paneles de Administración, Supervisión y Reportes. |

---

## 4. Simulación empresarial de 6 meses (`simulacion-6-meses.sql`)

El script [src/main/resources/db/simulacion-6-meses.sql](../src/main/resources/db/simulacion-6-meses.sql) fue generado de manera reproducible (semilla fija `20261130L`), es **100 % aditivo e idempotente**, no contiene `DROP`, `TRUNCATE`, `DELETE` ni tablas temporales (`CREATE TEMPORARY TABLE`), y es totalmente compatible con los privilegios granulares del usuario `sica_app`.

### Cómo cargarlo en un entorno de demostración

1. Asegurar que la base demo `sica_zona_acme` ya tiene aplicados `schema.sql` y `data.sql`.
2. Ejecutar únicamente en entorno de demostración:
   ```bash
   mysql -u sica_app -p sica_zona_acme < src/main/resources/db/simulacion-6-meses.sql
   ```
   *(También puede ejecutarse mediante JDBC sentencia por sentencia usando `DatabaseConnection` sin exponer credenciales).*

### Conteos reales verificados en MySQL local (`sica_zona_acme`)

| Indicador | Valor verificado | Observación |
| :--- | ---: | :--- |
| Empresas totales | **48** | 12 base + 36 ficticias multisectoriales |
| Usuarios totales / activos | **76 / 12** | 4 roles cubiertos; 64 cuentas sintéticas (`@sim6m.sica.local`) |
| Personas totales | **1.216** | 711 Trabajadores · 505 Invitados · 20 con prohibición de ingreso |
| Personas con avatar local seguro | **1.216** | 100 % usando `classpath:/avatars/avatar-01.png`..`24.png` |
| Visitas totales (180 días + hoy) | **8.637** | 90 visitas activas/programadas en la fecha actual |
| Incidentes registrados | **67** | Enriquecidos con etiqueta `[Sim-6M]` sobre visitas válidas |
| Eventos en `bitacora_auditoria` | **1.290** | Coherentes con cierres automáticos, entradas, salidas e incidentes |

**Distribución real de visitas por estado:**
- `Fuera`: **7.227** | `Rechazado`: **670** | `Expirado`: **335** | `Cerrada por Sistema (Salida Olvidada)`: **330**
- `Dentro`: **35** | `Aprobado`: **20** | `Pendiente de Aprobacion`: **12** | `Pendiente de Aprobacion por Olvido`: **8**

**Distribución mensual verificada:**
- `2026-06`: **1.362** | `2026-07`: **1.510** | `2026-08`: **1.376** | `2026-09`: **1.427** | `2026-10`: **1.477** | `2026-11`: **1.470** | `2026-12` (programadas): **15**

**Integridad y rendimiento verificados con 8.637 visitas:**
- Salidas anteriores a entrada: **0** · Entradas futuras: **0** · Documentos duplicados: **0** · Correos duplicados: **0** · Visitas `Dentro` sin `fecha_entrada`: **0**.
- Listado completo de visitas con `JOIN` (8.637 filas): **47–96 ms**.
- Búsqueda exacta por documento (`ACM-6M-T001`): **1 ms**.
- Historial de una persona: **1–2 ms**.
- Ocupación actual (`Dentro`): **1 ms**.

### Documentos y cuentas útiles para demostración

- **Cuentas semilla por rol** (contraseña ficticia configurada localmente fuera del repositorio): `admin@sica.local`, `supervisor@sica.local`, `guarda@sica.local`, `funcionario@sica.local`.
- **Trabajadores con historial y carné**: `ACM-6M-T001`, `ACM-6M-T101` (actualmente dentro), `ACM-6M-T201` (pendiente por olvido).
- **Invitados con expediente, incidentes y pases QR**: `ACM-6M-I032` (historial + incidente), `ACM-6M-I061`..`ACM-6M-I072` (visitas aprobadas/programadas para emitir QR y probar el Portal de Visitantes), `ACM-6M-I101` (pendiente de aprobación), `ACM-6M-I121` (rechazada).
- **Sesiones simultáneas**: lanzar dos terminales con `mvn javafx:run` compartiendo la base demo local y `SICA_QR_SECRET`.

---

## 5. Verificación visual y capturas reales

Todas las capturas fueron generadas ejecutando los componentes JavaFX reales contra la base MySQL local poblada con las 8.637 visitas e inspeccionadas visualmente:

### Expediente Digital (`ExpedienteDigitalView`)
![Expediente Digital](images/10-expediente-digital.png)

### Plantillas de Carné Empresarial y Pase de Visita con QR firmado (`PlantillasCredencialesView`)
![Plantillas de Credenciales](images/11-plantillas-credenciales.png)

### Portal de Consulta para Visitantes verificado en vivo (`PortalVisitanteView`)
![Portal de Visitantes](images/12-portal-visitante.png)

### Analítica Operativa de 6 Meses sobre datos reales de MySQL (`PanelEstadisticasSica`)
![Analítica 6 Meses](images/13-estadisticas-6-meses.png)

---

## 6. Pruebas ejecutadas y limitaciones

- **Pruebas automatizadas (`mvn test -o`)**: **94 pruebas ejecutadas, 0 fallos, 0 errores, 0 omitidas**, incluyendo las nuevas suites [AvataresSicaTest.java](../src/test/java/com/zona_acme/presentation/gui/AvataresSicaTest.java) y [AccesoRapidoDemoTest.java](../src/test/java/com/zona_acme/presentation/gui/AccesoRapidoDemoTest.java).
- **Conflictos evitados**: no se modificó ninguno de los archivos compartidos en curso por Codex (`LoginView.java`, `DashboardView.java`, `SicaApplication.java`, `ServiciosSica.java`, `README.md`, `pom.xml`, `schema.sql`, repositorios ni servicios).
- **Limitaciones declaradas**:
  - Las fotografías cargadas son **avatares ilustrados sintéticos locales**, no fotografías biométricas reales ni capturas de cámara persistidas.
  - La integración final de botones/enlaces dentro de `LoginView.java` y `DashboardView.java` corresponde a Codex siguiendo los contratos descritos en la Sección 3.
  - No se realizó `git commit`, `git merge` ni `git push` sin autorización explícita.
