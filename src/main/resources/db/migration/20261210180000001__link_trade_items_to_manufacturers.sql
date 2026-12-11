-- Links every trade item to a manufacturer by its manufactureroftradeitem text, creating the
-- manufacturers that do not exist yet. Only unlinked rows are touched, so it can run again.

UPDATE referencedata.trade_items
SET manufactureroftradeitem = NULLIF(BTRIM(manufactureroftradeitem, E' \t\r\n'), '')
WHERE manufacturerid IS NULL
    AND BTRIM(manufactureroftradeitem, E' \t\r\n') = '';

DO $$
DECLARE
    new_manufacturer RECORD;
    base_code TEXT;
    candidate_code TEXT;
    suffix INTEGER;
BEGIN
    -- One manufacturer per name ignoring case and surrounding spaces; its name is the most
    -- frequent spelling. Groups go in a fixed order so that code suffixes are deterministic.
    FOR new_manufacturer IN
        SELECT canonical.name
        FROM (
            SELECT DISTINCT ON (UPPER(TRIM(t.manufactureroftradeitem)))
                TRIM(t.manufactureroftradeitem) AS name
            FROM referencedata.trade_items t
            WHERE t.manufacturerid IS NULL
                AND t.manufactureroftradeitem IS NOT NULL
                AND NOT EXISTS (
                    SELECT 1
                    FROM referencedata.manufacturers m
                    WHERE UPPER(TRIM(m.name)) = UPPER(TRIM(t.manufactureroftradeitem)))
            GROUP BY UPPER(TRIM(t.manufactureroftradeitem)), TRIM(t.manufactureroftradeitem)
            ORDER BY UPPER(TRIM(t.manufactureroftradeitem)),
                COUNT(*) DESC,
                TRIM(t.manufactureroftradeitem) COLLATE "C"
        ) AS canonical
        ORDER BY canonical.name COLLATE "C"
    LOOP
        -- ASCII only, so the code does not depend on the database locale.
        base_code := TRIM(BOTH '_' FROM
            regexp_replace(UPPER(new_manufacturer.name), '[^A-Z0-9]+', '_', 'g'));
        IF base_code = '' THEN
            base_code := 'MANUFACTURER';
        END IF;

        candidate_code := base_code;
        suffix := 1;
        WHILE EXISTS (
            SELECT 1
            FROM referencedata.manufacturers
            WHERE UPPER(code) = UPPER(candidate_code)
        ) LOOP
            suffix := suffix + 1;
            candidate_code := base_code || '_' || suffix;
        END LOOP;

        INSERT INTO referencedata.manufacturers (id, code, name, countrycode, active)
        VALUES (uuid_generate_v4(), candidate_code, new_manufacturer.name, 'ZZ', true);
    END LOOP;
END $$;

UPDATE referencedata.trade_items t
SET manufacturerid = m.id,
    manufactureroftradeitem = m.name
FROM referencedata.manufacturers m
WHERE t.manufacturerid IS NULL
    AND UPPER(TRIM(t.manufactureroftradeitem)) = UPPER(TRIM(m.name));
