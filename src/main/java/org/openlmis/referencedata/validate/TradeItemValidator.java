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

package org.openlmis.referencedata.validate;

import static org.apache.commons.lang3.StringUtils.isBlank;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.openlmis.referencedata.dto.TradeItemClassificationDto;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;
import org.springframework.validation.ValidationUtils;
import org.springframework.validation.Validator;

/**
 * A validator for {@link TradeItemDto} object.
 */
@Component
public class TradeItemValidator implements BaseValidator {

  static final String MANUFACTURER_OF_TRADE_ITEM = "manufacturerOfTradeItem";
  static final String CLASSIFICATIONS = "classifications";

  /**
   * Checks if the given class definition is supported.
   *
   * @param clazz the {@link Class} that this {@link Validator} is being asked if it can {@link
   *              #validate(Object, Errors) validate}
   * @return true if {@code clazz} is equal to {@link TradeItemDto} class definition.
   *     Otherwise false.
   */
  @Override
  public boolean supports(Class<?> clazz) {
    return TradeItemDto.class.equals(clazz);
  }

  /**
   * Validates the {@code target} object, which must be an instance of {@link TradeItemDto} class.
   *
   * @param target the object that is to be validated (never {@code null})
   * @param errors contextual state about the validation process (never {@code null})
   * @see ValidationUtils
   */
  @Override
  public void validate(Object target, Errors errors) {
    verifyArguments(target, errors, TradeItemMessageKeys.ERROR_NULL);

    rejectIfEmptyOrWhitespace(errors, MANUFACTURER_OF_TRADE_ITEM,
        TradeItemMessageKeys.ERROR_MANUFACTURER_REQUIRED);

    List<TradeItemClassificationDto> classifications =
        ((TradeItemDto) target).getClassifications();
    if (classifications != null) {
      validateClassifications(errors, classifications);
    }
  }

  private void validateClassifications(Errors errors,
      List<TradeItemClassificationDto> classifications) {
    Set<String> systems = new HashSet<>();
    for (TradeItemClassificationDto classification : classifications) {
      if (classification == null || isBlank(classification.getClassificationSystem())) {
        rejectValue(errors, CLASSIFICATIONS,
            TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_REQUIRED);
        return;
      }
      if (isBlank(classification.getClassificationId())) {
        rejectValue(errors, CLASSIFICATIONS,
            TradeItemMessageKeys.ERROR_CLASSIFICATION_ID_REQUIRED);
        return;
      }
      if (!systems.add(classification.getClassificationSystem())) {
        rejectValue(errors, CLASSIFICATIONS,
            TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_DUPLICATED);
        return;
      }
    }
  }
}
