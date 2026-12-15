/*
 * This program is part of the OpenLMIS logistics management information system platform software.
 * Copyright © 2017 VillageReach
 *
 * This program is free software: you can redistribute it and/or modify it under the terms
 * of the GNU Affero General Public License as published by the Free Software Foundation, either
 * version 3 of the License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
 * without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU Affero General Public License for more details. You should have received a copy of
 * the GNU Affero General Public License along with this program. If not, see
 * http://www.gnu.org/licenses.  For additional information contact info@OpenLMIS.org.
 */

package org.openlmis.referencedata.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.TradeItemCsvModel;
import org.openlmis.referencedata.repository.custom.TradeItemRepositoryCustom;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TradeItemRepository
    extends JpaRepository<TradeItem, UUID>, TradeItemRepositoryCustom,
    BaseAuditableRepository<TradeItem, UUID> {

  @Query(value = "SELECT\n"
      + "    t.*\n"
      + "FROM\n"
      + "    referencedata.trade_items t\n"
      + "WHERE\n"
      + "    id NOT IN (\n"
      + "        SELECT\n"
      + "            id\n"
      + "        FROM\n"
      + "            referencedata.trade_items t\n"
      + "            INNER JOIN referencedata.jv_global_id g "
      + "ON CAST(t.id AS varchar) = SUBSTRING(g.local_id, 2, 36)\n"
      + "            INNER JOIN referencedata.jv_snapshot s  ON g.global_id_pk = s.global_id_fk\n"
      + "    )\n"
      + " ",
      nativeQuery = true)
  Page<TradeItem> findAllWithoutSnapshots(Pageable pageable);

  @Query(nativeQuery = true)
  List<TradeItemCsvModel> findAllTradeItemCsvModels();

  /**
   * Finds the trade item registered with the given GTIN, by equality on the indexed column.
   *
   * @param gtin the normalized, 14-digit GTIN
   * @return the matching trade item, if any
   */
  @Query("SELECT t FROM TradeItem t WHERE t.gtin.gtin = :gtin")
  Optional<TradeItem> findByGtin(@Param("gtin") String gtin);

  /**
   * Copies the manufacturer's name into the text of the trade items linked to it. Rows that
   * already carry the name are left alone. The bulk update bypasses the persistence context and
   * the audit log.
   *
   * @param manufacturerId the manufacturer's id
   * @param name           the manufacturer's current name
   * @return the number of trade items changed
   */
  @Modifying
  @Query("UPDATE TradeItem t SET t.manufacturerOfTradeItem = :name"
      + " WHERE t.manufacturer.id = :manufacturerId"
      + " AND (t.manufacturerOfTradeItem IS NULL OR t.manufacturerOfTradeItem <> :name)")
  int updateManufacturerName(@Param("manufacturerId") UUID manufacturerId,
      @Param("name") String name);

}
