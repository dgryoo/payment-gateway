CREATE TABLE merchant (
    id uuid PRIMARY KEY,
    name varchar(255) NOT NULL CHECK (btrim(name) <> ''),
    status varchar(255) NOT NULL CHECK (status IN ('ACTIVE'))
);
