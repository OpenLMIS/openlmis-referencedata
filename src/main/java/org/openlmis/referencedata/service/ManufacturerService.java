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

import java.util.List;
import java.util.stream.Collectors;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ManufacturerCsvModel;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.service.export.ExportableDataService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManufacturerService implements ExportableDataService<ManufacturerCsvModel> {

  @Autowired
  private ManufacturerRepository manufacturerRepository;

  @Autowired
  private TradeItemRepository tradeItemRepository;

  /**
   * Updates the manufacturer from the importer and saves it. The trade items linked to it take its
   * name as their text, so a new name is copied to them.
   *
   * @param manufacturer the stored manufacturer
   * @param importer     the new values
   * @return the saved manufacturer
   */
  @Transactional
  public Manufacturer update(Manufacturer manufacturer, Manufacturer.Importer importer) {
    manufacturer.updateFrom(importer);
    Manufacturer saved = manufacturerRepository.save(manufacturer);
    tradeItemRepository.updateManufacturerName(saved.getId(), saved.getName());
    return saved;
  }

  @Override
  public List<ManufacturerCsvModel> findAllExportableItems() {
    return manufacturerRepository.findAll(Sort.by(Sort.Order.asc("name").ignoreCase()))
        .stream()
        .map(ManufacturerCsvModel::newInstance)
        .collect(Collectors.toList());
  }

  @Override
  public Class<ManufacturerCsvModel> getExportableType() {
    return ManufacturerCsvModel.class;
  }
}
