-- Crea la base si aún no existe. utf8mb4 permite almacenar tildes y otros caracteres Unicode.
CREATE DATABASE IF NOT EXISTS sica_zona_acme
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

-- Selecciona la base donde se crearán las tablas y los disparadores.
USE sica_zona_acme;

-- Catálogo de perfiles. Las cuentas apuntan a uno de estos roles.
CREATE TABLE IF NOT EXISTS roles (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre_rol VARCHAR(50) NOT NULL UNIQUE
) ENGINE = InnoDB;

-- Catálogo de operaciones que la aplicación puede autorizar por separado.
CREATE TABLE IF NOT EXISTS permisos (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre_permiso VARCHAR(100) NOT NULL UNIQUE,
    descripcion TEXT
) ENGINE = InnoDB;

-- Relaciona roles y permisos. La clave primaria compuesta evita repetir una asignación.
CREATE TABLE IF NOT EXISTS rol_permisos (
    rol_id INT NOT NULL,
    permiso_id INT NOT NULL,
    PRIMARY KEY (rol_id, permiso_id),
    CONSTRAINT fk_rol_permisos_rol
        FOREIGN KEY (rol_id) REFERENCES roles (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_rol_permisos_permiso
        FOREIGN KEY (permiso_id) REFERENCES permisos (id)
        ON DELETE CASCADE
) ENGINE = InnoDB;

-- Cuentas internas. password_hash conserva el hash BCrypt y esta_activo controla el acceso.
CREATE TABLE IF NOT EXISTS usuarios (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    email VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    rol_id INT NOT NULL,
    esta_activo BOOLEAN NOT NULL DEFAULT TRUE,
    CONSTRAINT fk_usuarios_rol
        FOREIGN KEY (rol_id) REFERENCES roles (id)
        ON DELETE RESTRICT
) ENGINE = InnoDB;

-- Catálogo del acceso general de una persona, independiente de cualquier visita.
CREATE TABLE IF NOT EXISTS persona_estados_acceso (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre_estado VARCHAR(50) NOT NULL UNIQUE
) ENGINE = InnoDB;

-- Catálogo de estados que puede atravesar cada visita.
CREATE TABLE IF NOT EXISTS visita_estados (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre_estado VARCHAR(80) NOT NULL UNIQUE
) ENGINE = InnoDB;

-- Empresas que se pueden asociar a personas registradas.
CREATE TABLE IF NOT EXISTS empresas (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    contacto_principal VARCHAR(100)
) ENGINE = InnoDB;

-- Fichas de trabajadores e invitados. El documento es único y url_foto es una referencia opcional.
CREATE TABLE IF NOT EXISTS personas (
    id INT AUTO_INCREMENT PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    documento_identidad VARCHAR(20) NOT NULL UNIQUE,
    empresa_id INT,
    tipo_persona ENUM('Trabajador', 'Invitado') NOT NULL,
    estado_acceso_id INT NOT NULL,
    url_foto VARCHAR(255),
    CONSTRAINT fk_personas_empresa
        FOREIGN KEY (empresa_id) REFERENCES empresas (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_personas_estado_acceso
        FOREIGN KEY (estado_acceso_id) REFERENCES persona_estados_acceso (id)
        ON DELETE RESTRICT
) ENGINE = InnoDB;

-- Conserva la programación, el estado y las fechas efectivas de entrada y salida.
CREATE TABLE IF NOT EXISTS visitas (
    id INT AUTO_INCREMENT PRIMARY KEY,
    persona_id INT NOT NULL,
    fecha_visita_programada DATETIME NOT NULL,
    fecha_entrada DATETIME,
    fecha_salida DATETIME,
    estado_visita_id INT NOT NULL,
    vehiculo_placa VARCHAR(10),
    -- El anfitrión recibe la solicitud. El aprobador identifica al usuario que tomó la decisión de aprobar.
    funcionario_anfitrion_id INT,
    visita_aprobada_por INT,
    CONSTRAINT fk_visitas_persona
        FOREIGN KEY (persona_id) REFERENCES personas (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_visitas_estado
        FOREIGN KEY (estado_visita_id) REFERENCES visita_estados (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_visitas_anfitrion
        FOREIGN KEY (funcionario_anfitrion_id) REFERENCES usuarios (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_visitas_aprobada_por
        FOREIGN KEY (visita_aprobada_por) REFERENCES usuarios (id)
        ON DELETE RESTRICT,
    -- Los índices aceleran el historial por persona y la bandeja filtrada por anfitrión y estado.
    INDEX idx_visitas_persona_estado (persona_id, estado_visita_id),
    INDEX idx_visitas_anfitrion_estado (funcionario_anfitrion_id, estado_visita_id)
) ENGINE = InnoDB;

-- Cada incidente identifica la visita y la cuenta interna que lo reportó.
CREATE TABLE IF NOT EXISTS incidentes (
    id INT AUTO_INCREMENT PRIMARY KEY,
    visita_id INT NOT NULL,
    reportado_por_id INT NOT NULL,
    fecha DATETIME NOT NULL,
    descripcion TEXT NOT NULL,
    CONSTRAINT fk_incidentes_visita
        FOREIGN KEY (visita_id) REFERENCES visitas (id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_incidentes_reportado_por
        FOREIGN KEY (reportado_por_id) REFERENCES usuarios (id)
        ON DELETE RESTRICT
) ENGINE = InnoDB;

-- Registra las acciones relevantes. Los índices facilitan la búsqueda por fecha o registro afectado.
CREATE TABLE IF NOT EXISTS bitacora_auditoria (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    usuario_id INT,
    fecha_hora TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    accion_realizada VARCHAR(255) NOT NULL,
    tabla_afectada VARCHAR(100),
    registro_id_afectado INT,
    detalles TEXT,
    CONSTRAINT fk_bitacora_usuario
        FOREIGN KEY (usuario_id) REFERENCES usuarios (id)
        ON DELETE SET NULL,
    INDEX idx_bitacora_fecha_hora (fecha_hora),
    INDEX idx_bitacora_tabla_registro (tabla_afectada, registro_id_afectado)
) ENGINE = InnoDB;

-- Recrea únicamente los disparadores para que este tramo pueda ejecutarse otra vez.
DROP TRIGGER IF EXISTS trg_bitacora_auditoria_no_update;
DROP TRIGGER IF EXISTS trg_bitacora_auditoria_no_delete;

-- Cambia el delimitador temporalmente para que MySQL lea el bloque completo de cada disparador.
DELIMITER $$

-- Impide modificar eventos existentes mediante UPDATE.
CREATE TRIGGER trg_bitacora_auditoria_no_update
BEFORE UPDATE ON bitacora_auditoria
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'La bitacora de auditoria es inmutable';
END$$

-- Impide borrar eventos existentes mediante DELETE.
CREATE TRIGGER trg_bitacora_auditoria_no_delete
BEFORE DELETE ON bitacora_auditoria
FOR EACH ROW
BEGIN
    SIGNAL SQLSTATE '45000'
        SET MESSAGE_TEXT = 'La bitacora de auditoria es inmutable';
END$$

DELIMITER ;
