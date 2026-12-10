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

import java.util.Optional;
import java.util.UUID;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.repository.custom.ManufacturerRepositoryCustom;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ManufacturerRepository extends JpaRepository<Manufacturer, UUID>,
    ManufacturerRepositoryCustom, BaseAuditableRepository<Manufacturer, UUID> {

  Optional<Manufacturer> findByCodeIgnoreCase(String code);

  boolean existsByCodeIgnoreCase(String code);

  boolean existsByCodeIgnoreCaseAndIdIsNot(String code, UUID id);

  @Query("SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END FROM Manufacturer m"
      + " WHERE UPPER(TRIM(m.name)) = UPPER(TRIM(:name))")
  boolean existsByTrimmedName(@Param("name") String name);

  @Query("SELECT CASE WHEN COUNT(m) > 0 THEN true ELSE false END FROM Manufacturer m"
      + " WHERE UPPER(TRIM(m.name)) = UPPER(TRIM(:name)) AND m.id <> :id")
  boolean existsByTrimmedNameAndIdIsNot(@Param("name") String name, @Param("id") UUID id);

  @Query(value = "SELECT\n"
      + "    m.*\n"
      + "FROM\n"
      + "    referencedata.manufacturers m\n"
      + "WHERE\n"
      + "    id NOT IN (\n"
      + "        SELECT\n"
      + "            id\n"
      + "        FROM\n"
      + "            referencedata.manufacturers m\n"
      + "            INNER JOIN referencedata.jv_global_id g "
      + "ON CAST(m.id AS varchar) = SUBSTRING(g.local_id, 2, 36)\n"
      + "            INNER JOIN referencedata.jv_snapshot s  ON g.global_id_pk = s.global_id_fk\n"
      + "    )\n"
      + " ",
      nativeQuery = true)
  Page<Manufacturer> findAllWithoutSnapshots(Pageable pageable);
}
