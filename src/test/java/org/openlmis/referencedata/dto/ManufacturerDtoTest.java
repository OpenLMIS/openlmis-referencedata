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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;

public class ManufacturerDtoTest {

  @Test
  public void shouldTrimCodeAndName() {
    ManufacturerDto dto = new ManufacturerDataBuilder()
        .withCode(" MERCK ")
        .withName(" Merck ")
        .buildAsDto();

    dto.normalize();

    assertEquals("MERCK", dto.getCode());
    assertEquals("Merck", dto.getName());
  }

  @Test
  public void shouldTrimAndUpperCaseCountryCode() {
    ManufacturerDto dto = new ManufacturerDataBuilder().withCountryCode(" fr ").buildAsDto();

    dto.normalize();

    assertEquals("FR", dto.getCountryCode());
  }

  @Test
  public void shouldTurnBlankAddressAndEmailIntoNull() {
    ManufacturerDto dto = new ManufacturerDataBuilder()
        .withAddress(" ")
        .withEmail("")
        .buildAsDto();

    dto.normalize();

    assertNull(dto.getAddress());
    assertNull(dto.getEmail());
  }

  @Test
  public void shouldTrimEmail() {
    ManufacturerDto dto = new ManufacturerDataBuilder().withEmail(" info@merck.com ").buildAsDto();

    dto.normalize();

    assertEquals("info@merck.com", dto.getEmail());
  }

  @Test
  public void shouldLeaveMissingValuesMissing() {
    ManufacturerDto dto = new ManufacturerDto();

    dto.normalize();

    assertNull(dto.getCode());
    assertNull(dto.getName());
    assertNull(dto.getCountryCode());
  }
}
