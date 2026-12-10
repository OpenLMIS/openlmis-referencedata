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

import static org.hamcrest.Matchers.equalTo;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.openlmis.referencedata.domain.RightName.MANUFACTURERS_MANAGE;

import com.jayway.restassured.response.ValidatableResponse;
import guru.nidi.ramltester.junit.RamlMatchers;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.service.ManufacturerSearchParams;
import org.openlmis.referencedata.service.PageDto;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.util.Pagination;
import org.openlmis.referencedata.util.messagekeys.ManufacturerMessageKeys;
import org.openlmis.referencedata.utils.AuditLogHelper;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

@SuppressWarnings("PMD.TooManyMethods")
public class ManufacturerControllerIntegrationTest extends BaseWebIntegrationTest {

  private static final String RESOURCE_URL = "/api/manufacturers";
  private static final String ID_URL = RESOURCE_URL + "/{id}";
  private static final String ID = "id";
  private static final String UNKNOWN_COUNTRY = "ZZ";
  private static final String NEW_NAME = "Merck & Co.";

  private Manufacturer manufacturer;
  private ManufacturerDto manufacturerDto;

  @Before
  public void setUp() {
    manufacturer = new ManufacturerDataBuilder()
        .withCode("MERCK")
        .withName("Merck")
        .withCountryCode("US")
        .withEmail("info@merck.com")
        .build();
    manufacturerDto = ManufacturerDto.newInstance(manufacturer);
    given(manufacturerRepository.save(any(Manufacturer.class)))
        .willAnswer(new SaveAnswer<Manufacturer>());
  }

  @Test
  public void shouldCreateManufacturer() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    manufacturerDto.setCountryCode(" us ");

    ManufacturerDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(manufacturerDto)
        .when()
        .post(RESOURCE_URL)
        .then()
        .statusCode(201)
        .extract().as(ManufacturerDto.class);

    assertNotEquals(manufacturer.getId(), response.getId());
    assertEquals(manufacturer.getCode(), response.getCode());
    assertEquals(manufacturer.getName(), response.getName());
    assertEquals("US", response.getCountryCode());
    assertEquals(true, response.getActive());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateIfUserHasNoRight() {
    mockUserHasNoRight(MANUFACTURERS_MANAGE);

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(manufacturerDto)
        .when()
        .post(RESOURCE_URL)
        .then()
        .statusCode(403);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectCreateIfCountryCodeIsInvalid() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    manufacturerDto.setCountryCode("XX");

    String messageKey = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(manufacturerDto)
        .when()
        .post(RESOURCE_URL)
        .then()
        .statusCode(400)
        .extract()
        .path(MESSAGE_KEY);

    assertThat(messageKey, equalTo(ManufacturerMessageKeys.ERROR_COUNTRY_CODE_INVALID));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnDuplicatedCodeMessageWhenCodeIndexIsViolated() {
    assertCreateRejectedByIndex("unq_manufacturer_code",
        ManufacturerMessageKeys.ERROR_CODE_DUPLICATED);
  }

  @Test
  public void shouldReturnDuplicatedNameMessageWhenNameIndexIsViolated() {
    assertCreateRejectedByIndex("unq_manufacturer_name",
        ManufacturerMessageKeys.ERROR_NAME_DUPLICATED);
  }

  @Test
  public void shouldUpdateManufacturer() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(manufacturer.getId()))
        .willReturn(Optional.of(manufacturer));
    manufacturerDto.setName(NEW_NAME);
    manufacturerDto.setId(UUID.randomUUID());

    ManufacturerDto response = putManufacturer(manufacturer.getId(), 200)
        .extract().as(ManufacturerDto.class);

    assertEquals(manufacturer.getId(), response.getId());
    assertEquals(NEW_NAME, response.getName());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRenameLinkedTradeItemsOnUpdate() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(manufacturer.getId()))
        .willReturn(Optional.of(manufacturer));
    manufacturerDto.setName(NEW_NAME);

    putManufacturer(manufacturer.getId(), 200);

    verify(tradeItemRepository).updateManufacturerName(manufacturer.getId(), NEW_NAME);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldKeepUnknownCountryOnUpdate() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    manufacturer.setCountryCode(UNKNOWN_COUNTRY);
    given(manufacturerRepository.findById(manufacturer.getId()))
        .willReturn(Optional.of(manufacturer));
    manufacturerDto.setCountryCode(UNKNOWN_COUNTRY);
    manufacturerDto.setName(NEW_NAME);

    ManufacturerDto response = putManufacturer(manufacturer.getId(), 200)
        .extract().as(ManufacturerDto.class);

    assertEquals(UNKNOWN_COUNTRY, response.getCountryCode());
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectUnknownCountryOnUpdateWhenChanged() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(manufacturer.getId()))
        .willReturn(Optional.of(manufacturer));
    manufacturerDto.setCountryCode(UNKNOWN_COUNTRY);

    String messageKey = putManufacturer(manufacturer.getId(), 400)
        .extract()
        .path(MESSAGE_KEY);

    assertThat(messageKey,
        equalTo(ManufacturerMessageKeys.ERROR_COUNTRY_CODE_UNKNOWN_NOT_ALLOWED));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnNotFoundOnUpdateOfMissingManufacturer() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(manufacturer.getId())).willReturn(Optional.empty());

    putManufacturer(manufacturer.getId(), 404);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldRejectUpdateIfUserHasNoRight() {
    mockUserHasNoRight(MANUFACTURERS_MANAGE);

    putManufacturer(manufacturer.getId(), 403);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldSearchManufacturers() {
    List<Manufacturer> manufacturers = Arrays.asList(
        manufacturer, new ManufacturerDataBuilder().build());
    given(manufacturerRepository.search(any(ManufacturerSearchParams.class), any(Pageable.class)))
        .willReturn(Pagination.getPage(manufacturers, PageRequest.of(0, 10)));

    PageDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .queryParam(ID, manufacturer.getId())
        .queryParam("code", "MERCK")
        .queryParam("name", "mer")
        .queryParam("countryCode", "US")
        .queryParam("active", true)
        .queryParam("page", 0)
        .queryParam("size", 10)
        .when()
        .get(RESOURCE_URL)
        .then()
        .statusCode(200)
        .extract().as(PageDto.class);

    assertEquals(2, response.getContent().size());

    ArgumentCaptor<ManufacturerSearchParams> params =
        ArgumentCaptor.forClass(ManufacturerSearchParams.class);
    verify(manufacturerRepository).search(params.capture(), any(Pageable.class));
    assertEquals(manufacturer.getId(), params.getValue().getId().iterator().next());
    assertEquals("MERCK", params.getValue().getCode());
    assertEquals("mer", params.getValue().getName());
    assertEquals("US", params.getValue().getCountryCode());
    assertEquals(true, params.getValue().getActive());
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
  public void shouldGetManufacturer() {
    given(manufacturerRepository.findById(manufacturer.getId()))
        .willReturn(Optional.of(manufacturer));

    ManufacturerDto response = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam(ID, manufacturer.getId())
        .when()
        .get(ID_URL)
        .then()
        .statusCode(200)
        .extract().as(ManufacturerDto.class);

    assertEquals(manufacturerDto, response);
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldReturnNotFoundIfManufacturerDoesNotExist() {
    given(manufacturerRepository.findById(manufacturer.getId())).willReturn(Optional.empty());

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam(ID, manufacturer.getId())
        .when()
        .get(ID_URL)
        .then()
        .statusCode(404);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getShouldReturnUnauthorizedWithoutAuthorization() {
    restAssured
        .given()
        .pathParam(ID, manufacturer.getId())
        .when()
        .get(ID_URL)
        .then()
        .statusCode(401);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldNotAllowDelete() {
    mockUserHasRight(MANUFACTURERS_MANAGE);

    restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .pathParam(ID, manufacturer.getId())
        .when()
        .delete(ID_URL)
        .then()
        .statusCode(405);
  }

  @Test
  public void getAuditLogShouldReturnNotFoundIfEntityDoesNotExist() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(any(UUID.class))).willReturn(Optional.empty());

    AuditLogHelper.notFound(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void getAuditLogShouldReturnUnauthorizedIfUserDoesNotHaveRight() {
    mockUserHasNoRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(any(UUID.class)))
        .willReturn(Optional.of(manufacturer));

    AuditLogHelper.unauthorized(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  @Test
  public void shouldGetAuditLog() {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.findById(any(UUID.class)))
        .willReturn(Optional.of(manufacturer));

    AuditLogHelper.ok(restAssured, getTokenHeader(), RESOURCE_URL);

    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  private void assertCreateRejectedByIndex(String constraintName, String expectedMessageKey) {
    mockUserHasRight(MANUFACTURERS_MANAGE);
    given(manufacturerRepository.save(any(Manufacturer.class)))
        .willThrow(new DataIntegrityViolationException("",
            new ConstraintViolationException("", null, constraintName)));

    String messageKey = restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .body(manufacturerDto)
        .when()
        .post(RESOURCE_URL)
        .then()
        .statusCode(400)
        .extract()
        .path(MESSAGE_KEY);

    assertThat(messageKey, equalTo(expectedMessageKey));
    assertThat(RAML_ASSERT_MESSAGE, restAssured.getLastReport(), RamlMatchers.hasNoViolations());
  }

  private ValidatableResponse putManufacturer(UUID id, int status) {
    return restAssured
        .given()
        .header(HttpHeaders.AUTHORIZATION, getTokenHeader())
        .contentType(MediaType.APPLICATION_JSON_VALUE)
        .pathParam(ID, id)
        .body(manufacturerDto)
        .when()
        .put(ID_URL)
        .then()
        .statusCode(status);
  }
}
