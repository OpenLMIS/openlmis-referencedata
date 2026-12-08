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

package org.openlmis.referencedata.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableMap;
import java.util.Collections;
import java.util.Map;
import org.junit.Test;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;

public class ManufacturerTest {

  private static final String VALUE = "value";
  private static final String OLD = "old";
  private static final String NEW = "new";

  @Test
  public void shouldExportValuesItWasCreatedFrom() {
    ManufacturerDto importer = new ManufacturerDataBuilder()
        .withCode("MERCK")
        .withName("Merck")
        .withCountryCode("US")
        .withActive(false)
        .withAddress("Rahway, NJ")
        .withEmail("info@merck.com")
        .withExtraData(ImmutableMap.of("key", VALUE))
        .buildAsDto();

    ManufacturerDto exported = new ManufacturerDto();
    Manufacturer.newInstance(importer).export(exported);

    assertEquals(importer, exported);
  }

  @Test
  public void shouldBeActiveWhenCreatedWithoutActiveFlag() {
    ManufacturerDto importer = new ManufacturerDataBuilder().withActive(null).buildAsDto();

    assertTrue(Manufacturer.newInstance(importer).isActive());
  }

  @Test
  public void shouldKeepActiveFlagWhenUpdatedWithoutIt() {
    Manufacturer manufacturer = new ManufacturerDataBuilder().withActive(false).build();

    manufacturer.updateFrom(new ManufacturerDataBuilder().withActive(null).buildAsDto());

    assertEquals(false, manufacturer.isActive());
  }

  @Test
  public void shouldReplaceExtraDataWhenUpdatedWithIt() {
    Manufacturer manufacturer = new ManufacturerDataBuilder()
        .withExtraData(ImmutableMap.of(OLD, VALUE))
        .build();

    manufacturer.updateFrom(new ManufacturerDataBuilder()
        .withExtraData(ImmutableMap.of(NEW, VALUE))
        .buildAsDto());

    assertEquals(ImmutableMap.of(NEW, VALUE), manufacturer.getExtraData());
  }

  @Test
  public void shouldKeepExtraDataWhenUpdatedWithoutIt() {
    Map<String, Object> extraData = ImmutableMap.of(OLD, VALUE);
    Manufacturer manufacturer = new ManufacturerDataBuilder().withExtraData(extraData).build();

    manufacturer.updateFrom(new ManufacturerDataBuilder().withExtraData(null).buildAsDto());

    assertEquals(extraData, manufacturer.getExtraData());
  }

  @Test
  public void shouldClearExtraDataWhenUpdatedWithEmptyMap() {
    Manufacturer manufacturer = new ManufacturerDataBuilder()
        .withExtraData(ImmutableMap.of(OLD, VALUE))
        .build();

    manufacturer.updateFrom(
        new ManufacturerDataBuilder().withExtraData(Collections.emptyMap()).buildAsDto());

    assertEquals(Collections.emptyMap(), manufacturer.getExtraData());
  }
}
