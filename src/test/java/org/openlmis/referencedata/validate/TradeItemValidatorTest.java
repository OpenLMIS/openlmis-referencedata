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

import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertThat;
import static org.openlmis.referencedata.validate.TradeItemValidator.CLASSIFICATIONS;
import static org.openlmis.referencedata.validate.TradeItemValidator.MANUFACTURER_OF_TRADE_ITEM;
import static org.openlmis.referencedata.validate.ValidationTestUtils.assertErrorMessage;

import java.util.ArrayList;
import java.util.Arrays;
import org.junit.Before;
import org.junit.Test;
import org.openlmis.referencedata.dto.TradeItemClassificationDto;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;
import org.springframework.validation.Validator;

@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemValidatorTest {

  private static final String SYSTEM = "UNSPSC";
  private static final String CLASSIFICATION_ID = "51201647";

  private Validator validator = new TradeItemValidator();

  private TradeItemDto tradeItemDto;
  private Errors errors;

  @Before
  public void setUp() {
    tradeItemDto = new TradeItemDto();
    tradeItemDto.setManufacturerOfTradeItem("Acme");
    setClassifications(classification(SYSTEM, CLASSIFICATION_ID),
        classification("GS1", "10000000"));

    errors = new BeanPropertyBindingResult(tradeItemDto, "tradeItemDto");
  }

  @Test
  public void shouldNotFindErrors() {
    validator.validate(tradeItemDto, errors);

    assertThat(errors.getErrorCount(), is(equalTo(0)));
  }

  @Test
  public void shouldNotFindErrorsWhenClassificationsAreNull() {
    tradeItemDto.setClassifications(null);

    validator.validate(tradeItemDto, errors);

    assertThat(errors.getErrorCount(), is(equalTo(0)));
  }

  @Test
  public void shouldRejectWhenManufacturerIsEmpty() {
    tradeItemDto.setManufacturerOfTradeItem("");

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, MANUFACTURER_OF_TRADE_ITEM,
        TradeItemMessageKeys.ERROR_MANUFACTURER_REQUIRED);
  }

  @Test
  public void shouldRejectDuplicateClassificationSystem() {
    setClassifications(classification(SYSTEM, CLASSIFICATION_ID),
        classification(SYSTEM, "51201616"));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_DUPLICATED);
  }

  @Test
  public void shouldRejectWhenClassificationSystemIsNull() {
    setClassifications(classification(null, CLASSIFICATION_ID));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_REQUIRED);
  }

  @Test
  public void shouldRejectWhenClassificationSystemIsEmpty() {
    setClassifications(classification("", CLASSIFICATION_ID));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_REQUIRED);
  }

  @Test
  public void shouldRejectWhenClassificationSystemIsWhitespace() {
    setClassifications(classification(" ", CLASSIFICATION_ID));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_REQUIRED);
  }

  @Test
  public void shouldRejectWhenClassificationIdIsNull() {
    setClassifications(classification(SYSTEM, null));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_ID_REQUIRED);
  }

  @Test
  public void shouldRejectWhenClassificationIdIsEmpty() {
    setClassifications(classification(SYSTEM, ""));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_ID_REQUIRED);
  }

  @Test
  public void shouldRejectWhenClassificationIdIsWhitespace() {
    setClassifications(classification(SYSTEM, " "));

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_ID_REQUIRED);
  }

  @Test
  public void shouldRejectWhenClassificationIsNull() {
    setClassifications((TradeItemClassificationDto) null);

    validator.validate(tradeItemDto, errors);

    assertErrorMessage(errors, CLASSIFICATIONS,
        TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_REQUIRED);
  }

  private void setClassifications(TradeItemClassificationDto... classifications) {
    tradeItemDto.setClassifications(new ArrayList<>(Arrays.asList(classifications)));
  }

  private TradeItemClassificationDto classification(String system, String id) {
    TradeItemClassificationDto classification = new TradeItemClassificationDto();
    classification.setClassificationSystem(system);
    classification.setClassificationId(id);
    return classification;
  }
}
