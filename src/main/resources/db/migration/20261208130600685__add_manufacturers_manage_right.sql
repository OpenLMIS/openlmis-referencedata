INSERT INTO referencedata.rights (id, description, name, type)
SELECT CAST('58fea199-a49b-4699-8e2a-79e233506501' AS UUID), NULL, 'MANUFACTURERS_MANAGE', 'GENERAL_ADMIN'
WHERE NOT EXISTS (SELECT 1 FROM referencedata.rights WHERE name = 'MANUFACTURERS_MANAGE');

INSERT INTO referencedata.role_rights (roleid, rightid)
SELECT CAST('a439c5de-b8aa-11e6-80f5-76304dec7eb7' AS UUID), r.id
FROM referencedata.rights r
WHERE r.name = 'MANUFACTURERS_MANAGE'
  AND EXISTS (
    SELECT 1 FROM referencedata.roles WHERE id = CAST('a439c5de-b8aa-11e6-80f5-76304dec7eb7' AS UUID))
ON CONFLICT DO NOTHING;
