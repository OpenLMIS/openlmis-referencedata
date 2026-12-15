ALTER TABLE referencedata.trade_items
    ADD COLUMN manufacturerid uuid,
    ADD CONSTRAINT fk_trade_items_manufacturers
        FOREIGN KEY (manufacturerid) REFERENCES referencedata.manufacturers (id),
    ALTER COLUMN manufactureroftradeitem DROP NOT NULL;

CREATE INDEX trade_items_manufacturerid_idx ON referencedata.trade_items (manufacturerid);
