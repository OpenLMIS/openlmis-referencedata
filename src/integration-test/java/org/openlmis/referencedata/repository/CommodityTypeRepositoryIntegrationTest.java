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

package org.openlmis.referencedata.repository;

import static java.util.Arrays.asList;
import static java.util.Collections.singletonList;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.empty;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableSet;
import java.util.List;
import java.util.UUID;
import javax.persistence.EntityManager;
import org.hibernate.Hibernate;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.Test;
import org.openlmis.referencedata.domain.CommodityType;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.service.CommodityTypeSearchParams;
import org.openlmis.referencedata.testbuilder.CommodityTypeDataBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.repository.CrudRepository;

@SuppressWarnings({"PMD.TooManyMethods"})
public class CommodityTypeRepositoryIntegrationTest extends
    BaseCrudRepositoryIntegrationTest<CommodityType> {

  private static final String CLASSIFICATION_ID = "cId";
  private static final String CLASSIFICATION_SYSTEM = "cSys";
  private static final String UNSPSC = "UNSPSC";
  private static final String NAME = "name";
  private static final String BCG = "BCG";
  private static final String PARENT_NAME = "parent.name";

  private final Pageable pageable = PageRequest.of(0, 10);

  @Autowired
  private CommodityTypeRepository repository;

  @Autowired
  private EntityManager entityManager;

  @Override
  CrudRepository<CommodityType, UUID> getRepository() {
    return repository;
  }

  @Override
  CommodityType generateInstance() {
    return new CommodityTypeDataBuilder()
        .withClassificationSystem(CLASSIFICATION_SYSTEM)
        .withClassificationId(CLASSIFICATION_ID)
        .buildAsNew();
  }

  @Test
  public void shouldSaveWithParent() {
    CommodityType commodityType = generateInstance();
    CommodityType child = generateInstance();
    CommodityType grandChild1 = generateInstance();
    CommodityType grandChild2 = generateInstance();

    child.assignParent(commodityType);
    grandChild1.assignParent(child);
    grandChild2.assignParent(child);

    repository.saveAll(asList(commodityType, child, grandChild1, grandChild2));

    commodityType = repository.findById(commodityType.getId()).orElse(null);
    child = repository.findById(child.getId()).orElse(null);
    grandChild1 = repository.findById(grandChild1.getId()).orElse(null);
    grandChild2 = repository.findById(grandChild2.getId()).orElse(null);

    assertNull(commodityType.getParent());
    assertEquals(singletonList(child), commodityType.getChildren());
    assertEquals(commodityType, child.getParent());
    assertEquals(asList(grandChild1, grandChild2), child.getChildren());
    assertEquals(child, grandChild1.getParent());
    assertEquals(child, grandChild2.getParent());
    assertThat(grandChild1.getChildren(), empty());
    assertThat(grandChild2.getChildren(), empty());
  }

  @Test
  public void shouldNotAllowDuplicatedClassification() {
    CommodityTypeDataBuilder builder = new CommodityTypeDataBuilder()
        .withClassificationSystem(CLASSIFICATION_SYSTEM)
        .withClassificationId(CLASSIFICATION_ID);
    repository.save(builder.buildAsNew());
    repository.save(builder.buildAsNew());

    // RefDataErrorHandling finds the error message by this constraint name
    assertThatThrownBy(() -> entityManager.flush())
        .hasCauseInstanceOf(ConstraintViolationException.class)
        .satisfies(ex -> assertEquals("commodity_types_classificationsystem_classificationid_key",
            ((ConstraintViolationException) ex.getCause()).getConstraintName()));
  }

  @Test
  public void shouldFindCommodityTypeByClassificationIdAndSystem() {
    assertFalse(repository.findByClassificationIdAndClassificationSystem(CLASSIFICATION_ID,
        CLASSIFICATION_SYSTEM).isPresent());

    CommodityType commodityType = generateInstance();
    commodityType = repository.save(commodityType);

    assertTrue(repository.findByClassificationIdAndClassificationSystem(CLASSIFICATION_ID,
        CLASSIFICATION_SYSTEM).isPresent());
    assertEquals(commodityType, repository.findByClassificationIdAndClassificationSystem(
        CLASSIFICATION_ID, CLASSIFICATION_SYSTEM).get());
  }

  @Test
  public void shouldSearchByPartOfNameIgnoringCaseAndSurroundingSpaces() {
    CommodityType measles = save("Measles", "m1", null);
    save(BCG, "b1", null);

    assertEquals(singletonList(measles), search(params(" MEAS ", null, null, null)));
  }

  @Test
  public void shouldTreatWildcardsInFiltersAsPlainText() {
    CommodityType percent = save("Dextrose 5%", "a_1", null);
    save("Dextrose 50", "ab1", null);

    assertEquals(singletonList(percent), search(params("5%", null, null, null)));
    assertEquals(singletonList(percent), search(params(null, null, "a_1", null)));
    assertThat(search(params("\\", null, null, null)), empty());
  }

  @Test
  public void shouldSearchByPartOfClassificationIdIgnoringCase() {
    CommodityType bcg = save(BCG, "512A", null);
    save("Syringe", "421", null);

    assertEquals(singletonList(bcg), search(params(null, null, "12a", null)));
  }

  @Test
  public void shouldSearchByWholeClassificationSystemIgnoringCase() {
    CommodityType bcg = save(BCG, "1", null);
    repository.save(generateInstance());

    assertEquals(singletonList(bcg), search(params(null, "unspsc", null, null)));
    assertThat(search(params(null, "unsp", null, null)), empty());
  }

  @Test
  public void shouldSearchForDirectChildrenOfParent() {
    CommodityType vaccines = save("Vaccines", "1", null);
    CommodityType bcg = save(BCG, "2", vaccines);
    save("BCG 10 doses", "3", bcg);

    assertEquals(singletonList(bcg), search(params(null, null, null, vaccines.getId())));
  }

  @Test
  public void shouldCombineFilters() {
    CommodityType vaccines = save("Vaccines", "1", null);
    CommodityType bcg = save(BCG, "21", vaccines);
    save("BCG other", "22", null);
    save("Polio", "211", vaccines);

    assertEquals(singletonList(bcg),
        search(params("bcg", UNSPSC, "2", vaccines.getId())));
  }

  @Test
  public void shouldSortByNameIgnoringCaseByDefault() {
    CommodityType syringe = save("Syringe", "1", null);
    CommodityType measles = save("measles", "2", null);
    CommodityType bcg = save(BCG, "3", null);

    assertEquals(asList(bcg, measles, syringe), search(new CommodityTypeSearchParams()));
  }

  @Test
  public void shouldSortByGivenProperties() {
    CommodityType gloves = save("Gloves", "9", null);
    CommodityType vaccines = save("vaccines", "8", null);
    CommodityType bcg = save(BCG, "7", vaccines);
    CommodityType nitrile = save("Nitrile", "6", gloves);

    assertEquals(asList(nitrile, bcg, vaccines, gloves),
        searchSorted(Sort.by("classificationId")));
    assertEquals(asList(vaccines, nitrile, gloves, bcg),
        searchSorted(Sort.by(Sort.Direction.DESC, NAME)));
    assertEquals(asList(nitrile, bcg, gloves, vaccines), searchSorted(Sort.by(PARENT_NAME)));
    assertEquals(asList(vaccines, nitrile, gloves, bcg), searchSorted(
        Sort.by("classificationSystem").and(Sort.by(Sort.Direction.DESC, NAME))));
  }

  @Test(expected = ValidationMessageException.class)
  public void shouldRejectUnknownSortProperty() {
    searchSorted(Sort.by("children.name"));
  }

  @Test
  public void shouldPageAndCountWithoutOverlapWhenNamesRepeat() {
    final CommodityType first = save("Same", "1", null);
    final CommodityType second = save("Same", "2", null);
    final CommodityType third = save("Same", "3", null);

    Page<CommodityType> page0 = repository.search(
        new CommodityTypeSearchParams(), PageRequest.of(0, 2));
    Page<CommodityType> page1 = repository.search(
        new CommodityTypeSearchParams(), PageRequest.of(1, 2));

    assertEquals(3, page0.getTotalElements());
    assertEquals(2, page0.getContent().size());
    assertEquals(1, page1.getContent().size());
    // equals compares names only, so the pages are compared by id
    assertEquals(
        ImmutableSet.of(first.getId(), second.getId(), third.getId()),
        ImmutableSet.of(page0.getContent().get(0).getId(), page0.getContent().get(1).getId(),
            page1.getContent().get(0).getId()));
  }

  @Test
  public void shouldLoadParentWithCommodityType() {
    CommodityType vaccines = save("Vaccines", "1", null);
    save(BCG, "2", vaccines);
    entityManager.flush();
    entityManager.clear();

    CommodityType found = search(params(BCG, null, null, null)).get(0);

    assertTrue(Hibernate.isInitialized(found.getParent()));
    assertEquals(vaccines.getId(), found.getParent().getId());
    assertFalse(Hibernate.isInitialized(found.getChildren()));
  }

  private List<CommodityType> search(CommodityTypeSearchParams params) {
    return repository.search(params, pageable).getContent();
  }

  private List<CommodityType> searchSorted(Sort sort) {
    return repository.search(new CommodityTypeSearchParams(), PageRequest.of(0, 10, sort))
        .getContent();
  }

  private CommodityTypeSearchParams params(String name, String classificationSystem,
      String classificationId, UUID parentId) {
    return new CommodityTypeSearchParams(name, classificationSystem, classificationId, parentId);
  }

  private CommodityType save(String name, String classificationId, CommodityType parent) {
    return repository.save(new CommodityTypeDataBuilder()
        .withName(name)
        .withClassificationSystem(UNSPSC)
        .withClassificationId(classificationId)
        .withParent(parent)
        .buildAsNew());
  }
}
