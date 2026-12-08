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

package org.openlmis.referencedata.testbuilder;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ManufacturerDto;

public class ManufacturerDataBuilder {

  private static int instanceNumber = 0;

  private UUID id;
  private String code;
  private String name;
  private String countryCode;
  private Boolean active;
  private String address;
  private String email;
  private Map<String, Object> extraData;

  /**
   * Returns instance of {@link ManufacturerDataBuilder} with sample data.
   */
  public ManufacturerDataBuilder() {
    instanceNumber++;

    id = UUID.randomUUID();
    code = "MAN" + instanceNumber;
    name = "Manufacturer " + instanceNumber;
    countryCode = "FR";
    active = true;
    extraData = new HashMap<>();
  }

  public ManufacturerDataBuilder withCode(String code) {
    this.code = code;
    return this;
  }

  public ManufacturerDataBuilder withName(String name) {
    this.name = name;
    return this;
  }

  public ManufacturerDataBuilder withCountryCode(String countryCode) {
    this.countryCode = countryCode;
    return this;
  }

  public ManufacturerDataBuilder withActive(Boolean active) {
    this.active = active;
    return this;
  }

  public ManufacturerDataBuilder withAddress(String address) {
    this.address = address;
    return this;
  }

  public ManufacturerDataBuilder withEmail(String email) {
    this.email = email;
    return this;
  }

  public ManufacturerDataBuilder withExtraData(Map<String, Object> extraData) {
    this.extraData = extraData;
    return this;
  }

  /**
   * Builds instance of {@link ManufacturerDto} with set id.
   */
  public ManufacturerDto buildAsDto() {
    return new ManufacturerDto(id, code, name, countryCode, active, address, email, extraData);
  }

  /**
   * Builds instance of {@link Manufacturer} with empty id.
   */
  public Manufacturer buildAsNew() {
    Manufacturer manufacturer = build();
    manufacturer.setId(null);
    return manufacturer;
  }

  /**
   * Builds instance of {@link Manufacturer} with set id.
   */
  public Manufacturer build() {
    return Manufacturer.newInstance(buildAsDto());
  }
}
