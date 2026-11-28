-- Carga manual y aditiva para la base local de demostración después de data.sql.
-- ACM-SIM identifica las personas y [Sim-8S] los incidentes y eventos ficticios.
USE sica_zona_acme;
START TRANSACTION;

INSERT INTO empresas (nombre, contacto_principal)
WITH RECURSIVE serie(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM serie WHERE n < 9)
SELECT CONCAT('Acme Simulación · Sede ', LPAD(n, 2, '0')), CONCAT('Contacto de demostración ', n)
FROM serie
WHERE NOT EXISTS (
    SELECT 1 FROM empresas e WHERE e.nombre = CONCAT('Acme Simulación · Sede ', LPAD(n, 2, '0'))
);

INSERT INTO usuarios (nombre, email, password_hash, rol_id, esta_activo)
WITH RECURSIVE serie(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM serie WHERE n < 8)
SELECT CONCAT('Equipo de demostración ', LPAD(n, 2, '0')),
       CONCAT('sim-equipo-', LPAD(n, 2, '0'), '@sica.local'),
       '$2a$12$yDwB4KjxXrDW/Udj9IswwOWRw9sj.2feGWKHO9gTzZ2tw/nLUv7J2', r.id, FALSE
FROM serie
JOIN roles r ON r.nombre_rol = ELT(MOD(n - 1, 4) + 1,
    'Superusuario', 'Supervisor de Seguridad', 'Guarda de Seguridad', 'Funcionario de Empresa')
WHERE NOT EXISTS (
    SELECT 1 FROM usuarios u WHERE u.email = CONCAT('sim-equipo-', LPAD(n, 2, '0'), '@sica.local')
);

INSERT INTO personas (nombre, documento_identidad, empresa_id, tipo_persona, estado_acceso_id)
WITH RECURSIVE serie(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM serie WHERE n < 108)
SELECT CONCAT(ELT(MOD(n - 1, 12) + 1, 'Valeria', 'Mateo', 'Nora', 'Samuel', 'Lina', 'Hugo',
       'Lucía', 'Iván', 'Paula', 'Camilo', 'Julia', 'Daniel'),
       ' ', ELT(MOD(FLOOR((n - 1) / 12), 9) + 1, 'Ladera', 'Meridiano', 'Prado', 'Riveral',
       'Castañal', 'Cedral', 'Altavista', 'Solmar', 'Llanoverde')),
       CONCAT('ACM-SIM-', LPAD(n, 3, '0')),
       (SELECT MIN(e.id) FROM empresas e
        WHERE e.nombre = CONCAT('Acme Simulación · Sede ', LPAD(MOD(n - 1, 9) + 1, 2, '0'))),
       CASE WHEN n BETWEEN 98 AND 100 OR (n <= 76 AND MOD(n, 3) = 0)
            OR n = 108 THEN 'Trabajador' ELSE 'Invitado' END, acceso.id
FROM serie
JOIN persona_estados_acceso acceso
  ON acceso.nombre_estado = IF(n = 108, 'Con Prohibicion de Ingreso', 'Activo')
WHERE NOT EXISTS (
    SELECT 1 FROM personas p WHERE p.documento_identidad = CONCAT('ACM-SIM-', LPAD(n, 3, '0'))
);

INSERT INTO visitas (persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
                     estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por)
WITH RECURSIVE serie(n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM serie WHERE n < 100),
escenarios AS (
    SELECT n,
           CASE
               WHEN n <= 6 THEN CURRENT_TIMESTAMP - INTERVAL (180 + n * 10) MINUTE
               WHEN n <= 64 THEN TIMESTAMP(CURRENT_DATE - INTERVAL (MOD(n - 1, 56) + 1) DAY, '08:00:00')
                    + INTERVAL (MOD(n * 23, 420)) MINUTE
               WHEN n <= 76 THEN CURRENT_TIMESTAMP - INTERVAL ((n - 64) * 7) MINUTE
               WHEN n <= 85 THEN TIMESTAMP(CURRENT_DATE - INTERVAL (n - 76) DAY, '10:00:00')
               WHEN n <= 92 THEN TIMESTAMP(CURRENT_DATE + INTERVAL (n - 85) DAY, '09:30:00')
               WHEN n <= 97 THEN CURRENT_TIMESTAMP - INTERVAL ((n - 92) * 5) MINUTE
               ELSE GREATEST(TIMESTAMP(CURRENT_DATE), CURRENT_TIMESTAMP - INTERVAL ((n - 97) * 3) MINUTE)
           END AS programada,
           CASE
               WHEN n <= 64 THEN 'Fuera'
               WHEN n <= 76 THEN 'Dentro'
               WHEN n <= 85 THEN 'Rechazado'
               WHEN n <= 92 THEN 'Aprobado'
               WHEN n <= 97 THEN 'Pendiente de Aprobacion'
               ELSE 'Pendiente de Aprobacion por Olvido'
           END AS estado
    FROM serie
)
SELECT p.id, sim.programada,
       IF(sim.n <= 76, sim.programada, NULL),
       IF(sim.n <= 64, sim.programada + INTERVAL (35 + MOD(sim.n * 19, 160)) MINUTE, NULL),
       estado.id, IF(MOD(sim.n, 5) = 0, CONCAT('SIM', LPAD(sim.n, 3, '0')), NULL),
       anfitrion.id, IF(sim.n <= 76 OR sim.n BETWEEN 86 AND 92, anfitrion.id, NULL)
FROM escenarios sim
JOIN personas p ON p.documento_identidad = CONCAT('ACM-SIM-', LPAD(sim.n, 3, '0'))
JOIN visita_estados estado ON estado.nombre_estado = sim.estado
JOIN usuarios anfitrion ON anfitrion.email = 'funcionario@sica.local' AND anfitrion.esta_activo
WHERE NOT EXISTS (SELECT 1 FROM visitas v WHERE v.persona_id = p.id);

INSERT INTO incidentes (visita_id, reportado_por_id, fecha, descripcion)
SELECT v.id, reportante.id, v.fecha_entrada + INTERVAL 10 MINUTE,
       CONCAT('[Sim-8S] ', ELT(MOD(sim.n - 1, 4) + 1,
           'Se verificó una discrepancia entre la placa registrada y la presentada.',
           'Se coordinó con el anfitrión la llegada a un punto de recepción distinto.',
           'Se informó que el visitante ingresó por un acceso diferente al asignado.',
           'Se verificó con portería la entrega del carné temporal al finalizar la visita.'))
FROM (
    SELECT id, CAST(SUBSTRING(documento_identidad, 9) AS UNSIGNED) AS n
    FROM personas WHERE documento_identidad REGEXP '^ACM-SIM-[0-9]{3}$'
) sim
JOIN visitas v ON v.id = (SELECT MIN(primera.id) FROM visitas primera WHERE primera.persona_id = sim.id)
JOIN usuarios reportante ON reportante.email = IF(MOD(sim.n, 2) = 0, 'guarda@sica.local', 'supervisor@sica.local')
WHERE sim.n BETWEEN 1 AND 64 AND MOD(sim.n, 5) = 1
  AND v.fecha_entrada IS NOT NULL AND v.fecha_salida >= v.fecha_entrada + INTERVAL 10 MINUTE
  AND NOT EXISTS (SELECT 1 FROM incidentes i WHERE i.visita_id = v.id AND i.descripcion LIKE '[Sim-8S]%');

INSERT INTO bitacora_auditoria (usuario_id, fecha_hora, accion_realizada, tabla_afectada,
                               registro_id_afectado, detalles)
WITH simuladas AS (
    SELECT v.*, p.tipo_persona, CAST(SUBSTRING(p.documento_identidad, 9) AS UNSIGNED) AS n
    FROM visitas v JOIN personas p ON p.id = v.persona_id
    WHERE p.documento_identidad REGEXP '^ACM-SIM-[0-9]{3}$'
      AND v.id = (SELECT MIN(primera.id) FROM visitas primera WHERE primera.persona_id = p.id)
),
eventos AS (
    SELECT v.funcionario_anfitrion_id AS usuario, LEAST(v.fecha_visita_programada - INTERVAL 30 MINUTE,
           CURRENT_TIMESTAMP) AS fecha, 'PRE_REGISTRO_VISITA' AS accion,
           'visitas' AS tabla, v.id AS registro, '[Sim-8S] Prerregistro de invitado.' AS detalle
    FROM simuladas v
    WHERE v.tipo_persona = 'Invitado' AND (v.n <= 76 OR v.n BETWEEN 86 AND 92)
    UNION ALL
    SELECT guarda.id, IF(v.n <= 85, v.fecha_visita_programada - INTERVAL 20 MINUTE, v.fecha_visita_programada),
           'SOLICITUD_VISITA_NO_ANUNCIADA', 'visitas', v.id, '[Sim-8S] Solicitud recibida en portería.'
    FROM simuladas v JOIN usuarios guarda ON guarda.email = 'guarda@sica.local'
    WHERE v.n BETWEEN 77 AND 85 OR v.n BETWEEN 93 AND 97
    UNION ALL
    SELECT guarda.id, v.fecha_visita_programada,
           'SOLICITUD_PASE_TEMPORAL', 'visitas', v.id, '[Sim-8S] Solicitud por olvido de carné.'
    FROM simuladas v JOIN usuarios guarda ON guarda.email = 'guarda@sica.local'
    WHERE v.n BETWEEN 98 AND 100
    UNION ALL
    SELECT v.funcionario_anfitrion_id, v.fecha_visita_programada - INTERVAL 10 MINUTE,
           'RECHAZO_VISITA', 'visitas', v.id, '[Sim-8S] Solicitud rechazada por el anfitrión.'
    FROM simuladas v WHERE v.n BETWEEN 77 AND 85
    UNION ALL
    SELECT guarda.id, v.fecha_entrada, 'REGISTRO_ENTRADA_VISITA', 'visitas', v.id, '[Sim-8S] Entrada en portería.'
    FROM simuladas v JOIN usuarios guarda ON guarda.email = 'guarda@sica.local'
    WHERE v.n <= 76 AND v.fecha_entrada IS NOT NULL
    UNION ALL
    SELECT guarda.id, v.fecha_salida, 'REGISTRO_SALIDA_VISITA', 'visitas', v.id, '[Sim-8S] Salida en portería.'
    FROM simuladas v JOIN usuarios guarda ON guarda.email = 'guarda@sica.local'
    WHERE v.n <= 64 AND v.fecha_salida IS NOT NULL
    UNION ALL
    SELECT i.reportado_por_id, i.fecha, 'REGISTRO_INCIDENTE', 'incidentes', i.id,
           '[Sim-8S] Incidente operativo documentado.'
    FROM incidentes i JOIN simuladas v ON v.id = i.visita_id
    WHERE i.descripcion LIKE '[Sim-8S]%'
)
SELECT evento.usuario, evento.fecha, evento.accion, evento.tabla, evento.registro, evento.detalle
FROM eventos evento
WHERE evento.fecha <= CURRENT_TIMESTAMP AND NOT EXISTS (
    SELECT 1 FROM bitacora_auditoria b
    WHERE b.tabla_afectada = evento.tabla AND b.registro_id_afectado = evento.registro
      AND b.accion_realizada = evento.accion
);

-- Escenarios adicionales aditivos: salidas olvidadas regularizadas y visita expirada
INSERT INTO visitas (persona_id, fecha_visita_programada, fecha_entrada, fecha_salida,
                     estado_visita_id, vehiculo_placa, funcionario_anfitrion_id, visita_aprobada_por)
SELECT p.id, demo.programada, demo.entrada, demo.salida, estado.id, demo.placa,
       anfitrion.id, anfitrion.id
FROM (
    SELECT 'ACM-SIM-101' AS documento,
           TIMESTAMP(CURRENT_DATE - INTERVAL 3 DAY, '08:30:00') AS programada,
           TIMESTAMP(CURRENT_DATE - INTERVAL 3 DAY, '08:34:00') AS entrada,
           TIMESTAMP(CURRENT_DATE - INTERVAL 2 DAY, '08:12:00') AS salida,
           'Cerrada por Sistema (Salida Olvidada)' AS estado, 'SIM101' AS placa
    UNION ALL SELECT 'ACM-SIM-102',
           TIMESTAMP(CURRENT_DATE - INTERVAL 6 DAY, '09:00:00'),
           TIMESTAMP(CURRENT_DATE - INTERVAL 6 DAY, '09:05:00'),
           TIMESTAMP(CURRENT_DATE - INTERVAL 5 DAY, '08:40:00'),
           'Cerrada por Sistema (Salida Olvidada)', NULL
    UNION ALL SELECT 'ACM-SIM-103',
           TIMESTAMP(CURRENT_DATE - INTERVAL 12 DAY, '14:00:00'),
           TIMESTAMP(CURRENT_DATE - INTERVAL 12 DAY, '14:08:00'),
           TIMESTAMP(CURRENT_DATE - INTERVAL 11 DAY, '09:15:00'),
           'Cerrada por Sistema (Salida Olvidada)', 'SIM103'
    UNION ALL SELECT 'ACM-SIM-104',
           TIMESTAMP(CURRENT_DATE - INTERVAL 4 DAY, '11:00:00'),
           NULL, NULL, 'Expirado', NULL
) demo
JOIN personas p ON p.documento_identidad = demo.documento
JOIN visita_estados estado ON estado.nombre_estado = demo.estado
JOIN usuarios anfitrion ON anfitrion.email = 'funcionario@sica.local' AND anfitrion.esta_activo
WHERE NOT EXISTS (SELECT 1 FROM visitas v WHERE v.persona_id = p.id);

INSERT INTO bitacora_auditoria (usuario_id, fecha_hora, accion_realizada, tabla_afectada,
                                registro_id_afectado, detalles)
SELECT guarda.id, v.fecha_salida, 'CIERRE_SALIDA_OLVIDADA', 'visitas', v.id,
       '[Sim-8S] Cierre automatico por salida olvidada al registrar un nuevo ingreso.'
FROM visitas v
JOIN personas p ON p.id = v.persona_id
JOIN visita_estados ve ON ve.id = v.estado_visita_id
JOIN usuarios guarda ON guarda.email = 'guarda@sica.local'
WHERE p.documento_identidad IN ('ACM-SIM-101', 'ACM-SIM-102', 'ACM-SIM-103')
  AND ve.nombre_estado = 'Cerrada por Sistema (Salida Olvidada)'
  AND v.fecha_salida IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM bitacora_auditoria b
      WHERE b.tabla_afectada = 'visitas' AND b.registro_id_afectado = v.id
        AND b.accion_realizada = 'CIERRE_SALIDA_OLVIDADA'
  );

COMMIT;
