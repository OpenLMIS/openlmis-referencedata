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

package org.openlmis.referencedata.domain;

import static junit.framework.Assert.assertFalse;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.sameInstance;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThat;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import org.junit.Test;
import org.openlmis.referencedata.dto.TradeItemClassificationDto;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.dto.TradeItemManufacturerDto;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;

@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemTest {

  private static final String IBUPROFEN_NAME = "Ibuprofen";
  private static final String CLASSIFICATION_SYSTEM = "some-system";
  private static final String CLASSIFICATION_ID = "some-id";
  private static final String CID1 = "CID1";
  private static final String CID2 = "CID2";
  private static final String SYSTEM_A = "system A";
  private static final String SYSTEM_B = "system B";
  private static final String SYSTEM_C = "system C";
  private static final String GTIN = "05890123456786";
  private static final String OTHER_MANUFACTURER = "Other manufacturer";
  private static final String MERCK = "Merck";

  private CommodityType ibuprofen = new CommodityType(IBUPROFEN_NAME, CLASSIFICATION_SYSTEM,
      CLASSIFICATION_ID, null, null);

  private final Manufacturer merck = new ManufacturerDataBuilder()
      .withCode("MERCK").withName("Merck").build();

  private TradeItem advil;

  @Test
  public void canFulfillWithClassification() throws Exception {
    advil = new TradeItem(merck, new ArrayList<>());
    assertFalse(advil.canFulfill(ibuprofen));

    TradeItemClassification classification = new TradeItemClassification();
    classification.setClassificationSystem(CLASSIFICATION_SYSTEM);
    classification.setClassificationId(CLASSIFICATION_ID);
    advil = new TradeItem(merck, Collections.singletonList(classification));
    assertTrue(advil.canFulfill(ibuprofen));
  }

  @Test
  public void shouldAssignCommodityTypeBySystem() {
    advil = new TradeItem(merck, new ArrayList<>());

    advil.assignCommodityType(SYSTEM_A, CID1);
    advil.assignCommodityType(SYSTEM_A, CID2);

    assertThat(advil.getClassifications(), hasSize(1));
    assertThat(advil.findClassificationBySystem(SYSTEM_A).getClassificationId(), is(CID2));

    advil.assignCommodityType(SYSTEM_B, CID1);

    assertThat(advil.getClassifications(), hasSize(2));
    assertThat(advil.findClassificationBySystem(SYSTEM_B).getClassificationId(), is(CID1));
  }

  @Test
  public void shouldUpdateClassificationsBySystem() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);
    TradeItemClassification systemA = advil.findClassificationBySystem(SYSTEM_A);

    advil.updateFrom(importer(GTIN, classification(SYSTEM_A, "CID9"),
        classification(SYSTEM_C, "CID3")), merck);

    assertThat(advil.getClassifications(), hasSize(2));
    assertThat(advil.findClassificationBySystem(SYSTEM_A), is(sameInstance(systemA)));
    assertThat(systemA.getClassificationId(), is("CID9"));
    assertNull(advil.findClassificationBySystem(SYSTEM_B));
    assertThat(advil.findClassificationBySystem(SYSTEM_C).getClassificationId(), is("CID3"));
  }

  @Test
  public void shouldKeepClassificationsWhenImporterHasNone() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);
    TradeItemDto importer = importer(GTIN);
    importer.setClassifications(null);

    advil.updateFrom(importer, merck);

    assertThat(advil.getClassifications(), hasSize(2));
    assertThat(advil.findClassificationBySystem(SYSTEM_A).getClassificationId(), is(CID1));
    assertThat(advil.findClassificationBySystem(SYSTEM_B).getClassificationId(), is(CID2));
  }

  @Test
  public void shouldRemoveAllClassificationsWhenImporterHasEmptyList() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);

    advil.updateFrom(importer(GTIN), merck);

    assertThat(advil.getClassifications(), is(empty()));
  }

  @Test
  public void shouldNotReplaceClassificationList() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);
    List<TradeItemClassification> classifications = advil.getClassifications();

    advil.updateFrom(importer(GTIN, classification(SYSTEM_C, "CID3")), merck);

    assertThat(advil.getClassifications(), is(sameInstance(classifications)));
  }

  @Test
  public void shouldIgnoreImporterTextOnUpdate() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);
    final UUID id = advil.getId();

    advil.updateFrom(importer(GTIN), merck);

    assertThat(advil.getManufacturer(), is(sameInstance(merck)));
    assertThat(advil.getManufacturerOfTradeItem(), is(MERCK));
    assertThat(advil.getGtin(), is(new Gtin(GTIN)));
    assertThat(advil.getId(), is(id));
  }

  @Test
  public void shouldClearGtinWhenImporterHasNone() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);
    advil.setGtin(new Gtin(GTIN));

    advil.updateFrom(importer(null), merck);

    assertNull(advil.getGtin());
  }

  @Test
  public void shouldIgnoreImporterTextOnCreate() {
    advil = TradeItem.newInstance(importer(GTIN), merck);

    assertThat(advil.getManufacturer(), is(sameInstance(merck)));
    assertThat(advil.getManufacturerOfTradeItem(), is(MERCK));
  }

  @Test
  public void shouldDeriveTextFromManufacturer() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);

    advil.assignManufacturer(merck);

    assertThat(advil.getManufacturer(), is(sameInstance(merck)));
    assertThat(advil.getManufacturerOfTradeItem(), is(MERCK));
  }

  @Test
  public void shouldClearBothWhenManufacturerIsNull() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);

    advil.assignManufacturer(null);

    assertNull(advil.getManufacturer());
    assertNull(advil.getManufacturerOfTradeItem());
  }

  @Test
  public void shouldExportManufacturerReference() {
    advil = tradeItemWith(SYSTEM_A, CID1, SYSTEM_B, CID2);
    TradeItemDto exported = new TradeItemDto();

    advil.export(exported);

    assertThat(exported.getManufacturer(),
        is(new TradeItemManufacturerDto(merck.getId(), "MERCK", MERCK)));
    assertThat(exported.getManufacturerOfTradeItem(), is(MERCK));
  }

  @Test
  public void shouldExportNullManufacturerWhenUnlinked() {
    advil = new TradeItem(null, new ArrayList<>());
    TradeItemDto exported = new TradeItemDto();

    advil.export(exported);

    assertNull(exported.getManufacturer());
    assertNull(exported.getManufacturerOfTradeItem());
  }

  private TradeItem tradeItemWith(String system1, String id1, String system2, String id2) {
    TradeItem tradeItem = new TradeItem(merck, new ArrayList<>());
    tradeItem.setId(UUID.randomUUID());
    tradeItem.assignCommodityType(system1, id1);
    tradeItem.assignCommodityType(system2, id2);
    return tradeItem;
  }

  private TradeItemDto importer(String gtin, TradeItemClassificationDto... classifications) {
    TradeItemDto importer = new TradeItemDto();
    importer.setId(UUID.randomUUID());
    importer.setManufacturerOfTradeItem(OTHER_MANUFACTURER);
    importer.setGtin(gtin);
    importer.setClassifications(new ArrayList<>(Arrays.asList(classifications)));
    return importer;
  }

  private TradeItemClassificationDto classification(String system, String id) {
    TradeItemClassificationDto classification = new TradeItemClassificationDto();
    classification.setClassificationSystem(system);
    classification.setClassificationId(id);
    return classification;
  }
}
