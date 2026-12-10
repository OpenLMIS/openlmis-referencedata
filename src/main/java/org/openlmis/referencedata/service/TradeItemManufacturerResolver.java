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

import static org.apache.commons.lang3.StringUtils.isNotBlank;

import java.util.UUID;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class TradeItemManufacturerResolver {

  @Autowired
  private ManufacturerRepository manufacturerRepository;

  /**
   * Finds the manufacturer a trade item write refers to: by id, else by code, else by name
   * (ignoring case and surrounding spaces), the first one given. An inactive manufacturer is
   * accepted only when it is the trade item's current one.
   *
   * @return the manufacturer, or null when none of id, code and name is given
   * @throws ValidationMessageException when the manufacturer does not exist or is inactive
   */
  public Manufacturer resolve(UUID id, String code, String name, Manufacturer current) {
    Manufacturer manufacturer;
    if (id != null) {
      manufacturer = manufacturerRepository.findById(id)
          .orElseThrow(() -> new ValidationMessageException(
              TradeItemMessageKeys.ERROR_MANUFACTURER_NOT_FOUND, id));
    } else if (isNotBlank(code)) {
      manufacturer = manufacturerRepository.findByCodeIgnoreCase(code)
          .orElseThrow(() -> new ValidationMessageException(
              TradeItemMessageKeys.ERROR_MANUFACTURER_NOT_FOUND, code));
    } else if (isNotBlank(name)) {
      manufacturer = manufacturerRepository.findByTrimmedName(name)
          .orElseThrow(() -> new ValidationMessageException(
              TradeItemMessageKeys.ERROR_MANUFACTURER_NAME_NOT_REGISTERED, name));
    } else {
      return null;
    }

    if (!manufacturer.isActive() && !isCurrent(manufacturer, current)) {
      throw new ValidationMessageException(
          TradeItemMessageKeys.ERROR_MANUFACTURER_INACTIVE, manufacturer.getCode());
    }
    return manufacturer;
  }

  private boolean isCurrent(Manufacturer manufacturer, Manufacturer current) {
    return current != null && manufacturer.getId().equals(current.getId());
  }
}
