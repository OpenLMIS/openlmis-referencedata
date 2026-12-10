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

package org.openlmis.referencedata.dto;

import static org.openlmis.referencedata.web.csv.processor.CsvCellProcessors.BOOLEAN_TYPE;

import java.util.Map;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.web.csv.model.ImportField;

/**
 * A row of manufacturer.csv. The column order is the field order.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ManufacturerCsvModel implements Manufacturer.Exporter {

  @ImportField(name = "code", mandatory = true)
  private String code;

  @ImportField(name = "name", mandatory = true)
  private String name;

  @ImportField(name = "countryCode", mandatory = true)
  private String countryCode;

  @ImportField(name = "active", type = BOOLEAN_TYPE)
  private Boolean active;

  @ImportField(name = "address")
  private String address;

  @ImportField(name = "email")
  private String email;

  /**
   * Creates a row from the given manufacturer.
   */
  public static ManufacturerCsvModel newInstance(Manufacturer manufacturer) {
    ManufacturerCsvModel model = new ManufacturerCsvModel();
    manufacturer.export(model);
    return model;
  }

  /**
   * Creates the DTO this row imports as, without an id and without extra data.
   */
  public ManufacturerDto toDto() {
    return new ManufacturerDto(null, code, name, countryCode, active, address, email, null);
  }

  @Override
  public void setId(UUID id) {
    // the file identifies a manufacturer by its code
  }

  @Override
  public void setExtraData(Map<String, Object> extraData) {
    // extra data is not part of the file
  }
}
