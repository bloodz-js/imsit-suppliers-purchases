CREATE TABLE IF NOT EXISTS suppliers (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name varchar(150) NOT NULL CHECK (btrim(name) <> ''),
    inn varchar(12) NOT NULL UNIQUE CHECK (inn ~ '^([0-9]{10}|[0-9]{12})$'),
    phone varchar(40) NOT NULL DEFAULT '',
    email varchar(120) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS purchases (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    supplier_id bigint NOT NULL REFERENCES suppliers(id) ON DELETE RESTRICT,
    purchased_on date NOT NULL,
    item varchar(200) NOT NULL CHECK (btrim(item) <> ''),
    amount numeric(12,2) NOT NULL CHECK (amount > 0)
);

CREATE INDEX IF NOT EXISTS purchases_supplier_idx ON purchases(supplier_id);
