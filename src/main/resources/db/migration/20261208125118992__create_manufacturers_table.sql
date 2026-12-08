CREATE TABLE referencedata.manufacturers (
    id uuid NOT NULL,
    code text NOT NULL,
    name character varying(255) NOT NULL,
    countrycode character varying(2) NOT NULL,
    active boolean NOT NULL DEFAULT true,
    address text,
    email text,
    extradata jsonb,
    CONSTRAINT manufacturers_pkey PRIMARY KEY (id)
);

CREATE UNIQUE INDEX unq_manufacturer_code ON referencedata.manufacturers (LOWER(code));
CREATE UNIQUE INDEX unq_manufacturer_name ON referencedata.manufacturers (LOWER(TRIM(name)));
