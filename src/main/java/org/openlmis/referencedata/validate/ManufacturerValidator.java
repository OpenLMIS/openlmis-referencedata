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

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.util.messagekeys.ManufacturerMessageKeys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.validation.Errors;

/**
 * Validates a normalized {@link ManufacturerDto}. A DTO without an id is a new manufacturer;
 * a DTO with an id is checked against the stored manufacturer with that id.
 */
@Component
public class ManufacturerValidator implements BaseValidator {

  static final String CODE = "code";
  static final String NAME = "name";
  static final String COUNTRY_CODE = "countryCode";
  static final String EMAIL = "email";

  static final int NAME_MAX_LENGTH = 255;

  // ISO 3166-1 user-assigned code; reserved for manufacturers whose country is not known yet.
  static final String UNKNOWN_COUNTRY = "ZZ";

  private static final Set<String> ISO_COUNTRIES =
      new HashSet<>(Arrays.asList(Locale.getISOCountries()));

  @Autowired
  private ManufacturerRepository repository;

  @Override
  public boolean supports(Class<?> clazz) {
    return ManufacturerDto.class.equals(clazz);
  }

  @Override
  public void validate(Object target, Errors errors) {
    verifyArguments(target, errors, ManufacturerMessageKeys.ERROR_NULL);
    ManufacturerDto dto = (ManufacturerDto) target;

    rejectIfEmptyOrWhitespace(errors, CODE, ManufacturerMessageKeys.ERROR_CODE_REQUIRED);
    rejectIfEmptyOrWhitespace(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_REQUIRED);
    rejectIfEmptyOrWhitespace(errors, COUNTRY_CODE,
        ManufacturerMessageKeys.ERROR_COUNTRY_CODE_REQUIRED);

    if (!errors.hasFieldErrors(CODE)) {
      verifyCodeUnique(dto, errors);
    }
    if (!errors.hasFieldErrors(NAME)) {
      verifyName(dto, errors);
    }
    if (!errors.hasFieldErrors(COUNTRY_CODE)) {
      verifyCountryCode(dto, errors);
    }
    if (dto.getEmail() != null && !EmailFormat.isValid(dto.getEmail())) {
      rejectValue(errors, EMAIL, ManufacturerMessageKeys.ERROR_EMAIL_INVALID);
    }
  }

  private void verifyCodeUnique(ManufacturerDto dto, Errors errors) {
    UUID id = dto.getId();
    boolean duplicated = id == null
        ? repository.existsByCodeIgnoreCase(dto.getCode())
        : repository.existsByCodeIgnoreCaseAndIdIsNot(dto.getCode(), id);

    if (duplicated) {
      rejectValue(errors, CODE, ManufacturerMessageKeys.ERROR_CODE_DUPLICATED);
    }
  }

  private void verifyName(ManufacturerDto dto, Errors errors) {
    if (dto.getName().length() > NAME_MAX_LENGTH) {
      rejectValue(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_TOO_LONG,
          String.valueOf(NAME_MAX_LENGTH));
      return;
    }

    UUID id = dto.getId();
    boolean duplicated = id == null
        ? repository.existsByTrimmedName(dto.getName())
        : repository.existsByTrimmedNameAndIdIsNot(dto.getName(), id);

    if (duplicated) {
      rejectValue(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_DUPLICATED);
    }
  }

  private void verifyCountryCode(ManufacturerDto dto, Errors errors) {
    String countryCode = dto.getCountryCode();

    if (UNKNOWN_COUNTRY.equals(countryCode)) {
      boolean unchanged = Optional.ofNullable(dto.getId())
          .flatMap(repository::findById)
          .map(manufacturer -> UNKNOWN_COUNTRY.equals(manufacturer.getCountryCode()))
          .orElse(false);
      if (!unchanged) {
        rejectValue(errors, COUNTRY_CODE,
            ManufacturerMessageKeys.ERROR_COUNTRY_CODE_UNKNOWN_NOT_ALLOWED);
      }
    } else if (!ISO_COUNTRIES.contains(countryCode)) {
      rejectValue(errors, COUNTRY_CODE, ManufacturerMessageKeys.ERROR_COUNTRY_CODE_INVALID,
          StringUtils.defaultString(countryCode));
    }
  }
}
