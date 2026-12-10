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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.openlmis.referencedata.validate.ValidationTestUtils.assertErrorMessage;

import java.util.Optional;
import java.util.UUID;
import org.apache.commons.lang3.StringUtils;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.util.messagekeys.ManufacturerMessageKeys;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;

@RunWith(MockitoJUnitRunner.class)
@SuppressWarnings("PMD.TooManyMethods")
public class ManufacturerValidatorTest {

  private static final String CODE = "code";
  private static final String NAME = "name";
  private static final String COUNTRY_CODE = "countryCode";
  private static final String EMAIL = "email";
  private static final String UNKNOWN_COUNTRY = "ZZ";

  @Mock
  private ManufacturerRepository repository;

  @InjectMocks
  private ManufacturerValidator validator;

  private ManufacturerDto dto;
  private Errors errors;

  @Before
  public void setUp() {
    dto = new ManufacturerDataBuilder()
        .withCode("MERCK")
        .withName("Merck")
        .withCountryCode("US")
        .withEmail("info@merck.com")
        .buildAsDto();
    dto.setId(null);
    errors = new BeanPropertyBindingResult(dto, "manufacturerDto");
  }

  @Test
  public void shouldSupportManufacturerDto() {
    assertTrue(validator.supports(ManufacturerDto.class));
  }

  @Test
  public void shouldNotFindErrorsWhenNewManufacturerIsValid() {
    validator.validate(dto, errors);

    assertEquals(0, errors.getErrorCount());
  }

  @Test
  public void shouldRejectWhenCodeIsBlank() {
    dto.setCode(" ");

    validator.validate(dto, errors);

    assertErrorMessage(errors, CODE, ManufacturerMessageKeys.ERROR_CODE_REQUIRED);
  }

  @Test
  public void shouldRejectWhenNameIsMissing() {
    dto.setName(null);

    validator.validate(dto, errors);

    assertErrorMessage(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_REQUIRED);
  }

  @Test
  public void shouldRejectWhenCountryCodeIsMissing() {
    dto.setCountryCode("");

    validator.validate(dto, errors);

    assertErrorMessage(errors, COUNTRY_CODE, ManufacturerMessageKeys.ERROR_COUNTRY_CODE_REQUIRED);
  }

  @Test
  public void shouldRejectWhenNameIsLongerThan255Characters() {
    dto.setName(StringUtils.repeat('a', 256));

    validator.validate(dto, errors);

    assertErrorMessage(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_TOO_LONG);
  }

  @Test
  public void shouldAcceptNameOf255Characters() {
    dto.setName(StringUtils.repeat('a', 255));

    validator.validate(dto, errors);

    assertEquals(0, errors.getErrorCount());
  }

  @Test
  public void shouldRejectCountryCodeThatIsNotIsoAlpha2() {
    dto.setCountryCode("XX");

    validator.validate(dto, errors);

    assertErrorMessage(errors, COUNTRY_CODE, ManufacturerMessageKeys.ERROR_COUNTRY_CODE_INVALID);
  }

  @Test
  public void shouldRejectAlpha3CountryCode() {
    dto.setCountryCode("FRA");

    validator.validate(dto, errors);

    assertErrorMessage(errors, COUNTRY_CODE, ManufacturerMessageKeys.ERROR_COUNTRY_CODE_INVALID);
  }

  @Test
  public void shouldRejectUnknownCountryOnCreate() {
    dto.setCountryCode(UNKNOWN_COUNTRY);

    validator.validate(dto, errors);

    assertErrorMessage(errors, COUNTRY_CODE,
        ManufacturerMessageKeys.ERROR_COUNTRY_CODE_UNKNOWN_NOT_ALLOWED);
  }

  @Test
  public void shouldAcceptUnknownCountryOnUpdateWhenUnchanged() {
    givenStoredManufacturerWithCountry(UNKNOWN_COUNTRY);
    dto.setCountryCode(UNKNOWN_COUNTRY);

    validator.validate(dto, errors);

    assertEquals(0, errors.getErrorCount());
  }

  @Test
  public void shouldRejectUnknownCountryOnUpdateWhenChanged() {
    givenStoredManufacturerWithCountry("FR");
    dto.setCountryCode(UNKNOWN_COUNTRY);

    validator.validate(dto, errors);

    assertErrorMessage(errors, COUNTRY_CODE,
        ManufacturerMessageKeys.ERROR_COUNTRY_CODE_UNKNOWN_NOT_ALLOWED);
  }

  @Test
  public void shouldRejectMalformedEmail() {
    dto.setEmail("a@b");

    validator.validate(dto, errors);

    assertErrorMessage(errors, EMAIL, ManufacturerMessageKeys.ERROR_EMAIL_INVALID);
  }

  @Test
  public void shouldAcceptMissingEmail() {
    dto.setEmail(null);

    validator.validate(dto, errors);

    assertEquals(0, errors.getErrorCount());
  }

  @Test
  public void shouldRejectCodeUsedByOtherManufacturerOnCreate() {
    when(repository.existsByCodeIgnoreCase(dto.getCode())).thenReturn(true);

    validator.validate(dto, errors);

    assertErrorMessage(errors, CODE, ManufacturerMessageKeys.ERROR_CODE_DUPLICATED);
  }

  @Test
  public void shouldRejectCodeUsedByOtherManufacturerOnUpdate() {
    dto.setId(UUID.randomUUID());
    when(repository.existsByCodeIgnoreCaseAndIdIsNot(dto.getCode(), dto.getId()))
        .thenReturn(true);

    validator.validate(dto, errors);

    assertErrorMessage(errors, CODE, ManufacturerMessageKeys.ERROR_CODE_DUPLICATED);
  }

  @Test
  public void shouldRejectNameUsedByOtherManufacturerOnCreate() {
    when(repository.existsByTrimmedName(dto.getName())).thenReturn(true);

    validator.validate(dto, errors);

    assertErrorMessage(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_DUPLICATED);
  }

  @Test
  public void shouldRejectNameUsedByOtherManufacturerOnUpdate() {
    dto.setId(UUID.randomUUID());
    when(repository.existsByTrimmedNameAndIdIsNot(dto.getName(), dto.getId())).thenReturn(true);

    validator.validate(dto, errors);

    assertErrorMessage(errors, NAME, ManufacturerMessageKeys.ERROR_NAME_DUPLICATED);
  }

  @Test
  public void shouldCheckUniquenessAgainstOtherManufacturersOnUpdate() {
    dto.setId(UUID.randomUUID());

    validator.validate(dto, errors);

    assertEquals(0, errors.getErrorCount());
    verify(repository).existsByCodeIgnoreCaseAndIdIsNot(dto.getCode(), dto.getId());
    verify(repository).existsByTrimmedNameAndIdIsNot(dto.getName(), dto.getId());
  }

  private void givenStoredManufacturerWithCountry(String countryCode) {
    dto.setId(UUID.randomUUID());
    Manufacturer stored = new ManufacturerDataBuilder().withCountryCode(countryCode).build();
    when(repository.findById(dto.getId())).thenReturn(Optional.of(stored));
  }
}
