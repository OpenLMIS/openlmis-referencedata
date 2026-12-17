-- Rights checked by the fulfillment service on stock transfers between facilities, separate from
-- the requisition-less order and shipment rights. ORDER_FULFILLMENT type: granted per facility.
INSERT INTO referencedata.rights (id, description, name, type)
SELECT CAST(new_right.id AS UUID), NULL, new_right.name, 'ORDER_FULFILLMENT'
FROM (VALUES
    ('e0c78c88-eeac-4c9d-876f-3d93ad2c0ff3', 'TRANSFERS_VIEW'),
    ('0e0a654a-6e31-4719-bb8e-9fef1cfd43ec', 'TRANSFERS_REQUEST'),
    ('0fda6d60-8c9b-4a0d-b42f-2e5cccc91b66', 'TRANSFERS_SEND'),
    ('2d06182b-6dab-4b80-b50f-91196ebc24c2', 'TRANSFERS_RECEIVE')
) AS new_right (id, name)
WHERE NOT EXISTS (SELECT 1 FROM referencedata.rights WHERE name = new_right.name);

-- A ready-made role holding all four, left unassigned. An existing role with the same name is
-- kept as it is: it may hold rights of another type, which a role cannot mix.
INSERT INTO referencedata.roles (id, name, description)
SELECT CAST('b75362ef-c707-4183-8e1c-e30d531f94f4' AS UUID), 'Transfer Clerk',
    'Can view, request, send and receive transfers.'
WHERE NOT EXISTS (SELECT 1 FROM referencedata.roles WHERE LOWER(name) = 'transfer clerk');

INSERT INTO referencedata.role_rights (roleid, rightid)
SELECT ro.id, r.id
FROM referencedata.roles ro
JOIN referencedata.rights r
    ON r.name IN ('TRANSFERS_VIEW', 'TRANSFERS_REQUEST', 'TRANSFERS_SEND', 'TRANSFERS_RECEIVE')
    AND r.type = 'ORDER_FULFILLMENT'
WHERE ro.id = CAST('b75362ef-c707-4183-8e1c-e30d531f94f4' AS UUID)
ON CONFLICT DO NOTHING;
