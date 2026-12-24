CREATE TABLE documento (
    id       BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre   TEXT NOT NULL,
    tipo     TEXT NOT NULL CHECK (tipo IN ('xml', 'pdf', 'jpg', 'png')),
    huella   TEXT NOT NULL UNIQUE,
    paginas  INT NOT NULL DEFAULT 0,
    estado   TEXT NOT NULL CHECK (estado IN ('en_espera', 'leyendo', 'leido', 'error')),
    motivo   TEXT,
    palabras TEXT,
    creado   TIMESTAMPTZ NOT NULL
);
CREATE INDEX documento_estado ON documento (estado, id);

CREATE TABLE lectura (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    documento_id   BIGINT NOT NULL REFERENCES documento ON DELETE CASCADE,
    origen         TEXT NOT NULL CHECK (origen IN ('cfdi', 'gemini', 'simulador')),
    modelo         TEXT,
    instrucciones  TEXT,
    respuesta      TEXT NOT NULL,
    tokens_entrada INT NOT NULL DEFAULT 0,
    tokens_salida  INT NOT NULL DEFAULT 0,
    milisegundos   INT NOT NULL DEFAULT 0,
    creado         TIMESTAMPTZ NOT NULL
);
CREATE INDEX lectura_documento ON lectura (documento_id, id);

CREATE TABLE factura (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    documento_id     BIGINT NOT NULL UNIQUE REFERENCES documento ON DELETE CASCADE,
    tipo             TEXT NOT NULL,
    proveedor        TEXT,
    proveedor_fiscal TEXT,
    receptor         TEXT,
    receptor_fiscal  TEXT,
    folio            TEXT,
    uuid             TEXT,
    fecha            DATE,
    fecha_impresa    TEXT,
    moneda           TEXT,
    tipo_cambio      NUMERIC(18, 6),
    subtotal         NUMERIC(18, 6),
    descuento        NUMERIC(18, 6),
    otros_cargos     NUMERIC(18, 6),
    total            NUMERIC(18, 6),
    revision         TEXT NOT NULL DEFAULT 'por_revisar' CHECK (revision IN ('por_revisar', 'aprobada', 'rechazada', 'apartada'))
);
CREATE INDEX factura_uuid ON factura (uuid);
CREATE INDEX factura_folio ON factura (folio, total);

CREATE TABLE concepto (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    factura_id  BIGINT NOT NULL REFERENCES factura ON DELETE CASCADE,
    orden       INT NOT NULL,
    descripcion TEXT,
    cantidad    NUMERIC(18, 6),
    unidad      TEXT,
    precio      NUMERIC(18, 6),
    importe     NUMERIC(18, 6),
    descuento   NUMERIC(18, 6)
);
CREATE INDEX concepto_factura ON concepto (factura_id, orden);

CREATE TABLE impuesto (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    factura_id BIGINT NOT NULL REFERENCES factura ON DELETE CASCADE,
    orden      INT NOT NULL,
    nombre     TEXT,
    tasa       NUMERIC(12, 6),
    importe    NUMERIC(18, 6),
    retenido   BOOLEAN NOT NULL
);
CREATE INDEX impuesto_factura ON impuesto (factura_id, orden);

CREATE TABLE aviso (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    factura_id BIGINT NOT NULL REFERENCES factura ON DELETE CASCADE,
    orden      INT NOT NULL,
    codigo     TEXT NOT NULL,
    campo      TEXT NOT NULL,
    gravedad   TEXT NOT NULL CHECK (gravedad IN ('error', 'duda', 'nota')),
    datos      JSONB NOT NULL DEFAULT '{}'
);
CREATE INDEX aviso_factura ON aviso (factura_id, orden);

CREATE TABLE ajuste (
    clave TEXT PRIMARY KEY,
    valor TEXT NOT NULL
);

-- Peticiones a Gemini por día, con el día en hora del Pacífico, que es cuando se renueva el cupo
CREATE TABLE uso_ia (
    dia        DATE PRIMARY KEY,
    peticiones INT NOT NULL
);
