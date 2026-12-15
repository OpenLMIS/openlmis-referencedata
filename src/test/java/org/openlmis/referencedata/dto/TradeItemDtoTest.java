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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.UUID;
import org.junit.Test;

public class TradeItemDtoTest {

  private final ObjectMapper objectMapper = new ObjectMapper();

  @Test
  public void shouldNotMarkManufacturerPresentWhenKeyAbsent() throws IOException {
    TradeItemDto dto = objectMapper.readValue(
        "{\"manufacturerOfTradeItem\": \"Merck\"}", TradeItemDto.class);

    assertFalse(dto.isManufacturerPresent());
    assertNull(dto.getManufacturer());
  }

  @Test
  public void shouldMarkManufacturerPresentWhenNull() throws IOException {
    TradeItemDto dto = objectMapper.readValue(
        "{\"manufacturer\": null, \"manufacturerOfTradeItem\": \"Merck\"}", TradeItemDto.class);

    assertTrue(dto.isManufacturerPresent());
    assertNull(dto.getManufacturer());
  }

  @Test
  public void shouldMarkManufacturerPresentWhenObject() throws IOException {
    UUID id = UUID.randomUUID();

    TradeItemDto dto = objectMapper.readValue(
        "{\"manufacturer\": {\"id\": \"" + id + "\"}}", TradeItemDto.class);

    assertTrue(dto.isManufacturerPresent());
    assertEquals(id, dto.getManufacturer().getId());
  }

  @Test
  public void shouldNotSerialiseManufacturerPresentFlag() throws IOException {
    TradeItemDto dto = new TradeItemDto();
    dto.setManufacturer(new TradeItemManufacturerDto(UUID.randomUUID(), "MERCK", "Merck"));

    JsonNode json = objectMapper.readTree(objectMapper.writeValueAsString(dto));

    assertTrue(json.has("manufacturer"));
    assertFalse(json.has("manufacturerPresent"));
  }

  @Test
  public void shouldIgnorePresenceFlagInEquals() throws IOException {
    TradeItemDto absent = objectMapper.readValue("{}", TradeItemDto.class);
    TradeItemDto explicitNull = objectMapper.readValue(
        "{\"manufacturer\": null}", TradeItemDto.class);

    assertEquals(absent, explicitNull);
    assertEquals(absent.hashCode(), explicitNull.hashCode());
  }
}
