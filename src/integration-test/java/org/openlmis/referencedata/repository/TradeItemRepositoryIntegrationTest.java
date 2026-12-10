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
import static java.util.Collections.singleton;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyIterable;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.iterableWithSize;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.Sets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import javax.persistence.EntityManager;
import org.junit.Test;
import org.openlmis.referencedata.domain.Gtin;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.domain.TradeItemClassification;
import org.openlmis.referencedata.dto.TradeItemClassificationDto;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.testbuilder.TradeItemDataBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.repository.CrudRepository;

@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemRepositoryIntegrationTest extends
    BaseCrudRepositoryIntegrationTest<TradeItem> {

  private static final String GTIN_8 = "96385074";
  private static final String GTIN_13 = "5901234123457";
  private static final String PADDED_GTIN_13 = "05901234123457";
  private static final String GTIN_14 = "05890123456786";
  private static final String LEGACY_GTIN = "123456789";
  private static final String CLASS_SYS_1 = "classSys1";
  private static final String CLASS_ID_1 = "MDV1";
  private static final String CID_1 = "CID1";
  private static final String NEW_MERCK_NAME = "Merck & Co.";
  private static final String NEW_CLASS_ID = "MDV9";

  private TradeItem tradeItem1;
  private TradeItem tradeItem2;
  private TradeItem tradeItem3;

  @Autowired
  private TradeItemRepository repository;

  @Autowired
  private EntityManager entityManager;

  @Autowired
  private ManufacturerRepository manufacturerRepository;

  @Override
  CrudRepository<TradeItem, UUID> getRepository() {
    return repository;
  }

  @Override
  TradeItem generateInstance() {
    TradeItem tradeItem = new TradeItemDataBuilder().buildAsNew();

    tradeItem.assignCommodityType("classSys1", CLASS_ID_1);
    tradeItem.assignCommodityType("classSys2", "MDV2");

    return tradeItem;
  }

  @Test
  public void shouldFindByExactClassificationId() {
    setUpTradeItemsWithClassifications();

    Iterable<TradeItem> result = repository.findByClassificationId(CID_1);
    assertThat(result, iterableWithSize(2));
    assertThat(result, hasItems(tradeItem1, tradeItem3));

    result = repository.findByClassificationId("CID2");
    assertThat(result, iterableWithSize(1));
    assertThat(result, hasItem(tradeItem1));

    result = repository.findByClassificationId("XXX");
    assertThat(result, emptyIterable());
  }

  @Test
  public void shouldFindByMatchingClassificationId() {
    setUpTradeItemsWithClassifications();

    Iterable<TradeItem> result = repository.findByClassificationIdLike("CID");
    assertThat(result, iterableWithSize(2));
    assertThat(result, hasItems(tradeItem1, tradeItem3));

    result = repository.findByClassificationIdLike("ID");
    assertThat(result, iterableWithSize(3));
    assertThat(result, hasItems(tradeItem1, tradeItem2, tradeItem3));

    result = repository.findByClassificationIdLike("ID_3");
    assertThat(result, iterableWithSize(1));
    assertThat(result, hasItems(tradeItem2));

    result = repository.findByClassificationIdLike("X");
    assertThat(result, emptyIterable());
  }

  @Test
  public void shouldSearchByManufacturerIds() {
    final Manufacturer first = persistManufacturer();
    final Manufacturer second = persistManufacturer();
    setUpTradeItemsWithClassifications();
    tradeItem1.assignManufacturer(first);
    tradeItem2.assignManufacturer(second);
    repository.saveAll(asList(tradeItem1, tradeItem2));

    assertThat(repository.search(null, false, Sets.newHashSet(first.getId(), second.getId())),
        containsInAnyOrder(tradeItem1, tradeItem2));
    assertThat(repository.search(null, false, singleton(second.getId())), contains(tradeItem2));
    assertThat(repository.search(null, false, singleton(UUID.randomUUID())), emptyIterable());
  }

  @Test
  public void shouldCombineManufacturerAndClassificationId() {
    final Manufacturer first = persistManufacturer();
    setUpTradeItemsWithClassifications();
    tradeItem1.assignManufacturer(first);
    tradeItem2.assignManufacturer(first);
    repository.saveAll(asList(tradeItem1, tradeItem2));

    // CID1 is on items 1 and 3; the manufacturer is on items 1 and 2
    assertThat(repository.search(CID_1, true, singleton(first.getId())), contains(tradeItem1));
    assertThat(repository.search("ID", false, singleton(first.getId())),
        containsInAnyOrder(tradeItem1, tradeItem2));
    assertThat(repository.search("CID", false, singleton(first.getId())),
        contains(tradeItem1));
  }

  @Test
  public void shouldSearchByClassificationIdAlone() {
    setUpTradeItemsWithClassifications();

    assertThat(repository.search(CID_1, true, Collections.emptySet()),
        containsInAnyOrder(tradeItem1, tradeItem3));
    assertThat(repository.search("ID_3", false, null), contains(tradeItem2));
  }

  @Test(expected = DataIntegrityViolationException.class)
  public void shouldNotAllowSameClassificationSystemForTradeItem() {
    TradeItemDto importer = new TradeItemDto();
    importer.setManufacturerOfTradeItem("advil");
    importer.setClassifications(asList(classificationDto("cxxx", "bb"),
        classificationDto("cxxx", "bb2")));
    TradeItem tradeItem = TradeItem.newInstance(importer, null);

    repository.save(tradeItem);

    repository.flush();
  }

  @Test(expected = DataIntegrityViolationException.class)
  public void shouldNotAllowDuplicateGtin() {
    TradeItem tradeItem = generateInstance();
    tradeItem.setGtin(new Gtin(GTIN_8));

    TradeItem anotherTradeItem = generateInstance();
    anotherTradeItem.setGtin(new Gtin(GTIN_8));

    repository.save(tradeItem);
    repository.save(anotherTradeItem);

    repository.flush();
  }

  @Test(expected = DataIntegrityViolationException.class)
  public void shouldNotAllowGtinDuplicatedByNormalization() {
    TradeItem tradeItem = generateInstance();
    tradeItem.setGtin(new Gtin(GTIN_13));

    TradeItem anotherTradeItem = generateInstance();
    anotherTradeItem.setGtin(new Gtin(PADDED_GTIN_13));

    repository.save(tradeItem);
    repository.save(anotherTradeItem);

    repository.flush();
  }

  @Test
  public void shouldFindByGtin() {
    TradeItem tradeItem = generateInstance();
    tradeItem.setGtin(new Gtin(GTIN_14));
    repository.saveAndFlush(tradeItem);

    Optional<TradeItem> result = repository.findByGtin(GTIN_14);

    assertTrue(result.isPresent());
    assertEquals(tradeItem, result.get());
  }

  @Test
  public void shouldFindByGtinStoredInShorterStructure() {
    TradeItem tradeItem = generateInstance();
    tradeItem.setGtin(new Gtin(GTIN_13));
    repository.saveAndFlush(tradeItem);

    Optional<TradeItem> result = repository.findByGtin(PADDED_GTIN_13);

    assertTrue(result.isPresent());
    assertEquals(tradeItem, result.get());
  }

  @Test
  public void shouldReadTradeItemWithGtinViolatingCurrentValidationRules() {
    // rows from earlier versions are not migrated, so reading a now-invalid GTIN must still work
    TradeItem tradeItem = generateInstance();
    repository.saveAndFlush(tradeItem);

    entityManager
        .createNativeQuery("UPDATE referencedata.trade_items SET gtin = ?1 WHERE id = ?2")
        .setParameter(1, LEGACY_GTIN)
        .setParameter(2, tradeItem.getId())
        .executeUpdate();
    entityManager.clear();

    TradeItem result = repository.findById(tradeItem.getId()).orElse(null);

    assertNotNull(result);
    assertEquals(LEGACY_GTIN, result.getGtin().getGtin());
  }

  @Test
  public void shouldNotFindByUnknownGtin() {
    TradeItem tradeItem = generateInstance();
    tradeItem.setGtin(new Gtin(GTIN_14));
    repository.saveAndFlush(tradeItem);

    assertFalse(repository.findByGtin(PADDED_GTIN_13).isPresent());
  }

  @Test
  public void shouldUpdateClassificationInPlaceForSameSystem() {
    TradeItem tradeItem = saveAndReload(generateInstance());
    final UUID rowId = classification(tradeItem, CLASS_SYS_1).getId();

    tradeItem.assignCommodityType(CLASS_SYS_1, NEW_CLASS_ID);
    TradeItem result = saveAndReload(tradeItem);

    assertThat(result.getClassifications(), hasSize(2));
    assertEquals(NEW_CLASS_ID, classification(result, CLASS_SYS_1).getClassificationId());
    assertEquals(rowId, classification(result, CLASS_SYS_1).getId());
  }

  @Test
  public void shouldUpdateFromImporterInPlace() {
    TradeItem tradeItem = saveAndReload(generateInstance());
    final UUID rowId = classification(tradeItem, CLASS_SYS_1).getId();

    tradeItem.updateFrom(importer(classificationDto(CLASS_SYS_1, NEW_CLASS_ID),
        classificationDto("classSys3", "MDV3")), null);
    TradeItem result = saveAndReload(tradeItem);

    assertThat(result.getClassifications(), hasSize(2));
    assertEquals(NEW_CLASS_ID, classification(result, CLASS_SYS_1).getClassificationId());
    assertEquals(rowId, classification(result, CLASS_SYS_1).getId());
    assertEquals("MDV3", classification(result, "classSys3").getClassificationId());
    assertNull(classification(result, "classSys2"));
    assertEquals(2, countClassificationRows(result.getId()));
  }

  @Test
  public void shouldRemoveAllClassificationsOnEmptyList() {
    TradeItem tradeItem = saveAndReload(generateInstance());

    tradeItem.updateFrom(importer(), null);
    TradeItem result = saveAndReload(tradeItem);

    assertThat(result.getClassifications(), is(empty()));
    assertEquals(0, countClassificationRows(result.getId()));
  }

  @Test
  public void shouldKeepClassificationsOnNullList() {
    TradeItem tradeItem = saveAndReload(generateInstance());
    TradeItemDto importer = importer();
    importer.setClassifications(null);

    tradeItem.updateFrom(importer, null);
    TradeItem result = saveAndReload(tradeItem);

    assertThat(result.getClassifications(), hasSize(2));
    assertEquals(CLASS_ID_1, classification(result, CLASS_SYS_1).getClassificationId());
    assertEquals("MDV2", classification(result, "classSys2").getClassificationId());
  }

  @Test
  public void shouldPersistManufacturerLink() {
    Manufacturer merck = manufacturerRepository.saveAndFlush(new ManufacturerDataBuilder()
        .withName("Merck").buildAsNew());
    TradeItem tradeItem = saveAndReload(generateInstance());

    tradeItem.assignManufacturer(merck);
    TradeItem result = saveAndReload(tradeItem);

    assertEquals(merck.getId(), result.getManufacturer().getId());
    assertEquals("Merck", result.getManufacturerOfTradeItem());
  }

  @Test
  public void shouldUpdateManufacturerNameOnLinkedTradeItems() {
    final Manufacturer merck = persistManufacturer();
    final Manufacturer other = persistManufacturer();
    TradeItem first = generateInstance();
    first.assignManufacturer(merck);
    TradeItem second = generateInstance();
    second.assignManufacturer(merck);
    TradeItem third = generateInstance();
    third.assignManufacturer(other);
    repository.saveAll(asList(first, second, third));
    repository.flush();

    int updated = repository.updateManufacturerName(merck.getId(), NEW_MERCK_NAME);
    entityManager.clear();

    assertEquals(2, updated);
    assertEquals(NEW_MERCK_NAME, reload(first).getManufacturerOfTradeItem());
    assertEquals(NEW_MERCK_NAME, reload(second).getManufacturerOfTradeItem());
    assertEquals(other.getName(), reload(third).getManufacturerOfTradeItem());
    assertEquals(0, repository.updateManufacturerName(merck.getId(), NEW_MERCK_NAME));
  }

  @Test
  public void shouldCreateWithGivenIdWhenNotStored() {
    UUID id = UUID.randomUUID();
    TradeItemDto importer = importer(classificationDto(CLASS_SYS_1, CLASS_ID_1));
    importer.setId(id);

    repository.saveAndFlush(TradeItem.newInstance(importer, null));
    entityManager.clear();

    TradeItem result = repository.findById(id).orElse(null);
    assertNotNull(result);
    assertEquals(CLASS_ID_1, classification(result, CLASS_SYS_1).getClassificationId());
    assertEquals(1, countClassificationRows(id));
  }

  private TradeItemDto importer(TradeItemClassificationDto... classifications) {
    TradeItemDto importer = new TradeItemDto();
    importer.setManufacturerOfTradeItem("advil");
    importer.setClassifications(new ArrayList<>(asList(classifications)));
    return importer;
  }

  private TradeItemClassificationDto classificationDto(String system, String id) {
    TradeItemClassificationDto classification = new TradeItemClassificationDto();
    classification.setClassificationSystem(system);
    classification.setClassificationId(id);
    return classification;
  }

  private long countClassificationRows(UUID tradeItemId) {
    return ((Number) entityManager
        .createNativeQuery("SELECT count(*) FROM referencedata.trade_item_classifications"
            + " WHERE tradeitemid = ?1")
        .setParameter(1, tradeItemId)
        .getSingleResult()).longValue();
  }

  private TradeItem reload(TradeItem tradeItem) {
    return repository.findById(tradeItem.getId()).orElseThrow(IllegalStateException::new);
  }

  private TradeItem saveAndReload(TradeItem tradeItem) {
    repository.saveAndFlush(tradeItem);
    entityManager.clear();
    return repository.findById(tradeItem.getId()).orElseThrow(IllegalStateException::new);
  }

  private TradeItemClassification classification(TradeItem tradeItem, String system) {
    return tradeItem.getClassifications().stream()
        .filter(c -> system.equals(c.getClassificationSystem()))
        .findFirst()
        .orElse(null);
  }

  private Manufacturer persistManufacturer() {
    return manufacturerRepository.saveAndFlush(new ManufacturerDataBuilder().buildAsNew());
  }

  private void setUpTradeItemsWithClassifications() {
    tradeItem1 = generateInstance();
    tradeItem2 = generateInstance();
    tradeItem3 = generateInstance();

    tradeItem1.assignCommodityType("cSysOne", CID_1);
    tradeItem1.assignCommodityType("cSysTwo", "CID2");
    tradeItem2.assignCommodityType("cSysThree", "ID_3");
    tradeItem3.assignCommodityType("cSysOne", CID_1);

    repository.saveAll(asList(tradeItem1, tradeItem2, tradeItem3));
  }
}
