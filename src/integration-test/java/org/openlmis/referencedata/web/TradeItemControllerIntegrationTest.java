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

package org.openlmis.referencedata.web;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.openlmis.referencedata.domain.RightName.ORDERABLES_MANAGE;
import static org.openlmis.referencedata.dto.TradeItemDto.newInstance;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_CLASSIFICATION_ID_REQUIRED;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_CLASSIFICATION_SYSTEM_DUPLICATED;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_GTIN_INVALID_CHECK_DIGIT;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_GTIN_INVALID_LENGTH;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_MANUFACTURER_REQUIRED;

import guru.nidi.ramltester.junit.RamlMatchers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.openlmis.referencedata.domain.Gtin;
import org.openlmis.referencedata.domain.RightName;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.TradeItemClassificationDto;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.exception.UnauthorizedException;
import org.openlmis.referencedata.service.PageDto;
import org.openlmis.referencedata.util.Message;
import org.openlmis.referencedata.utils.AuditLogHelper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemControllerIntegrationTest extends BaseWebIntegrationTest {

  private static final String RESOURCE_URL = "/api/tradeItems";
  private static final String CID = "cid";
  private static final String GTIN = "gtin";
  private static final String MANUFACTURER_ONE_NAME = "one";
  private static final String GTIN_ONE = "96385074";
  private static final String MANUFACTURER_TWO_NAME = "two";
  private static final String GTIN_TWO = "22222220";
  private static final String GTIN_13 = "5901234123457";
  private static final String PADDED_GTIN_13 = "05901234123457";
  private static final String GTIN_14 = "05890123456786";
  private static final String SYS_1 = "sys1";
  private static final String SYS_1_ID = "sys1Id";
  private static final String NEW_SYS_1_ID = "sys1NewId";
  private static final String SYS_2 = "sys2";
  private static final String SYS_2_ID = "sys2Id";

  @Before
  public void setUp() {
    when(tradeItemRepository.save(any(TradeItem.class))).thenAnswer(new SaveAnswer<TradeItem>());
  }

  @Test
  public void shouldCreateNewTradeItem() {
    mockUserHasRight(ORDERABLES_MANAGE);

    TradeItem tradeItem = generateItem("item", GTIN_14);

    when(tradeItemRepository.save(any(TradeItem.class))).thenAnswer(new SaveAnswer<TradeItem>());

    TradeItemDto object = newInstance(tradeItem);
    TradeItemDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(object)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(TradeItemDto.class);

    assertEquals(object, response);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldUpdateExistingTradeItemInPlace() {
    mockUserHasRight(ORDERABLES_MANAGE);
    TradeItem stored = mockStoredItem();

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_TWO_NAME, GTIN_14));
    object.setId(stored.getId());
    object.setClassifications(singletonList(classification(SYS_1, NEW_SYS_1_ID)));

    TradeItemDto response = putTradeItem(object);

    ArgumentCaptor<TradeItem> saved = ArgumentCaptor.forClass(TradeItem.class);
    verify(tradeItemRepository).save(saved.capture());
    assertSame(stored, saved.getValue());
    assertEquals(MANUFACTURER_TWO_NAME, response.getManufacturerOfTradeItem());
    assertEquals(singletonList(classification(SYS_1, NEW_SYS_1_ID)),
        response.getClassifications());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldKeepClassificationsWhenOmittedOnUpdate() {
    mockUserHasRight(ORDERABLES_MANAGE);
    TradeItem stored = mockStoredItem();

    Map<String, Object> object = new LinkedHashMap<>();
    object.put("id", stored.getId());
    object.put("manufacturerOfTradeItem", MANUFACTURER_ONE_NAME);
    object.put(GTIN, GTIN_14);

    TradeItemDto response = putTradeItem(object);

    assertEquals(asList(classification(SYS_1, SYS_1_ID), classification(SYS_2, SYS_2_ID)),
        response.getClassifications());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldCreateTradeItemWithGivenIdWhenNotStored() {
    mockUserHasRight(ORDERABLES_MANAGE);
    UUID id = UUID.randomUUID();
    when(tradeItemRepository.findById(id)).thenReturn(Optional.empty());

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14));
    object.setId(id);

    TradeItemDto response = putTradeItem(object);

    ArgumentCaptor<TradeItem> saved = ArgumentCaptor.forClass(TradeItem.class);
    verify(tradeItemRepository).save(saved.capture());
    assertEquals(id, saved.getValue().getId());
    assertEquals(object, response);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectDuplicateClassificationSystemOnUpdate() {
    mockUserHasRight(ORDERABLES_MANAGE);
    TradeItem stored = mockStoredItem();

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14));
    object.setId(stored.getId());
    object.setClassifications(asList(classification(SYS_1, SYS_1_ID),
        classification(SYS_1, NEW_SYS_1_ID)));

    checkBadRequestBody(object, ERROR_CLASSIFICATION_SYSTEM_DUPLICATED, RESOURCE_URL);

    verify(tradeItemRepository, never()).save(any(TradeItem.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectBlankClassificationIdOnUpdate() {
    mockUserHasRight(ORDERABLES_MANAGE);
    TradeItem stored = mockStoredItem();

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14));
    object.setId(stored.getId());
    object.setClassifications(singletonList(classification(SYS_1, " ")));

    checkBadRequestBody(object, ERROR_CLASSIFICATION_ID_REQUIRED, RESOURCE_URL);

    verify(tradeItemRepository, never()).save(any(TradeItem.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnBadRequestWhenDatabaseRejectsDuplicateClassificationSystem() {
    mockUserHasRight(ORDERABLES_MANAGE);
    doThrow(new DataIntegrityViolationException("",
        new ConstraintViolationException("", null, "unq_trade_item_classifications_system")))
        .when(tradeItemRepository).save(any(TradeItem.class));

    String messageKey = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14)))
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(400)
        .extract()
        .path(MESSAGE_KEY);

    assertEquals(ERROR_CLASSIFICATION_SYSTEM_DUPLICATED, messageKey);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateIfManufacturerOfTradeItemIsEmpty() {
    mockUserHasRight(ORDERABLES_MANAGE);

    TradeItemDto object = newInstance(new TradeItem("", Collections.emptyList()));

    checkBadRequestBody(object, ERROR_MANUFACTURER_REQUIRED, RESOURCE_URL);
  }

  @Test
  public void shouldRetrieveAllTradeItems() {

    List<TradeItem> items = asList(generateItem(MANUFACTURER_ONE_NAME, GTIN_ONE),
        generateItem(MANUFACTURER_TWO_NAME, GTIN_TWO));

    when(tradeItemRepository.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(items));

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    List<TradeItemDto> expected = newInstance(items);
    checkIfEquals(response, expected);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRetrieveTradeItemsByIds() {

    List<TradeItem> items = asList(generateItem(MANUFACTURER_ONE_NAME, GTIN_ONE),
        generateItem(MANUFACTURER_TWO_NAME, GTIN_TWO));

    when(tradeItemRepository.findAllById(any())).thenReturn(items);

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam("id", UUID.randomUUID().toString())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    List<TradeItemDto> expected = newInstance(items);
    checkIfEquals(response, expected);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRetrieveTradeItemsByPartialMatch() {

    List<TradeItem> items = asList(generateItem(MANUFACTURER_ONE_NAME, GTIN_ONE),
        generateItem(MANUFACTURER_TWO_NAME, GTIN_TWO));

    when(tradeItemRepository.findByClassificationIdLike(CID)).thenReturn(items);

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam("classificationId", CID)
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    List<TradeItemDto> expected = newInstance(items);
    checkIfEquals(response, expected);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRetrieveTradeItemsByFullMatch() {

    List<TradeItem> items = asList(generateItem(MANUFACTURER_ONE_NAME, GTIN_ONE),
        generateItem(MANUFACTURER_TWO_NAME, GTIN_TWO));

    when(tradeItemRepository.findByClassificationId(CID)).thenReturn(items);

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam("classificationId", CID)
        .queryParam("fullMatch", "true")
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    List<TradeItemDto> expected = newInstance(items);
    checkIfEquals(response, expected);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRetrieveTradeItemByGtin() {
    TradeItem item = generateItem(MANUFACTURER_ONE_NAME, GTIN_14);

    when(tradeItemRepository.findByGtin(GTIN_14)).thenReturn(Optional.of(item));

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(GTIN, GTIN_14)
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    checkIfEquals(response, newInstance(Collections.singletonList(item)));

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRetrieveTradeItemByGtinInShorterStructure() {
    TradeItem item = generateItem(MANUFACTURER_ONE_NAME, GTIN_13);

    when(tradeItemRepository.findByGtin(PADDED_GTIN_13)).thenReturn(Optional.of(item));

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(GTIN, GTIN_13)
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    checkIfEquals(response, newInstance(Collections.singletonList(item)));

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnEmptyPageIfGtinIsNotRegistered() {
    when(tradeItemRepository.findByGtin(GTIN_14)).thenReturn(Optional.empty());

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(GTIN, GTIN_14)
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    checkIfEquals(response, Collections.emptyList());

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getByGtinShouldReturnUnauthorizedWithoutAuthorization() {

    restAssured
        .given()
        .queryParam(GTIN, GTIN_14)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(401);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateIfGtinHasInvalidCheckDigit() {
    mockUserHasRight(ORDERABLES_MANAGE);

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14));
    object.setGtin("05890123456787");

    checkBadRequestBody(object, ERROR_GTIN_INVALID_CHECK_DIGIT, RESOURCE_URL);
  }

  @Test
  public void shouldRejectCreateIfGtinHasInvalidLength() {
    mockUserHasRight(ORDERABLES_MANAGE);

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14));
    object.setGtin("963850740");

    checkBadRequestBody(object, ERROR_GTIN_INVALID_LENGTH, RESOURCE_URL);
  }

  @Test
  public void shouldStoreGtinPaddedToFourteenDigits() {
    mockUserHasRight(ORDERABLES_MANAGE);

    TradeItemDto object = newInstance(generateItem(MANUFACTURER_ONE_NAME, GTIN_14));
    object.setGtin(GTIN_13);

    TradeItemDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(object)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(TradeItemDto.class);

    assertEquals(PADDED_GTIN_13, response.getGtin());

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldDenyAccessToUpdate() {
    mockUserHasNoRight(ORDERABLES_MANAGE);

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .body(generateItem("name", null))
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(403);
  }

  @Test
  public void getAllShouldReturnUnauthorizedWithoutAuthorization() {

    restAssured
        .given()
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(401);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getAuditLogShouldReturnNotFoundIfEntityDoesNotExist() {
    doNothing()
        .when(rightService)
        .checkAdminRight(RightName.ORDERABLES_MANAGE);
    given(tradeItemRepository.findById(any(UUID.class))).willReturn(Optional.empty());

    AuditLogHelper.notFound(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getAuditLogShouldReturnUnauthorizedIfUserDoesNotHaveRight() {
    doThrow(new UnauthorizedException(new Message("UNAUTHORIZED")))
        .when(rightService)
        .checkAdminRight(RightName.ORDERABLES_MANAGE);
    given(tradeItemRepository.findById(any(UUID.class))).willReturn(Optional.empty());

    AuditLogHelper.unauthorized(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldGetAuditLog() {
    doNothing()
        .when(rightService)
        .checkAdminRight(RightName.ORDERABLES_MANAGE);
    given(tradeItemRepository.findById(any(UUID.class))).willReturn(
        Optional.of(generateItem("abc", null)));

    AuditLogHelper.ok(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  private TradeItem mockStoredItem() {
    TradeItem stored = generateItem(MANUFACTURER_ONE_NAME, GTIN_14);
    stored.setId(UUID.randomUUID());
    when(tradeItemRepository.findById(stored.getId())).thenReturn(Optional.of(stored));
    return stored;
  }

  private TradeItemDto putTradeItem(Object body) {
    return restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(body)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(TradeItemDto.class);
  }

  private TradeItemClassificationDto classification(String system, String id) {
    TradeItemClassificationDto classification = new TradeItemClassificationDto();
    classification.setClassificationSystem(system);
    classification.setClassificationId(id);
    return classification;
  }

  private TradeItem generateItem(String manufacturer, String gtin) {
    TradeItem tradeItem = new TradeItem(manufacturer, new ArrayList<>());
    tradeItem.assignCommodityType(SYS_1, SYS_1_ID);
    tradeItem.assignCommodityType(SYS_2, SYS_2_ID);
    if (gtin != null) {
      tradeItem.setGtin(new Gtin(gtin));
    }
    return tradeItem;
  }

  private void checkIfEquals(PageDto response, List<TradeItemDto> expected) {
    List pageContent = response.getContent();
    assertEquals(expected.size(), pageContent.size());
    for (int i = 0; i < pageContent.size(); i++) {
      Map<String, String> retrieved = (LinkedHashMap) pageContent.get(i);
      assertEquals(expected.get(i).getManufacturerOfTradeItem(),
          retrieved.get("manufacturerOfTradeItem"));
      String expectedGtin = (expected.get(i).getGtin() == null)
          ? null : expected.get(i).getGtin().toString();
      assertEquals(expectedGtin, retrieved.get(GTIN));
    }
  }
}
