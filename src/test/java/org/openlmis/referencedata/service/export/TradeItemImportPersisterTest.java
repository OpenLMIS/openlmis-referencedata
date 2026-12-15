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

package org.openlmis.referencedata.service.export;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.openlmis.referencedata.util.EasyBatchUtils.DEFAULT_BATCH_SIZE;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_MANUFACTURER_NAME_NOT_REGISTERED;

import com.google.common.util.concurrent.MoreExecutors;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.openlmis.referencedata.domain.Code;
import org.openlmis.referencedata.domain.CommodityType;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.domain.Orderable;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.ImportResponseDto;
import org.openlmis.referencedata.dto.TradeItemCsvModel;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.CommodityTypeRepository;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.repository.OrderableRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.service.TradeItemManufacturerResolver;
import org.openlmis.referencedata.testbuilder.CommodityTypeDataBuilder;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.testbuilder.OrderableDataBuilder;
import org.openlmis.referencedata.testbuilder.TradeItemDataBuilder;
import org.openlmis.referencedata.util.FileHelper;
import org.openlmis.referencedata.util.TransactionUtils;
import org.slf4j.profiler.Profiler;
import org.springframework.test.util.ReflectionTestUtils;

@RunWith(MockitoJUnitRunner.class)
public class TradeItemImportPersisterTest {

  private static final String GTIN_8 = "96385074";
  private static final String PADDED_GTIN_8 = "00000096385074";
  private static final String MANUFACTURER_NAME = "manufacturer";
  private static final String MANUFACTURER_CODE = "MERCK";
  private static final String GENERIC_CODE = "G-0001";

  private InputStream dataStream;
  private TradeItemCsvModel csvModel;
  private Orderable orderable;
  private String identifier;
  private Map<String, String> identifiers = new HashMap<>();
  private TradeItem tradeItem;

  @Mock private FileHelper fileHelper;
  @Mock private TradeItemRepository tradeItemRepository;
  @Mock private OrderableRepository orderableRepository;
  @Mock private TransactionUtils transactionUtils;
  @Mock private TradeItemManufacturerResolver manufacturerResolver;
  @Mock private ManufacturerRepository manufacturerRepository;
  @Mock private CommodityTypeRepository commodityTypeRepository;
  @InjectMocks private TradeItemImportPersister tradeItemImportPersister;

  @Before
  public void setUp() {
    // Initialize mock objects
    dataStream = mock(InputStream.class);

    // Initialize objects
    identifier = UUID.randomUUID().toString();
    csvModel = new TradeItemCsvModel("code", MANUFACTURER_NAME, null, null, null);
    tradeItem = new TradeItemDataBuilder().build();
    orderable = new OrderableDataBuilder().withIdentifier("tradeItem", identifier).build();

    // Set fields
    identifiers.put("tradeItem", identifier);

    ReflectionTestUtils.setField(
        tradeItemImportPersister,
        "importExecutorService",
        MoreExecutors.newDirectExecutorService());

    when(transactionUtils.runInOwnTransaction(any(Supplier.class)))
        .thenAnswer(invocation -> ((Supplier) invocation.getArgument(0)).get());
  }

  @Test
  public void shouldSuccessfullyProcessAndPersistData() throws InterruptedException {
    // Given
    setupMocksForSuccess();

    // When
    ImportResponseDto.ImportDetails result =
        tradeItemImportPersister.processAndPersist(dataStream, mock(Profiler.class));

    // Then
    assertEquals(Integer.valueOf(1), result.getSuccessfulEntriesCount());
    verify(fileHelper).readCsv(TradeItemCsvModel.class, dataStream);
    verify(tradeItemRepository).saveAll(any());
    verify(orderableRepository).saveAll(any());
  }

  @Test
  public void shouldNormalizeGtinWhenPresent() throws InterruptedException {
    // Given a short, check-digit-valid GTIN-8
    csvModel = new TradeItemCsvModel("code", MANUFACTURER_NAME, GTIN_8, null, null);
    setupMocksForSuccess();

    // When
    tradeItemImportPersister.processAndPersist(dataStream, mock(Profiler.class));

    // Then it is stored zero-padded to the 14-digit form
    assertEquals(PADDED_GTIN_8, tradeItem.getGtin().getGtin());
  }

  @Test
  public void shouldLinkManufacturerResolvedByCodeOrName() throws InterruptedException {
    // Given
    csvModel = new TradeItemCsvModel("code", MANUFACTURER_NAME, null, "MERCK", null);
    Manufacturer manufacturer = new ManufacturerDataBuilder().withName("Merck").build();
    when(manufacturerResolver.find(isNull(), eq("MERCK"), isNull())).thenReturn(manufacturer);
    when(manufacturerRepository.findById(manufacturer.getId()))
        .thenReturn(Optional.of(manufacturer));
    setupMocksForSuccess();

    // When
    tradeItemImportPersister.processAndPersist(dataStream, mock(Profiler.class));

    // Then
    assertEquals(manufacturer, tradeItem.getManufacturer());
    assertEquals("Merck", tradeItem.getManufacturerOfTradeItem());
  }

  @Test
  public void shouldRejectFileBeforeSavingAnyBatch() throws InterruptedException {
    // Given more rows than one batch holds, the last of them invalid
    List<TradeItemCsvModel> rows = new ArrayList<>();
    for (int i = 0; i <= DEFAULT_BATCH_SIZE + 1; i++) {
      rows.add(new TradeItemCsvModel(String.format("code-%05d", i), "maker-" + i, null, null,
          null));
    }
    final String lastName = "maker-" + (DEFAULT_BATCH_SIZE + 1);
    when(fileHelper.readCsv(TradeItemCsvModel.class, dataStream)).thenReturn(rows);
    when(orderableRepository.findFirstByProductCodeOrderByIdentityVersionNumberDesc(
            any(Code.class)))
        .thenReturn(orderable);
    when(tradeItemRepository.findById(any(UUID.class))).thenReturn(Optional.of(tradeItem));
    when(manufacturerResolver.find(isNull(), isNull(), eq(lastName)))
        .thenThrow(
            new ValidationMessageException(ERROR_MANUFACTURER_NAME_NOT_REGISTERED, lastName));

    // When
    try {
      tradeItemImportPersister.processAndPersist(dataStream, mock(Profiler.class));
      fail("Expected the import to be rejected");
    } catch (ValidationMessageException ex) {
      // Then nothing was saved, not even the first batch
      assertEquals(ERROR_MANUFACTURER_NAME_NOT_REGISTERED, ex.asMessage().getKey());
    }
    verify(tradeItemRepository, never()).saveAll(any());
    verify(orderableRepository, never()).saveAll(any());
  }

  @Test
  public void shouldLookUpEachManufacturerOnce() throws InterruptedException {
    // Given two rows naming the same manufacturer code
    Manufacturer manufacturer = new ManufacturerDataBuilder().build();
    when(manufacturerResolver.find(isNull(), eq(MANUFACTURER_CODE), isNull()))
        .thenReturn(manufacturer);
    when(manufacturerRepository.findById(manufacturer.getId()))
        .thenReturn(Optional.of(manufacturer));
    setupMocksForRows(Arrays.asList(
        new TradeItemCsvModel("code-1", null, null, MANUFACTURER_CODE, null),
        new TradeItemCsvModel("code-2", null, null, MANUFACTURER_CODE, null)));

    // When
    tradeItemImportPersister.processAndPersist(dataStream, mock(Profiler.class));

    // Then it is looked up once and checked for each row
    verify(manufacturerResolver).find(isNull(), eq(MANUFACTURER_CODE), isNull());
    verify(manufacturerResolver, times(2)).requireUsable(eq(manufacturer), any());
  }

  @Test
  public void shouldLookUpEachGenericProductOnce() throws InterruptedException {
    // Given two rows naming the same generic product
    CommodityType commodityType = new CommodityTypeDataBuilder().build();
    Orderable genericProduct = new OrderableDataBuilder()
        .withIdentifier(Orderable.COMMODITY_TYPE, commodityType.getId().toString())
        .build();
    setupMocksForRows(Arrays.asList(
        new TradeItemCsvModel("code-1", null, null, null, GENERIC_CODE),
        new TradeItemCsvModel("code-2", null, null, null, GENERIC_CODE)));
    when(orderableRepository.findFirstByProductCodeOrderByIdentityVersionNumberDesc(
            Code.code(GENERIC_CODE)))
        .thenReturn(genericProduct);
    when(commodityTypeRepository.existsById(commodityType.getId())).thenReturn(true);
    when(commodityTypeRepository.findById(commodityType.getId()))
        .thenReturn(Optional.of(commodityType));

    // When
    tradeItemImportPersister.processAndPersist(dataStream, mock(Profiler.class));

    // Then
    verify(orderableRepository).findFirstByProductCodeOrderByIdentityVersionNumberDesc(
        Code.code(GENERIC_CODE));
    verify(commodityTypeRepository).existsById(commodityType.getId());
  }

  private void setupMocksForSuccess() {
    setupMocksForRows(Collections.singletonList(csvModel));
  }

  private void setupMocksForRows(List<TradeItemCsvModel> rows) {
    when(fileHelper.readCsv(TradeItemCsvModel.class, dataStream)).thenReturn(rows);
    when(orderableRepository.findFirstByProductCodeOrderByIdentityVersionNumberDesc(
            any(Code.class)))
        .thenReturn(orderable);
    when(tradeItemRepository.saveAll(any())).thenReturn(Collections.singletonList(tradeItem));
    when(tradeItemRepository.findById(any(UUID.class))).thenReturn(Optional.ofNullable(tradeItem));
    when(orderableRepository.saveAll(any())).thenReturn(Collections.singletonList(orderable));
  }
}
