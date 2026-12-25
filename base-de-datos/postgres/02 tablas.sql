/* =====================================================================
   EMPRENDULCE, archivo 02: tablas
   ---------------------------------------------------------------------
   Cada bloque dice qué microservicio es dueño de esas tablas.
   Los montos van en pesos chilenos enteros (INTEGER), sin decimales.
   Las fechas van con zona horaria (TIMESTAMPTZ).
   Los borrados de usuarios son "suaves" (eliminado_en) por la ley de datos.
   ===================================================================== */
SET search_path TO emprendulce, usuarios, catalogo, archivos, pedidos, inventario, merma, postulaciones, miga, auditoria, public;

/* =====================================================================
   MICROSERVICIO DE USUARIOS (Java Spring Boot)
   ===================================================================== */
CREATE TABLE usuarios (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    firebase_uid        VARCHAR(128) NOT NULL UNIQUE,          -- el id que entrega Firebase Auth
    rol                 rol_usuario  NOT NULL DEFAULT 'cliente',
    nombre              VARCHAR(80)  NOT NULL,
    correo              CITEXT       NOT NULL UNIQUE,
    telefono            VARCHAR(15),
    avatar              JSONB        NOT NULL DEFAULT '{"avatar":"usuario-11","colores":{}}',
    -- Verificación en dos pasos
    dos_pasos_activa    BOOLEAN      NOT NULL DEFAULT FALSE,
    dos_pasos_metodo    metodo_dos_pasos NOT NULL DEFAULT 'correo',
    totp_secreto        BYTEA,                                  -- cifrado con pgp_sym_encrypt, solo si usa app
    acepta_ofertas      BOOLEAN      NOT NULL DEFAULT FALSE,
    creado_en           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    actualizado_en      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    eliminado_en        TIMESTAMPTZ,
    CONSTRAINT correo_valido   CHECK (correo ~* '^[^@\s]+@[^@\s]+\.[^@\s]+$'),
    CONSTRAINT telefono_valido CHECK (telefono IS NULL OR telefono ~ '^\+?[0-9]{8,14}$'),
    -- Las pastelerías no pueden apagar la verificación en dos pasos
    CONSTRAINT pasteleria_con_dos_pasos CHECK (rol <> 'pasteleria' OR dos_pasos_activa)
);
COMMENT ON TABLE usuarios IS 'Clientas, pastelerías y administradores. La contraseña la guarda Firebase, nunca esta tabla.';

-- Códigos de respaldo de la verificación en dos pasos (8 por usuario, un solo uso)
CREATE TABLE codigos_respaldo (
    id          BIGSERIAL PRIMARY KEY,
    usuario_id  UUID NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    codigo_hash TEXT NOT NULL,                 -- crypt(codigo, gen_salt('bf')), nunca el código
    usado_en    TIMESTAMPTZ,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Dispositivos con sesión: sirve para "Nuevo inicio de sesión" y "Confiar 30 días"
CREATE TABLE sesiones_dispositivo (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id       UUID NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    dispositivo      VARCHAR(120) NOT NULL,        -- "Chrome en Windows"
    huella_hash      TEXT NOT NULL,                -- hash del dispositivo, no datos crudos
    ip               INET,
    lugar_aprox      VARCHAR(80),
    confiable_hasta  TIMESTAMPTZ,                  -- si marcó "Confiar en este dispositivo"
    ultimo_uso       TIMESTAMPTZ NOT NULL DEFAULT now(),
    cerrada_en       TIMESTAMPTZ,
    creado_en        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE direcciones (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id  UUID NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    alias       VARCHAR(30) NOT NULL DEFAULT 'Casa',
    calle       VARCHAR(100) NOT NULL,
    numero      VARCHAR(10)  NOT NULL,
    depto       VARCHAR(20),
    comuna      VARCHAR(50)  NOT NULL,
    region      VARCHAR(50)  NOT NULL DEFAULT 'Metropolitana',
    referencia  VARCHAR(160),
    ubicacion   GEOGRAPHY(POINT, 4326),
    principal   BOOLEAN NOT NULL DEFAULT FALSE,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now()
);

/* =====================================================================
   MICROSERVICIO DE PASTELERÍAS
   ===================================================================== */
CREATE TABLE postulaciones (
    id                   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    numero               SERIAL UNIQUE,                     -- se muestra como P-00128
    usuario_id           UUID NOT NULL REFERENCES usuarios(id),
    nombre_pasteleria    VARCHAR(80) NOT NULL,
    rut                  VARCHAR(12) NOT NULL,
    comuna               VARCHAR(50) NOT NULL,
    descripcion          TEXT,
    resolucion_sanitaria VARCHAR(300),                      -- ruta del archivo en MinIO
    estado               estado_postulacion NOT NULL DEFAULT 'recibida',
    motivo_rechazo       TEXT,
    revisada_por         UUID REFERENCES usuarios(id),
    revisada_en          TIMESTAMPTZ,
    creado_en            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT rut_formato CHECK (rut ~ '^[0-9]{7,8}-[0-9Kk]$'),
    CONSTRAINT rechazo_con_motivo CHECK (estado <> 'rechazada' OR motivo_rechazo IS NOT NULL)
);

CREATE TABLE pastelerias (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    usuario_id         UUID NOT NULL UNIQUE REFERENCES usuarios(id),
    postulacion_id     UUID REFERENCES postulaciones(id),
    nombre             VARCHAR(80) NOT NULL,
    slug               VARCHAR(90) NOT NULL UNIQUE,          -- emprendulce.cl/p/dona-rosa
    rut                VARCHAR(12) NOT NULL UNIQUE,
    historia           TEXT,
    foto_chef          VARCHAR(300),
    foto_local         VARCHAR(300),
    tema               VARCHAR(30) NOT NULL DEFAULT 'frutilla-crema',
    direccion          VARCHAR(160) NOT NULL,
    comuna             VARCHAR(50)  NOT NULL,
    ubicacion          GEOGRAPHY(POINT, 4326) NOT NULL,
    radio_despacho_km  NUMERIC(4,1) NOT NULL DEFAULT 5,
    costo_despacho     INTEGER NOT NULL DEFAULT 2990,
    verificada         BOOLEAN NOT NULL DEFAULT FALSE,
    estado             estado_pasteleria NOT NULL DEFAULT 'activa',
    promedio_estrellas NUMERIC(2,1) NOT NULL DEFAULT 0,     -- lo calcula el trigger de reseñas
    total_resenas      INTEGER NOT NULL DEFAULT 0,
    nivel              nivel_merma,                          -- oro, plata o bronce de la semana
    comision           NUMERIC(4,3) NOT NULL DEFAULT 0.100,  -- 10 %
    creado_en          TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT rut_formato CHECK (rut ~ '^[0-9]{7,8}-[0-9Kk]$'),
    CONSTRAINT estrellas_rango CHECK (promedio_estrellas BETWEEN 0 AND 5)
);

CREATE TABLE horarios (
    id             BIGSERIAL PRIMARY KEY,
    pasteleria_id  UUID NOT NULL REFERENCES pastelerias(id) ON DELETE CASCADE,
    dia            SMALLINT NOT NULL CHECK (dia BETWEEN 0 AND 6),   -- 0 domingo, 6 sábado
    abre           TIME NOT NULL,
    cierra         TIME NOT NULL,
    CONSTRAINT horario_valido CHECK (cierra > abre),
    UNIQUE (pasteleria_id, dia)
);

/* =====================================================================
   MICROSERVICIO DE CATÁLOGO
   ===================================================================== */
CREATE TABLE categorias (
    id      SMALLSERIAL PRIMARY KEY,
    nombre  VARCHAR(40) NOT NULL UNIQUE,
    slug    VARCHAR(40) NOT NULL UNIQUE,
    icono   VARCHAR(60) NOT NULL                -- nombre del svg en svg-categorias
);

CREATE TABLE alergenos (
    id      SMALLSERIAL PRIMARY KEY,
    nombre  VARCHAR(40) NOT NULL UNIQUE          -- gluten, lactosa, huevo, frutos secos, maní, soya
);

CREATE TABLE productos (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pasteleria_id   UUID NOT NULL REFERENCES pastelerias(id) ON DELETE CASCADE,
    categoria_id    SMALLINT NOT NULL REFERENCES categorias(id),
    nombre          VARCHAR(80) NOT NULL,
    descripcion     TEXT,
    foto            VARCHAR(300),                -- .webp en MinIO o Cloudinary
    es_vegano       BOOLEAN NOT NULL DEFAULT FALSE,
    sin_gluten      BOOLEAN NOT NULL DEFAULT FALSE,
    personalizable  BOOLEAN NOT NULL DEFAULT FALSE,  -- aparece en el armador de tortas
    visible         BOOLEAN NOT NULL DEFAULT TRUE,
    dias_anticipo   SMALLINT NOT NULL DEFAULT 0,
    embedding       VECTOR(768),                 -- para que Miga encuentre por significado
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_en  TIMESTAMPTZ NOT NULL DEFAULT now(),
    eliminado_en    TIMESTAMPTZ
);

CREATE TABLE tamanos_producto (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    producto_id UUID NOT NULL REFERENCES productos(id) ON DELETE CASCADE,
    nombre      VARCHAR(40) NOT NULL,            -- "15 personas"
    porciones   SMALLINT,
    precio      INTEGER NOT NULL CHECK (precio > 0),
    UNIQUE (producto_id, nombre)
);

CREATE TABLE producto_alergenos (
    producto_id UUID     NOT NULL REFERENCES productos(id) ON DELETE CASCADE,
    alergeno_id SMALLINT NOT NULL REFERENCES alergenos(id),
    PRIMARY KEY (producto_id, alergeno_id)
);

CREATE TABLE favoritos (
    usuario_id  UUID NOT NULL REFERENCES usuarios(id) ON DELETE CASCADE,
    producto_id UUID NOT NULL REFERENCES productos(id) ON DELETE CASCADE,
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (usuario_id, producto_id)
);

/* ---------- Inventario y recetas (solo en la app y el panel de la pastelería) ---------- */
CREATE TABLE ingredientes (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pasteleria_id  UUID NOT NULL REFERENCES pastelerias(id) ON DELETE CASCADE,
    nombre         VARCHAR(60) NOT NULL,
    unidad         unidad_medida NOT NULL,
    stock          NUMERIC(10,2) NOT NULL DEFAULT 0 CHECK (stock >= 0),
    stock_minimo   NUMERIC(10,2) NOT NULL DEFAULT 0,
    costo_unidad   NUMERIC(10,2) NOT NULL DEFAULT 0,     -- para calcular la ganancia real
    vence_en       DATE,
    UNIQUE (pasteleria_id, nombre)
);

CREATE TABLE receta_items (
    producto_id     UUID NOT NULL REFERENCES productos(id) ON DELETE CASCADE,
    ingrediente_id  UUID NOT NULL REFERENCES ingredientes(id),
    cantidad        NUMERIC(10,2) NOT NULL CHECK (cantidad > 0),
    PRIMARY KEY (producto_id, ingrediente_id)
);

/* ---------- Merma Cero: packs sorpresa ---------- */
CREATE TABLE packs_merma (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pasteleria_id    UUID NOT NULL REFERENCES pastelerias(id) ON DELETE CASCADE,
    titulo           VARCHAR(60) NOT NULL,
    descripcion      TEXT,
    precio_original  INTEGER NOT NULL,
    precio           INTEGER NOT NULL,
    kg_estimados     NUMERIC(5,2) NOT NULL DEFAULT 1,     -- para "comida salvada"
    cantidad         SMALLINT NOT NULL CHECK (cantidad > 0),
    disponibles      SMALLINT NOT NULL,
    retiro_desde     TIMESTAMPTZ NOT NULL,
    retiro_hasta     TIMESTAMPTZ NOT NULL,
    creado_en        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT descuento_real CHECK (precio < precio_original),
    CONSTRAINT disponibles_rango CHECK (disponibles BETWEEN 0 AND cantidad),
    CONSTRAINT retiro_valido CHECK (retiro_hasta > retiro_desde)
);

/* =====================================================================
   MICROSERVICIO DE PEDIDOS
   ===================================================================== */
CREATE SEQUENCE pedido_numero START 20500;

CREATE TABLE pedidos (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    codigo             VARCHAR(12) NOT NULL UNIQUE DEFAULT ('ED-' || nextval('pedido_numero')),
    clienta_id         UUID NOT NULL REFERENCES usuarios(id),
    pasteleria_id      UUID NOT NULL REFERENCES pastelerias(id),
    estado             estado_pedido NOT NULL DEFAULT 'pendiente_pago',
    tipo_entrega       tipo_entrega  NOT NULL,
    direccion_id       UUID REFERENCES direcciones(id),
    entrega_programada TIMESTAMPTZ NOT NULL,
    subtotal           INTEGER NOT NULL DEFAULT 0,          -- lo calcula el trigger desde los items
    despacho           INTEGER NOT NULL DEFAULT 0,
    comision           INTEGER NOT NULL DEFAULT 0,          -- lo que gana Emprendulce
    total              INTEGER NOT NULL DEFAULT 0,          -- lo que paga la clienta
    nota               VARCHAR(300),
    alergia_avisada    VARCHAR(120),
    aceptar_antes      TIMESTAMPTZ,                         -- 15 minutos para aceptar
    creado_en          TIMESTAMPTZ NOT NULL DEFAULT now(),
    actualizado_en     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT despacho_con_direccion CHECK (tipo_entrega = 'retiro' OR direccion_id IS NOT NULL)
);

CREATE TABLE pedido_items (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pedido_id        UUID NOT NULL REFERENCES pedidos(id) ON DELETE CASCADE,
    producto_id      UUID REFERENCES productos(id),
    tamano_id        UUID REFERENCES tamanos_producto(id),
    pack_id          UUID REFERENCES packs_merma(id),
    nombre           VARCHAR(120) NOT NULL,      -- copia del nombre por si el producto cambia
    cantidad         SMALLINT NOT NULL CHECK (cantidad > 0),
    precio_unitario  INTEGER NOT NULL CHECK (precio_unitario >= 0),
    personalizacion  JSONB,                      -- texto en la torta, cambios del armador
    CONSTRAINT producto_o_pack CHECK ((producto_id IS NOT NULL) <> (pack_id IS NOT NULL))
);

-- Historial de estados: alimenta el seguimiento y las notificaciones (Kafka)
CREATE TABLE pedido_estados (
    id          BIGSERIAL PRIMARY KEY,
    pedido_id   UUID NOT NULL REFERENCES pedidos(id) ON DELETE CASCADE,
    estado      estado_pedido NOT NULL,
    cambiado_por UUID REFERENCES usuarios(id),
    creado_en   TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE cotizaciones (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    clienta_id          UUID NOT NULL REFERENCES usuarios(id),
    pasteleria_id       UUID NOT NULL REFERENCES pastelerias(id),
    torta               JSONB NOT NULL,          -- lo que armó: pisos, bizcocho, relleno, cobertura
    cambios             VARCHAR(500),
    es_grande           BOOLEAN NOT NULL DEFAULT FALSE,
    estado              estado_cotizacion NOT NULL DEFAULT 'enviada',
    precio              INTEGER CHECK (precio > 0),
    mensaje_pasteleria  VARCHAR(300),
    respondida_en       TIMESTAMPTZ,
    vence_en            TIMESTAMPTZ,             -- 48 horas después de responder
    pedido_id           UUID REFERENCES pedidos(id),
    creado_en           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT respondida_con_precio CHECK (estado IN ('enviada','vencida','rechazada') OR precio IS NOT NULL)
);

/* =====================================================================
   MICROSERVICIO DE PAGOS (Webpay o Mercado Pago, modo de pruebas)
   ===================================================================== */
CREATE SEQUENCE boleta_numero START 4800;

CREATE TABLE pagos (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pedido_id       UUID NOT NULL REFERENCES pedidos(id),
    proveedor       VARCHAR(20) NOT NULL CHECK (proveedor IN ('webpay', 'mercadopago')),
    token_proveedor VARCHAR(120) NOT NULL UNIQUE,   -- referencia, nunca datos de la tarjeta
    estado          estado_pago NOT NULL DEFAULT 'iniciado',
    monto           INTEGER NOT NULL CHECK (monto > 0),
    boleta          INTEGER UNIQUE,
    pagado_en       TIMESTAMPTZ,
    creado_en       TIMESTAMPTZ NOT NULL DEFAULT now()
);

/* =====================================================================
   MICROSERVICIO DE RESEÑAS
   ===================================================================== */
CREATE TABLE resenas (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    pedido_id      UUID NOT NULL UNIQUE REFERENCES pedidos(id),   -- una reseña por pedido
    clienta_id     UUID NOT NULL REFERENCES usuarios(id),
    pasteleria_id  UUID NOT NULL REFERENCES pastelerias(id),
    producto_id    UUID REFERENCES productos(id),
    estrellas      SMALLINT NOT NULL CHECK (estrellas BETWEEN 1 AND 5),
    texto          VARCHAR(600),
    respuesta      VARCHAR(600),                -- la pastelería puede responder
    estado         estado_resena NOT NULL DEFAULT 'publicada',
    creado_en      TIMESTAMPTZ NOT NULL DEFAULT now()
);

/* =====================================================================
   MIGA (Python FastAPI): documentos para RAG
   Las conversaciones viven en MongoDB, aquí solo el conocimiento.
   ===================================================================== */
CREATE TABLE miga_documentos (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    fuente         VARCHAR(30) NOT NULL CHECK (fuente IN ('preguntas', 'politicas', 'producto', 'receta', 'pasteleria')),
    pasteleria_id  UUID REFERENCES pastelerias(id) ON DELETE CASCADE,  -- NULL = conocimiento general
    titulo         VARCHAR(120) NOT NULL,
    contenido      TEXT NOT NULL,
    embedding      VECTOR(768) NOT NULL,
    metadata       JSONB NOT NULL DEFAULT '{}',
    creado_en      TIMESTAMPTZ NOT NULL DEFAULT now()
);

/* =====================================================================
   AUDITORÍA (la llena un trigger, nadie la edita)
   ===================================================================== */
CREATE TABLE auditoria (
    id           BIGSERIAL PRIMARY KEY,
    tabla        VARCHAR(40) NOT NULL,
    registro_id  TEXT NOT NULL,
    accion       VARCHAR(10) NOT NULL,          -- INSERT, UPDATE, DELETE
    antes        JSONB,
    despues      JSONB,
    usuario_app  TEXT,                          -- lo manda el microservicio con SET LOCAL
    creado_en    TIMESTAMPTZ NOT NULL DEFAULT now()
);
