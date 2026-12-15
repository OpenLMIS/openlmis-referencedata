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

package org.openlmis.referencedata.service;

import static org.junit.Assert.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ManufacturerCsvModel;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.springframework.data.domain.Sort;

@RunWith(MockitoJUnitRunner.class)
public class ManufacturerServiceTest {

  @Mock
  private ManufacturerRepository repository;

  @Mock
  private TradeItemRepository tradeItemRepository;

  @InjectMocks
  private ManufacturerService service;

  @Test
  public void shouldExportEveryManufacturerSortedByNameIgnoringCase() {
    Manufacturer merck = new ManufacturerDataBuilder()
        .withCode("MERCK")
        .withName("Merck")
        .withCountryCode("US")
        .withActive(false)
        .withAddress("Rahway")
        .withEmail("info@merck.com")
        .build();
    when(repository.findAll(Sort.by(Sort.Order.asc("name").ignoreCase())))
        .thenReturn(Collections.singletonList(merck));

    List<ManufacturerCsvModel> result = service.findAllExportableItems();

    assertEquals(1, result.size());
    ManufacturerCsvModel model = result.get(0);
    assertEquals("MERCK", model.getCode());
    assertEquals("Merck", model.getName());
    assertEquals("US", model.getCountryCode());
    assertEquals(false, model.getActive());
    assertEquals("Rahway", model.getAddress());
    assertEquals("info@merck.com", model.getEmail());
  }

  @Test
  public void shouldExportManufacturerCsvModels() {
    assertEquals(ManufacturerCsvModel.class, service.getExportableType());
  }

  @Test
  public void shouldPropagateNameOnUpdate() {
    Manufacturer manufacturer = new ManufacturerDataBuilder().withName("Merck").build();
    ManufacturerDto importer = new ManufacturerDataBuilder().withName("Merck & Co.").buildAsDto();
    when(repository.save(manufacturer)).thenReturn(manufacturer);

    Manufacturer result = service.update(manufacturer, importer);

    assertEquals("Merck & Co.", result.getName());
    verify(tradeItemRepository).updateManufacturerName(manufacturer.getId(), "Merck & Co.");
  }
}
