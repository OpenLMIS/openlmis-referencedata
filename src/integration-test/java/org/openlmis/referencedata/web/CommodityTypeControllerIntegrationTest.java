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
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;
import static org.mockito.BDDMockito.given;
import static org.mockito.Matchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.openlmis.referencedata.domain.CommodityType.newInstance;
import static org.openlmis.referencedata.domain.RightName.ORDERABLES_MANAGE;
import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_CLASSIFICATION_ID_REQUIRED;
import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_CLASSIFICATION_SYSTEM_REQUIRED;
import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_INVALID_SORTING_COLUMN;
import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_NAME_REQUIRED;
import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_NOT_FOUND_WITH_ID;
import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_PARENT_IS_SELF;

import guru.nidi.ramltester.junit.RamlMatchers;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.hamcrest.Matchers;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.openlmis.referencedata.domain.CommodityType;
import org.openlmis.referencedata.domain.Orderable;
import org.openlmis.referencedata.domain.RightName;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.CommodityTypeDto;
import org.openlmis.referencedata.exception.UnauthorizedException;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.service.CommodityTypeSearchParams;
import org.openlmis.referencedata.service.PageDto;
import org.openlmis.referencedata.testbuilder.OrderableDataBuilder;
import org.openlmis.referencedata.util.LocalizedMessage;
import org.openlmis.referencedata.util.Message;
import org.openlmis.referencedata.util.Pagination;
import org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys;
import org.openlmis.referencedata.utils.AuditLogHelper;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@SuppressWarnings({"PMD.TooManyMethods"})
public class CommodityTypeControllerIntegrationTest extends BaseWebIntegrationTest {

  private static final String RESOURCE_URL = "/api/commodityTypes";
  private static final String ID_URL = RESOURCE_URL + "/{id}";
  private static final String TRADE_ITEMS_URL = ID_URL + "/tradeItems";
  private static final String CLASSIFICATION_SYS = "cSys";
  private static final String CLASSIFICATION_SYS_ID = "cSysId";
  private static final String NAME = "name";

  private CommodityTypeDto commodityType;
  private UUID commodityTypeId = UUID.randomUUID();

  @Before
  public void setUp() {
    commodityType = new CommodityTypeDto(NAME,
        CLASSIFICATION_SYS, CLASSIFICATION_SYS_ID, null);

    when(commodityTypeRepository.save(any(CommodityType.class))).thenAnswer(new 
        SaveAnswer<CommodityType>());
    when(orderableRepository.save(any(Orderable.class))).thenReturn(
        new OrderableDataBuilder().build());
  }

  @Test
  public void shouldCreateNewCommodityType() {
    mockUserHasRight(ORDERABLES_MANAGE);

    CommodityTypeDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(CommodityTypeDto.class);

    assertEquals(commodityType, response);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateNewCommodityTypeIfNameIsEmpty() {
    mockUserHasRight(ORDERABLES_MANAGE);

    commodityType.setName("");
    String messageKey = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(400)
        .extract()
        .path(MESSAGE_KEY);

    assertThat(messageKey, Matchers.is(equalTo(ERROR_NAME_REQUIRED)));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateNewCommodityTypeIfClassificationSystemIsEmpty() {
    mockUserHasRight(ORDERABLES_MANAGE);

    commodityType.setClassificationSystem("");
    String messageKey = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(400)
        .extract()
        .path(MESSAGE_KEY);

    assertThat(messageKey, Matchers.is(equalTo(ERROR_CLASSIFICATION_SYSTEM_REQUIRED)));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateNewCommodityTypeIfClassificationIdIsEmpty() {
    mockUserHasRight(ORDERABLES_MANAGE);

    commodityType.setClassificationId("");
    String messageKey = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(400)
        .extract()
        .path(MESSAGE_KEY);

    assertThat(messageKey, Matchers.is(equalTo(ERROR_CLASSIFICATION_ID_REQUIRED)));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldUpdateCommodityType() {
    mockUserHasRight(ORDERABLES_MANAGE);
    commodityType.setId(commodityTypeId);

    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));

    CommodityTypeDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(CommodityTypeDto.class);

    assertEquals(commodityType, response);
    assertEquals(commodityType.getId(), response.getId());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectUpdateCommodityTypeIfItIsItsOwnParent() {
    mockUserHasRight(ORDERABLES_MANAGE);
    commodityType = new CommodityTypeDto(NAME, CLASSIFICATION_SYS, CLASSIFICATION_SYS_ID,
        generateParent(commodityTypeId));
    commodityType.setId(commodityTypeId);

    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(generateParent(commodityTypeId))));

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(400)
        .body(MESSAGE_KEY, is(ERROR_PARENT_IS_SELF));

    verify(commodityTypeRepository, never()).save(any(CommodityType.class));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectPutCommodityTypeIfUserHasNoRight() {
    mockUserHasNoRight(ORDERABLES_MANAGE);

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(403);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldSearchCommodityTypes() {
    UUID parentId = UUID.randomUUID();
    List<CommodityType> commodityTypes = Arrays.asList(
        newInstance(commodityType),
        newInstance(new CommodityTypeDto("name2", "csys2", "csysid2", null)));
    when(commodityTypeRepository.search(
        any(CommodityTypeSearchParams.class), any(Pageable.class)))
        .thenReturn(Pagination.getPage(commodityTypes, PageRequest.of(1, 2), 12));

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam("name", NAME)
        .queryParam("classificationSystem", CLASSIFICATION_SYS)
        .queryParam("classificationId", CLASSIFICATION_SYS_ID)
        .queryParam("parentId", parentId)
        .queryParam("page", 1)
        .queryParam("size", 2)
        .queryParam("sort", "parent.name,desc")
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    checkIfEquals(response, CommodityTypeDto.newInstance(commodityTypes));
    assertEquals(12, response.getTotalElements());
    assertEquals(1, response.getNumber());

    ArgumentCaptor<CommodityTypeSearchParams> params =
        ArgumentCaptor.forClass(CommodityTypeSearchParams.class);
    ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
    verify(commodityTypeRepository).search(params.capture(), pageable.capture());
    assertEquals(NAME, params.getValue().getName());
    assertEquals(CLASSIFICATION_SYS, params.getValue().getClassificationSystem());
    assertEquals(CLASSIFICATION_SYS_ID, params.getValue().getClassificationId());
    assertEquals(parentId, params.getValue().getParentId());
    assertEquals(PageRequest.of(1, 2, Sort.by(Sort.Direction.DESC, "parent.name")),
        pageable.getValue());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnBadRequestForInvalidSortProperty() {
    when(commodityTypeRepository.search(
        any(CommodityTypeSearchParams.class), any(Pageable.class)))
        .thenThrow(new ValidationMessageException(ERROR_INVALID_SORTING_COLUMN, "children"));

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam("sort", "children")
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(400)
        .body(MESSAGE_KEY, is(ERROR_INVALID_SORTING_COLUMN));

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void searchShouldReturnUnauthorizedWithoutAuthorization() {
    restAssured
        .given()
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(401);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldGetCommodityTypeWithParent() {
    CommodityTypeDto parent = generateParent(UUID.randomUUID());
    commodityType = new CommodityTypeDto(NAME, CLASSIFICATION_SYS, CLASSIFICATION_SYS_ID, parent);
    commodityType.setId(commodityTypeId);
    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));

    CommodityTypeDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam("id", commodityTypeId)
        .when()
        .get(ID_URL)
        .then()
        .statusCode(200)
        .extract().as(CommodityTypeDto.class);

    assertEquals(commodityType, response);
    assertEquals(commodityTypeId, response.getId());
    assertEquals(parent.getId(), response.getParent().getId());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnNotFoundIfCommodityTypeDoesNotExist() {
    given(commodityTypeRepository.findById(commodityTypeId)).willReturn(Optional.empty());

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam("id", commodityTypeId)
        .when()
        .get(ID_URL)
        .then()
        .statusCode(404)
        .body(MESSAGE_KEY, is(ERROR_NOT_FOUND_WITH_ID));

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getShouldReturnUnauthorizedWithoutAuthorization() {
    restAssured
        .given()
        .pathParam("id", commodityTypeId)
        .when()
        .get(ID_URL)
        .then()
        .statusCode(401);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldUpdateTradeItemAssociations() {
    mockUserHasRight(ORDERABLES_MANAGE);
    commodityType.setId(commodityTypeId);
    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));

    TradeItem tradeItem = mockTradeItem();
    TradeItem anotherTradeItem = mockTradeItem();
    List<UUID> tradeItemIds = asList(tradeItem.getId(), anotherTradeItem.getId());

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam("id", commodityTypeId)
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(tradeItemIds)
        .when()
        .put(TRADE_ITEMS_URL)
        .then()
        .statusCode(200);

    ArgumentCaptor<Set> captor = ArgumentCaptor.forClass(Set.class);
    verify(tradeItemRepository).saveAll(captor.capture());

    Set<TradeItem> itemsToUpdate = captor.getValue();
    assertThat(itemsToUpdate, hasSize(2));
    assertThat(itemsToUpdate, hasItems(tradeItem, anotherTradeItem));
  }

  @Test
  public void shouldRejectUpdateTradeItemAssociationsIfUserHasNoRight() {
    mockUserHasNoRight(ORDERABLES_MANAGE);
    commodityType.setId(commodityTypeId);
    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));

    TradeItem tradeItem = mockTradeItem();
    TradeItem anotherTradeItem = mockTradeItem();
    List<UUID> tradeItemIds = asList(tradeItem.getId(), anotherTradeItem.getId());

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam("id", commodityTypeId)
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(tradeItemIds)
        .when()
        .put(TRADE_ITEMS_URL)
        .then()
        .statusCode(403);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldGetTradeItemAssociations() {

    commodityType.setId(commodityTypeId);
    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));

    TradeItem tradeItem = mockTradeItem();
    TradeItem anotherTradeItem = mockTradeItem();

    given(tradeItemRepository.findByClassificationId(CLASSIFICATION_SYS_ID))
        .willReturn(asList(tradeItem, anotherTradeItem));

    UUID[] response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .pathParam("id", commodityTypeId)
        .when()
        .get(TRADE_ITEMS_URL)
        .then()
        .statusCode(200)
        .extract().as(UUID[].class);
    List<UUID> uuids = asList(response);

    assertEquals(2, uuids.size());
    assertTrue(uuids.contains(tradeItem.getId()));
    assertTrue(uuids.contains(anotherTradeItem.getId()));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getTradeItemsShouldReturnUnauthorizedWithoutAuthorization() {

    restAssured
        .given()
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .pathParam("id", commodityTypeId)
        .when()
        .get(TRADE_ITEMS_URL)
        .then()
        .statusCode(401);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldCreateCommodityTypeWithParent() {
    mockUserHasRight(ORDERABLES_MANAGE);

    UUID parentId = UUID.randomUUID();
    CommodityTypeDto parent = generateParent(parentId);
    commodityType = new CommodityTypeDto(NAME, CLASSIFICATION_SYS, CLASSIFICATION_SYS_ID, parent);

    commodityType.setId(commodityTypeId);
    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));
    given(commodityTypeRepository.findById(parentId)).willReturn(Optional.of(newInstance(parent)));

    CommodityTypeDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(CommodityTypeDto.class);

    assertEquals(commodityType, response);
    assertEquals(commodityType.getParent().getId(), response.getParent().getId());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnBadRequestIfParentNotFound() {
    mockUserHasRight(ORDERABLES_MANAGE);

    UUID parentId = UUID.randomUUID();
    CommodityTypeDto parent = generateParent(parentId);

    commodityType = new CommodityTypeDto(NAME,  CLASSIFICATION_SYS, CLASSIFICATION_SYS_ID, parent);
    commodityType.setId(commodityTypeId);
    given(commodityTypeRepository.findById(commodityTypeId))
        .willReturn(Optional.of(newInstance(commodityType)));

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(commodityType)
        .when()
        .put(RESOURCE_URL)
        .then()
        .statusCode(400)
        .content(LocalizedMessage.MESSAGE_KEY_FIELD,
            is(CommodityTypeMessageKeys.ERROR_PARENT_NOT_FOUND));
  }

  @Test
  public void getAuditLogShouldReturnNotFoundIfEntityDoesNotExist() {
    doNothing()
        .when(rightService)
        .checkAdminRight(RightName.ORDERABLES_MANAGE);
    given(commodityTypeRepository.findById(any(UUID.class))).willReturn(Optional.empty());

    AuditLogHelper.notFound(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getAuditLogShouldReturnUnauthorizedIfUserDoesNotHaveRight() {
    doThrow(new UnauthorizedException(new Message("UNAUTHORIZED")))
        .when(rightService)
        .checkAdminRight(RightName.ORDERABLES_MANAGE);
    given(commodityTypeRepository.findById(any(UUID.class))).willReturn(Optional.empty());

    AuditLogHelper.unauthorized(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldGetAuditLog() {
    doNothing()
        .when(rightService)
        .checkAdminRight(RightName.ORDERABLES_MANAGE);
    given(commodityTypeRepository.findById(any(UUID.class)))
        .willReturn(Optional.of(newInstance(commodityType)));

    AuditLogHelper.ok(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  private CommodityTypeDto generateParent(UUID parentId) {
    CommodityTypeDto parent = new CommodityTypeDto("parentProd", CLASSIFICATION_SYS,
        CLASSIFICATION_SYS_ID, null);
    parent.setId(parentId);
    return parent;
  }

  private TradeItem mockTradeItem() {
    UUID id = UUID.randomUUID();
    TradeItem tradeItem = new TradeItem(null, new ArrayList<>());
    tradeItem.setId(id);
    when(tradeItemRepository.findById(id)).thenReturn(Optional.of(tradeItem));
    return tradeItem;
  }

  private void checkIfEquals(PageDto response, List<CommodityTypeDto> expected) {
    List pageContent = response.getContent();
    assertEquals(expected.size(), pageContent.size());
    for (int i = 0; i < pageContent.size(); i++) {
      Map<String, String> retrieved = (LinkedHashMap) pageContent.get(i);
      assertEquals(expected.get(i).getName(),
          retrieved.get("name"));
      assertEquals(expected.get(i).getClassificationSystem(),
          retrieved.get("classificationSystem"));
      assertEquals(expected.get(i).getClassificationId(),
          retrieved.get("classificationId"));
    }
  }

}
