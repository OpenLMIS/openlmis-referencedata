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

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.openlmis.referencedata.domain.Manufacturer;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ManufacturerDto implements Manufacturer.Importer, Manufacturer.Exporter {

  private UUID id;
  private String code;
  private String name;
  private String countryCode;
  private Boolean active;
  private String address;
  private String email;
  private Map<String, Object> extraData;

  /**
   * Creates a new instance from the given manufacturer.
   */
  public static ManufacturerDto newInstance(Manufacturer manufacturer) {
    ManufacturerDto dto = new ManufacturerDto();
    manufacturer.export(dto);
    return dto;
  }

  /**
   * Creates new instances from the given manufacturers.
   */
  public static List<ManufacturerDto> newInstances(Iterable<Manufacturer> manufacturers) {
    return StreamSupport.stream(manufacturers.spliterator(), false)
        .map(ManufacturerDto::newInstance)
        .collect(Collectors.toList());
  }

  /**
   * Trims the values, upper-cases the country code, and turns a blank address or email into
   * null.
   */
  public void normalize() {
    code = StringUtils.trim(code);
    name = StringUtils.trim(name);
    countryCode = StringUtils.upperCase(StringUtils.trim(countryCode));
    address = StringUtils.trimToNull(address);
    email = StringUtils.trimToNull(email);
  }
}
