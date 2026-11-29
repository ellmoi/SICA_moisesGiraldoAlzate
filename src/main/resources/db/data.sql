-- Carga los catálogos iniciales, las cuentas ficticias y los escenarios de demostración.
USE sica_zona_acme;

START TRANSACTION;

-- Los permisos iniciales solo se asignan al crear los roles de una base nueva.
SET @sica_roles_iniciales = NOT EXISTS (
    SELECT 1 FROM roles WHERE nombre_rol IN (
        'Superusuario', 'Supervisor de Seguridad', 'Guarda de Seguridad', 'Funcionario de Empresa'
    )
);

INSERT INTO roles (nombre_rol)
VALUES
    ('Superusuario'),
    ('Supervisor de Seguridad'),
    ('Guarda de Seguridad'),
    ('Funcionario de Empresa')
ON DUPLICATE KEY UPDATE nombre_rol = VALUES(nombre_rol);

INSERT INTO permisos (nombre_permiso, descripcion)
VALUES
    ('crear_usuario', 'Crear usuarios del sistema'),
    ('actualizar_usuario', 'Actualizar usuarios del sistema'),
    ('eliminar_usuario', 'Eliminar usuarios del sistema'),
    ('consultar_usuario', 'Consultar usuarios del sistema'),
    ('consultar_empresa', 'Consultar empresas registradas'),
    ('crear_empresa', 'Crear empresas'),
    ('actualizar_empresa', 'Actualizar empresas'),
    ('eliminar_empresa', 'Eliminar empresas'),
    ('consultar_persona', 'Consultar personas y su estado de acceso'),
    ('crear_persona', 'Registrar personas'),
    ('actualizar_persona', 'Actualizar personas'),
    ('eliminar_persona', 'Eliminar personas'),
    ('cambiar_estado_acceso', 'Cambiar el estado de acceso de una persona'),
    ('bloquear_persona', 'Prohibir el ingreso de una persona'),
    ('consultar_visita', 'Consultar visitas'),
    ('registrar_visita', 'Registrar visitas'),
    ('aprobar_visita', 'Aprobar solicitudes de visita'),
    ('rechazar_visita', 'Rechazar solicitudes de visita'),
    ('check_in', 'Registrar el ingreso de una persona'),
    ('check_out', 'Registrar la salida de una persona'),
    ('consultar_incidente', 'Consultar incidentes'),
    ('registrar_incidente', 'Registrar incidentes de seguridad'),
    ('generar_reporte', 'Generar reportes operativos'),
    ('generar_reporte_auditoria', 'Consultar y generar reportes de auditoria')
ON DUPLICATE KEY UPDATE nombre_permiso = permisos.nombre_permiso;

-- Vincula los permisos iniciales con los roles según la configuración de arranque.
INSERT INTO rol_permisos (rol_id, permiso_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permisos p
WHERE @sica_roles_iniciales = 1 AND (
       r.nombre_rol = 'Superusuario'
   OR (
       r.nombre_rol = 'Supervisor de Seguridad'
       AND p.nombre_permiso IN (
           'consultar_empresa',
           'consultar_persona',
           'consultar_visita',
           'consultar_incidente',
           'bloquear_persona',
           'cambiar_estado_acceso',
           'registrar_incidente',
           'generar_reporte',
           'generar_reporte_auditoria'
       )
   )
   OR (
       r.nombre_rol = 'Guarda de Seguridad'
       AND p.nombre_permiso IN (
           'consultar_persona',
           'crear_persona',
           'consultar_visita',
           'registrar_visita',
           'check_in',
           'check_out',
           'registrar_incidente'
       )
   )
   OR (
       r.nombre_rol = 'Funcionario de Empresa'
       AND p.nombre_permiso IN (
           'consultar_empresa',
           'consultar_persona',
           'consultar_visita',
           'crear_persona',
           'actualizar_persona',
           'registrar_visita',
           'aprobar_visita',
           'rechazar_visita'
       )
   )
   )
ON DUPLICATE KEY UPDATE rol_id = VALUES(rol_id);

-- Los estados de acceso pertenecen a la persona. Los estados de visita describen cada solicitud.
INSERT INTO persona_estados_acceso (nombre_estado)
VALUES
    ('Activo'),
    ('Con Prohibicion de Ingreso')
ON DUPLICATE KEY UPDATE nombre_estado = VALUES(nombre_estado);

INSERT INTO visita_estados (nombre_estado)
VALUES
    ('Aprobado'),
    ('Rechazado'),
    ('Expirado'),
    ('Dentro'),
    ('Fuera'),
    ('Pendiente de Aprobacion'),
    ('Pendiente de Aprobacion por Olvido'),
    ('Cerrada por Sistema (Salida Olvidada)')
ON DUPLICATE KEY UPDATE nombre_estado = VALUES(nombre_estado);

INSERT INTO usuarios (nombre, email, password_hash, rol_id, esta_activo)
SELECT 'Administracion SICA', 'admin@sica.local',
       '$2a$12$yDwB4KjxXrDW/Udj9IswwOWRw9sj.2feGWKHO9gTzZ2tw/nLUv7J2',
       r.id, TRUE
FROM roles r
WHERE r.nombre_rol = 'Superusuario'
ON DUPLICATE KEY UPDATE email = usuarios.email;

INSERT INTO usuarios (nombre, email, password_hash, rol_id, esta_activo)
SELECT 'Sofia Martinez', 'supervisor@sica.local',
       '$2a$12$yDwB4KjxXrDW/Udj9IswwOWRw9sj.2feGWKHO9gTzZ2tw/nLUv7J2',
       r.id, TRUE
FROM roles r
WHERE r.nombre_rol = 'Supervisor de Seguridad'
ON DUPLICATE KEY UPDATE email = usuarios.email;

INSERT INTO usuarios (nombre, email, password_hash, rol_id, esta_activo)
SELECT 'Carlos Gomez', 'guarda@sica.local',
       '$2a$12$yDwB4KjxXrDW/Udj9IswwOWRw9sj.2feGWKHO9gTzZ2tw/nLUv7J2',
       r.id, TRUE
FROM roles r
WHERE r.nombre_rol = 'Guarda de Seguridad'
ON DUPLICATE KEY UPDATE email = usuarios.email;

INSERT INTO usuarios (nombre, email, password_hash, rol_id, esta_activo)
SELECT 'Laura Torres', 'funcionario@sica.local',
       '$2a$12$yDwB4KjxXrDW/Udj9IswwOWRw9sj.2feGWKHO9gTzZ2tw/nLUv7J2',
       r.id, TRUE
FROM roles r
WHERE r.nombre_rol = 'Funcionario de Empresa'
ON DUPLICATE KEY UPDATE email = usuarios.email;

INSERT INTO empresas (nombre, contacto_principal)
SELECT 'Acme Innovacion', 'Laura Torres'
WHERE NOT EXISTS (
    SELECT 1 FROM empresas WHERE nombre = 'Acme Innovacion'
);

INSERT INTO personas (
    nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id, url_foto
)
SELECT 'Ana Perez', 'ACM-TRAB-001', e.id, 'Trabajador', pea.id, NULL
FROM empresas e
CROSS JOIN persona_estados_acceso pea
WHERE e.nombre = 'Acme Innovacion'
  AND pea.nombre_estado = 'Activo'
ON DUPLICATE KEY UPDATE documento_identidad = personas.documento_identidad;

INSERT INTO personas (
    nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id, url_foto
)
SELECT 'Beatriz Ruiz', 'ACM-TRAB-002', e.id, 'Trabajador', pea.id, NULL
FROM empresas e
CROSS JOIN persona_estados_acceso pea
WHERE e.nombre = 'Acme Innovacion'
  AND pea.nombre_estado = 'Activo'
ON DUPLICATE KEY UPDATE documento_identidad = personas.documento_identidad;

INSERT INTO personas (
    nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id, url_foto
)
SELECT 'Diego Rojas', 'ACM-VIS-001', e.id, 'Invitado', pea.id, NULL
FROM empresas e
CROSS JOIN persona_estados_acceso pea
WHERE e.nombre = 'Acme Innovacion'
  AND pea.nombre_estado = 'Activo'
ON DUPLICATE KEY UPDATE documento_identidad = personas.documento_identidad;

INSERT INTO personas (
    nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id, url_foto
)
SELECT 'Elena Castro', 'ACM-VIS-002', e.id, 'Invitado', pea.id, NULL
FROM empresas e
CROSS JOIN persona_estados_acceso pea
WHERE e.nombre = 'Acme Innovacion'
  AND pea.nombre_estado = 'Activo'
ON DUPLICATE KEY UPDATE documento_identidad = personas.documento_identidad;

INSERT INTO visitas (
    persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
    estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por
)
SELECT p.id, TIMESTAMP(CURRENT_DATE, '08:00:00'),
       TIMESTAMP(CURRENT_DATE, '08:00:00'), NULL,
       ve.id, NULL, anfitrion.id, NULL
FROM personas p
CROSS JOIN visita_estados ve
CROSS JOIN usuarios anfitrion
WHERE p.documento_identidad = 'ACM-TRAB-001'
  AND ve.nombre_estado = 'Dentro'
  AND anfitrion.email = 'funcionario@sica.local'
  AND NOT EXISTS (
      SELECT 1
      FROM visitas v
      WHERE v.persona_id = p.id
  );

INSERT INTO visitas (
    persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
    estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por
)
SELECT p.id, TIMESTAMP(DATE_ADD(CURRENT_DATE, INTERVAL 1 DAY), '09:00:00'),
       NULL, NULL, ve.id, NULL, anfitrion.id, anfitrion.id
FROM personas p
CROSS JOIN visita_estados ve
CROSS JOIN usuarios anfitrion
WHERE p.documento_identidad = 'ACM-VIS-002'
  AND ve.nombre_estado = 'Aprobado'
  AND anfitrion.email = 'funcionario@sica.local'
  AND NOT EXISTS (
      SELECT 1
      FROM visitas v
      WHERE v.persona_id = p.id
  );

INSERT INTO visitas (
    persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
    estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por
)
SELECT p.id, TIMESTAMP(CURRENT_DATE, '10:00:00'),
       NULL, NULL, ve.id, NULL, anfitrion.id, NULL
FROM personas p
CROSS JOIN visita_estados ve
CROSS JOIN usuarios anfitrion
WHERE p.documento_identidad = 'ACM-VIS-001'
  AND ve.nombre_estado = 'Pendiente de Aprobacion'
  AND anfitrion.email = 'funcionario@sica.local'
  AND NOT EXISTS (
      SELECT 1
      FROM visitas v
      WHERE v.persona_id = p.id
  );

INSERT INTO visitas (
    persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
    estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por
)
SELECT p.id, TIMESTAMP(CURRENT_DATE, '10:15:00'),
       NULL, NULL, ve.id, NULL, anfitrion.id, NULL
FROM personas p
CROSS JOIN visita_estados ve
CROSS JOIN usuarios anfitrion
WHERE p.documento_identidad = 'ACM-TRAB-002'
  AND ve.nombre_estado = 'Pendiente de Aprobacion por Olvido'
  AND anfitrion.email = 'funcionario@sica.local'
  AND NOT EXISTS (
      SELECT 1
      FROM visitas v
      WHERE v.persona_id = p.id
  );

INSERT INTO incidentes (visita_id, reportado_por_id, fecha, descripcion)
SELECT v.id, reportante.id, CURRENT_TIMESTAMP,
       'Incidente de demostracion: reporte inicial de prueba.'
FROM visitas v
JOIN personas p ON p.id = v.persona_id
JOIN visita_estados ve ON ve.id = v.estado_visita_id
JOIN usuarios reportante ON reportante.email = 'supervisor@sica.local'
WHERE p.documento_identidad = 'ACM-TRAB-001'
  AND ve.nombre_estado = 'Dentro'
  AND NOT EXISTS (
      SELECT 1
      FROM incidentes i
      WHERE i.visita_id = v.id
        AND i.descripcion = 'Incidente de demostracion: reporte inicial de prueba.'
  );

-- Historial ficticio para demostracion

INSERT INTO empresas (nombre, contacto_principal)
SELECT demo.nombre, demo.contacto
FROM (
    SELECT 'Acme Logistica' AS nombre, 'Camila Mendez' AS contacto
    UNION ALL SELECT 'Acme Servicios', 'Jorge Medina'
) demo
WHERE NOT EXISTS (SELECT 1 FROM empresas e WHERE e.nombre = demo.nombre);

INSERT INTO personas (nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id)
SELECT demo.nombre, demo.documento, MIN(e.id), 'Invitado', acceso.id
FROM (
    SELECT 'Camila Mendez' AS nombre, 'ACM-HIST-001' AS documento,
           'Acme Logistica' AS empresa, 'Activo' AS acceso
    UNION ALL SELECT 'Jorge Medina', 'ACM-HIST-002', 'Acme Servicios', 'Activo'
    UNION ALL SELECT 'Sara Pineda', 'ACM-HIST-003', 'Acme Logistica', 'Activo'
    UNION ALL SELECT 'Andres Salas', 'ACM-HIST-004', 'Acme Servicios', 'Con Prohibicion de Ingreso'
) demo
JOIN empresas e ON e.nombre = demo.empresa
JOIN persona_estados_acceso acceso ON acceso.nombre_estado = demo.acceso
WHERE NOT EXISTS (
    SELECT 1 FROM personas p WHERE p.documento_identidad = demo.documento
)
GROUP BY demo.nombre, demo.documento, acceso.id;

INSERT INTO visitas (persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
                     estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por)
SELECT p.id, demo.programada, demo.entrada, demo.salida, estado.id, demo.placa, anfitrion.id,
       CASE WHEN demo.estado = 'Rechazado' THEN NULL ELSE anfitrion.id END
FROM (
    SELECT 'ACM-HIST-001' AS documento,
           TIMESTAMP(CURRENT_DATE - INTERVAL 1 DAY, '14:00:00') AS programada,
           TIMESTAMP(CURRENT_DATE - INTERVAL 1 DAY, '13:58:00') AS entrada,
           TIMESTAMP(CURRENT_DATE - INTERVAL 1 DAY, '15:22:00') AS salida,
           'Fuera' AS estado, 'DEMO101' AS placa
    UNION ALL SELECT 'ACM-HIST-002', TIMESTAMP(CURRENT_DATE - INTERVAL 2 DAY, '09:00:00'),
           TIMESTAMP(CURRENT_DATE - INTERVAL 2 DAY, '09:04:00'),
           TIMESTAMP(CURRENT_DATE - INTERVAL 2 DAY, '10:31:00'), 'Fuera', NULL
    UNION ALL SELECT 'ACM-HIST-003', TIMESTAMP(CURRENT_DATE - INTERVAL 1 DAY, '10:00:00'),
           NULL, NULL, 'Rechazado', NULL
) demo
JOIN personas p ON p.documento_identidad = demo.documento
JOIN visita_estados estado ON estado.nombre_estado = demo.estado
JOIN usuarios anfitrion ON anfitrion.email = 'funcionario@sica.local'
WHERE NOT EXISTS (SELECT 1 FROM visitas v WHERE v.persona_id = p.id);

INSERT INTO incidentes (visita_id, reportado_por_id, fecha, descripcion)
SELECT v.id, guarda.id, v.fecha_entrada + INTERVAL 15 MINUTE,
       '[Demo] Se detectó una placa distinta a la registrada. El guarda verificó el vehículo con el anfitrión.'
FROM visitas v
JOIN personas p ON p.id = v.persona_id AND p.documento_identidad = 'ACM-HIST-001'
JOIN usuarios guarda ON guarda.email = 'guarda@sica.local'
WHERE v.fecha_entrada IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM incidentes i WHERE i.visita_id = v.id AND i.descripcion LIKE '[Demo]%'
  );

-- Simula eventos asociados a las visitas e incidentes de demostración para probar los reportes.
INSERT INTO bitacora_auditoria (usuario_id, fecha_hora, accion_realizada, tabla_afectada,
                                registro_id_afectado, detalles)
SELECT u.id, eventos.fecha, eventos.accion, eventos.tabla, eventos.registro, eventos.detalle
FROM (
    SELECT v.fecha_entrada AS fecha, 'REGISTRO_ENTRADA_VISITA' AS accion, 'visitas' AS tabla,
           v.id AS registro, 'guarda@sica.local' AS correo, '[Demo] Ingreso registrado en portería.' AS detalle
    FROM visitas v JOIN personas p ON p.id = v.persona_id
    WHERE p.documento_identidad IN ('ACM-HIST-001', 'ACM-HIST-002') AND v.fecha_entrada IS NOT NULL
    UNION ALL
    SELECT v.fecha_salida, 'REGISTRO_SALIDA_VISITA', 'visitas', v.id,
           'guarda@sica.local', '[Demo] Salida registrada en portería.'
    FROM visitas v JOIN personas p ON p.id = v.persona_id
    WHERE p.documento_identidad IN ('ACM-HIST-001', 'ACM-HIST-002') AND v.fecha_salida IS NOT NULL
    UNION ALL
    SELECT v.fecha_visita_programada - INTERVAL 30 MINUTE, 'RECHAZO_VISITA', 'visitas', v.id,
           'funcionario@sica.local', '[Demo] El anfitrión rechazó la solicitud de visita.'
    FROM visitas v JOIN personas p ON p.id = v.persona_id
    JOIN visita_estados e ON e.id = v.estado_visita_id
    WHERE p.documento_identidad = 'ACM-HIST-003' AND e.nombre_estado = 'Rechazado'
    UNION ALL
    SELECT i.fecha, 'REGISTRO_INCIDENTE', 'incidentes', i.id,
           'guarda@sica.local', '[Demo] Incidente de vehículo registrado en la visita.'
    FROM incidentes i JOIN visitas v ON v.id = i.visita_id JOIN personas p ON p.id = v.persona_id
    WHERE p.documento_identidad = 'ACM-HIST-001' AND i.descripcion LIKE '[Demo]%'
) eventos
JOIN usuarios u ON u.email = eventos.correo
WHERE NOT EXISTS (
    SELECT 1 FROM bitacora_auditoria b
    WHERE b.tabla_afectada = eventos.tabla AND b.registro_id_afectado = eventos.registro
      AND b.accion_realizada = eventos.accion AND b.detalles = eventos.detalle
);

COMMIT;
