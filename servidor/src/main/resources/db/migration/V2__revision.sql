ALTER TABLE factura ADD COLUMN categoria TEXT;

CREATE TABLE cambio (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    factura_id BIGINT NOT NULL REFERENCES factura ON DELETE CASCADE,
    campo      TEXT NOT NULL,
    antes      TEXT,
    despues    TEXT,
    nota       TEXT,
    creado     TIMESTAMPTZ NOT NULL
);
CREATE INDEX cambio_factura ON cambio (factura_id, id);

-- La clave es el RFC o tax ID y, si no hay, el nombre normalizado
CREATE TABLE proveedor (
    clave     TEXT PRIMARY KEY,
    nombre    TEXT NOT NULL,
    categoria TEXT NOT NULL
);
