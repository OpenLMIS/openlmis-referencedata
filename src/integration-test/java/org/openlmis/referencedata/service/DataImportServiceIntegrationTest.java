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

package org.openlmis.referencedata.service;

import static java.util.Collections.singletonList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_GENERIC_PRODUCT_NOT_COMMODITY_TYPE;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_GENERIC_PRODUCT_NOT_FOUND;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_GTIN_DUPLICATED;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_GTIN_INVALID_LENGTH;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_MANUFACTURER_NAME_NOT_REGISTERED;
import static org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys.ERROR_MANUFACTURER_NOT_FOUND;

import com.google.common.collect.ImmutableMap;
import com.google.common.util.concurrent.MoreExecutors;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.transaction.Transactional;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.joda.money.CurrencyUnit;
import org.joda.money.Money;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.contrib.java.lang.system.EnvironmentVariables;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.openlmis.referencedata.Application;
import org.openlmis.referencedata.domain.Code;
import org.openlmis.referencedata.domain.CommodityType;
import org.openlmis.referencedata.domain.Dispensable;
import org.openlmis.referencedata.domain.Gtin;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.domain.Orderable;
import org.openlmis.referencedata.domain.OrderableDisplayCategory;
import org.openlmis.referencedata.domain.Program;
import org.openlmis.referencedata.domain.ProgramOrderable;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.DispensableDto;
import org.openlmis.referencedata.dto.ImportResponseDto;
import org.openlmis.referencedata.dto.TradeItemCsvModel;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.CommodityTypeRepository;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.repository.OrderableDisplayCategoryRepository;
import org.openlmis.referencedata.repository.OrderableRepository;
import org.openlmis.referencedata.repository.ProgramOrderableRepository;
import org.openlmis.referencedata.repository.ProgramRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.service.export.DataExportService;
import org.openlmis.referencedata.service.export.DataImportService;
import org.openlmis.referencedata.service.export.OrderableImportPersister;
import org.openlmis.referencedata.service.export.ProgramOrderableImportPersister;
import org.openlmis.referencedata.service.export.TradeItemImportPersister;
import org.openlmis.referencedata.testbuilder.CommodityTypeDataBuilder;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.testbuilder.OrderableDataBuilder;
import org.openlmis.referencedata.testbuilder.OrderableDisplayCategoryDataBuilder;
import org.openlmis.referencedata.testbuilder.ProgramDataBuilder;
import org.openlmis.referencedata.testbuilder.ProgramOrderableDataBuilder;
import org.openlmis.referencedata.testbuilder.TradeItemDataBuilder;
import org.openlmis.referencedata.util.TransactionUtils;
import org.openlmis.referencedata.web.export.DataExportParams;
import org.slf4j.profiler.Profiler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.util.Pair;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.util.ReflectionTestUtils;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = {Application.class, DataImportService.class})
@ActiveProfiles({"test", "test-run"})
@Transactional
@SuppressWarnings({"PMD.TooManyMethods"})
public class DataImportServiceIntegrationTest {

  private static final String ORDERABLES_FILE = "orderable.csv";
  private static final String PROGRAM_ORDERABLES_FILE = "programOrderable.csv";
  private static final String TRADE_ITEM_FILE = "tradeItem.csv";

  private static final String PRODUCT_CODE = "productCode";
  private static final String MANUFACTURER_OF_TRADE_ITEM = "manufacturerOfTradeItem";
  private static final String TEST_ZIP = "test.zip";

  private static final List<String> ORDERABLE_CORRECT_HEADERS = Arrays.asList(
      PRODUCT_CODE, "name", "description", "packRoundingThreshold",
      "packSize", "roundToZero", "dispensable");

  private static final List<String> PROGRAM_ORDERABLE_CORRECT_HEADERS = Arrays.asList(
      "program", "code", "dosesPerPatient", "active",
      "category", "fullSupply", "displayOrder", "pricePerPack");

  private static final List<String> TRADE_ITEM_CORRECT_HEADERS = Arrays.asList(
      PRODUCT_CODE, MANUFACTURER_OF_TRADE_ITEM);

  private static final String TEST_NAME = "test-name";
  private static final String ORDERABLE_CODE_1 = "0002-1975";
  private static final String ORDERABLE_CODE_2 = "0002-8400";
  private static final String ORDERABLE_CODE_3 = "0009-0050";
  private static final String RENAMED_CODE = "0002-8401";
  private static final String ORDERABLE_NAME_1 = "Levonorgestrel";
  private static final String ORDERABLE_NAME_2 = "Glucagon";
  private static final String ORDERABLE_NAME_3 = "Medrol";
  private static final String ORDERABLE_DESCRIPTION = "Product description goes here.";
  private static final long ORDERABLE_PACK_ROUNDING_THRESHOLD_1 = 0;
  private static final long ORDERABLE_PACK_ROUNDING_THRESHOLD_2 = 3;
  private static final long ORDERABLE_PACK_ROUNDING_THRESHOLD_3 = 12;
  private static final long ORDERABLE_PACK_SIZE_1 = 1;
  private static final long ORDERABLE_PACK_SIZE_2 = 94;
  private static final long ORDERABLE_PACK_SIZE_3 = 150;
  private static final boolean ORDERABLE_IS_ROUND_TO_ZERO = false;
  private static final String DISPENSING_UNIT_KEY = "dispensingUnit";
  private static final String SIZE_CODE_KEY = "sizeCode";
  private static final String DISPENSING_UNIT_VALUE = "10 tab strip";
  private static final String SIZE_CODE_VALUE = "2 dose";
  private static final Dispensable TEST_DISPENSABLE =
      createDispensable(DISPENSING_UNIT_KEY, TEST_NAME);
  private static final Dispensable ORDERABLE_DISPENSABLE_1 =
      createDispensable(DISPENSING_UNIT_KEY, DISPENSING_UNIT_VALUE);
  private static final Dispensable ORDERABLE_DISPENSABLE_2 =
      createDispensable(SIZE_CODE_KEY, SIZE_CODE_VALUE);
  private static final String PROGRAM_CODE = "PRG002";
  private static final String ORDERABLE_DISPLAY_CATEGORY = "C1";
  private static final Integer PROGRAM_ORDERABLE_DOSES_PER_PATIENT_1 = 10;
  private static final Integer PROGRAM_ORDERABLE_DOSES_PER_PATIENT_2 = 3;
  private static final boolean PROGRAM_ORDERABLE_IS_ACTIVE_1 = true;
  private static final boolean PROGRAM_ORDERABLE_IS_ACTIVE_2 = false;
  private static final boolean PROGRAM_ORDERABLE_IS_FULL_SUPPLY_1 = true;
  private static final boolean PROGRAM_ORDERABLE_IS_FULL_SUPPLY_2 = false;
  private static final int PROGRAM_ORDERABLE_DISPLAY_ORDER_1 = 1;
  private static final int PROGRAM_ORDERABLE_DISPLAY_ORDER_2 = 2;
  private static final double PRICE_PER_PACK_1 = 3.16;
  private static final double PRICE_PER_PACK_2 = 2.13;
  private static final Money PROGRAM_ORDERABLE_PRICE_PER_PACK_1 =
      Money.of(CurrencyUnit.USD, PRICE_PER_PACK_1);
  private static final Money PROGRAM_ORDERABLE_PRICE_PER_PACK_2 =
      Money.of(CurrencyUnit.USD, PRICE_PER_PACK_2);
  private static final String TEST_MANUFACTURER = "TestManufacturer";
  private static final String ITEM_MANUFACTURER_1 = "GlaxoSmithKline";
  private static final String ITEM_MANUFACTURER_2 = "Scandinavian Formulas";
  private static final String ITEM_MANUFACTURER_3 = "Merck";
  private static final String TRADE_ITEM = "tradeItem";
  private static final String MANUFACTURER_CODE = "manufacturerCode";
  private static final String GENERIC_PRODUCT_CODE = "genericProductCode";
  private static final String GENERIC_CODE_1 = "G-0001";
  private static final String GENERIC_CODE_2 = "G-0002";
  private static final String UNKNOWN = "NO-SUCH-CODE";
  private static final String COMMODITY_TYPE = "commodityType";

  private static final List<List<String>> ORDERABLE_CORRECT_RECORDS = Arrays.asList(
      Arrays.asList(
          ORDERABLE_CODE_1, ORDERABLE_NAME_1, ORDERABLE_DESCRIPTION,
          String.valueOf(ORDERABLE_PACK_ROUNDING_THRESHOLD_1),
          String.valueOf(ORDERABLE_PACK_SIZE_1),
          String.valueOf(ORDERABLE_IS_ROUND_TO_ZERO),
          DISPENSING_UNIT_KEY + ":" + DISPENSING_UNIT_VALUE),
      Arrays.asList(
          ORDERABLE_CODE_2, ORDERABLE_NAME_2, ORDERABLE_DESCRIPTION,
          String.valueOf(ORDERABLE_PACK_ROUNDING_THRESHOLD_2),
          String.valueOf(ORDERABLE_PACK_SIZE_2),
          String.valueOf(ORDERABLE_IS_ROUND_TO_ZERO),
          SIZE_CODE_KEY + ":" + SIZE_CODE_VALUE),
      Arrays.asList(
          ORDERABLE_CODE_3, ORDERABLE_NAME_3, ORDERABLE_DESCRIPTION,
          String.valueOf(ORDERABLE_PACK_ROUNDING_THRESHOLD_3),
          String.valueOf(ORDERABLE_PACK_SIZE_3),
          String.valueOf(ORDERABLE_IS_ROUND_TO_ZERO),
          DISPENSING_UNIT_KEY + ":" + DISPENSING_UNIT_VALUE)
  );

  private static final List<List<String>> PROGRAM_ORDERABLE_CORRECT_RECORDS = Arrays.asList(
      Arrays.asList(
          PROGRAM_CODE, ORDERABLE_CODE_1, String.valueOf(PROGRAM_ORDERABLE_DOSES_PER_PATIENT_1),
          String.valueOf(PROGRAM_ORDERABLE_IS_ACTIVE_1), ORDERABLE_DISPLAY_CATEGORY,
          String.valueOf(PROGRAM_ORDERABLE_IS_FULL_SUPPLY_1),
          String.valueOf(PROGRAM_ORDERABLE_DISPLAY_ORDER_1),
          String.valueOf(PRICE_PER_PACK_1)),
      Arrays.asList(
          PROGRAM_CODE, ORDERABLE_CODE_2, String.valueOf(PROGRAM_ORDERABLE_DOSES_PER_PATIENT_2),
          String.valueOf(PROGRAM_ORDERABLE_IS_ACTIVE_2), ORDERABLE_DISPLAY_CATEGORY,
          String.valueOf(PROGRAM_ORDERABLE_IS_FULL_SUPPLY_2),
          String.valueOf(PROGRAM_ORDERABLE_DISPLAY_ORDER_2),
          String.valueOf(PRICE_PER_PACK_2))
  );

  private static final List<List<String>> TRADE_ITEM_CORRECT_RECORDS = Arrays.asList(
      Arrays.asList(ORDERABLE_CODE_1, ITEM_MANUFACTURER_1),
      Arrays.asList(ORDERABLE_CODE_2, ITEM_MANUFACTURER_2),
      Arrays.asList(ORDERABLE_CODE_3, ITEM_MANUFACTURER_3)
  );

  private static final String GTIN_13 = "4006381333931";
  private static final String GTIN_13_PADDED = "04006381333931";
  private static final String GTIN_8 = "96385074";
  private static final String GTIN_8_PADDED = "00000096385074";
  private static final List<String> TRADE_ITEM_GTIN_HEADERS = Arrays.asList(
      PRODUCT_CODE, MANUFACTURER_OF_TRADE_ITEM, "gtin");
  private static final List<List<String>> TRADE_ITEM_GTIN_RECORDS = Arrays.asList(
      Arrays.asList(ORDERABLE_CODE_1, ITEM_MANUFACTURER_1, GTIN_13),
      Arrays.asList(ORDERABLE_CODE_2, ITEM_MANUFACTURER_2, GTIN_8),
      Arrays.asList(ORDERABLE_CODE_3, ITEM_MANUFACTURER_3, "")
  );

  private Program persistedProgram;
  private Manufacturer testManufacturer;
  private Manufacturer itemManufacturer1;
  private Manufacturer itemManufacturer2;
  private Manufacturer itemManufacturer3;
  private OrderableDisplayCategory persistedOrderableDisplayCategory;

  @Rule
  public EnvironmentVariables environmentVariables = new EnvironmentVariables();

  @Autowired
  private DataImportService dataImportService;

  @Autowired
  private ProgramRepository programRepository;

  @Autowired
  private OrderableRepository orderableRepository;

  @Autowired
  private OrderableDisplayCategoryRepository orderableDisplayCategoryRepository;

  @Autowired
  private ProgramOrderableRepository programOrderableRepository;

  @Autowired
  private TradeItemRepository tradeItemRepository;

  @Autowired
  private ManufacturerRepository manufacturerRepository;

  @Autowired
  private CommodityTypeRepository commodityTypeRepository;

  @Autowired
  private DataExportService dataExportService;

  @Autowired
  private OrderableImportPersister orderableImportPersister;

  @Autowired
  private ProgramOrderableImportPersister programOrderableImportPersister;

  @Autowired
  private TradeItemImportPersister tradeItemImportPersister;

  @Mock
  private Profiler profiler;

  @Mock
  private TransactionUtils transactionUtils;

  @Before
  public void setUp() {
    environmentVariables.set("CURRENCY_CODE", "USD");
    persistedProgram = createAndPersistProgram(PROGRAM_CODE);
    persistedOrderableDisplayCategory =
        createAndPersistOrderableDisplayCategory(ORDERABLE_DISPLAY_CATEGORY);
    testManufacturer = createAndPersistManufacturer(TEST_MANUFACTURER);
    itemManufacturer1 = createAndPersistManufacturer(ITEM_MANUFACTURER_1);
    itemManufacturer2 = createAndPersistManufacturer(ITEM_MANUFACTURER_2);
    itemManufacturer3 = createAndPersistManufacturer(ITEM_MANUFACTURER_3);

    when(profiler.startNested(anyString())).thenReturn(profiler);
    when(transactionUtils.runInOwnTransaction(any(Supplier.class)))
        .thenAnswer(invocation -> ((Supplier) invocation.getArgument(0)).get());

    ReflectionTestUtils.setField(
        orderableImportPersister,
        "importExecutorService",
        MoreExecutors.newDirectExecutorService());
    ReflectionTestUtils.setField(
        programOrderableImportPersister,
        "importExecutorService",
        MoreExecutors.newDirectExecutorService());
    ReflectionTestUtils.setField(
        tradeItemImportPersister,
        "importExecutorService",
        MoreExecutors.newDirectExecutorService());

    ReflectionTestUtils.setField(
        orderableImportPersister, "transactionUtils", transactionUtils);
    ReflectionTestUtils.setField(
        programOrderableImportPersister, "transactionUtils", transactionUtils);
    ReflectionTestUtils.setField(
        tradeItemImportPersister, "transactionUtils", transactionUtils);
  }

  @Test
  public void shouldImportOrderablesFromValidCsvFile() throws IOException, InterruptedException {
    // given
    createAndPersistOrderable(ORDERABLE_CODE_1, TEST_NAME,
        TEST_DISPENSABLE);

    MockMultipartFile multipartFile = createZippedCsv(ORDERABLE_CORRECT_RECORDS,
        ORDERABLE_CORRECT_HEADERS, ORDERABLES_FILE);

    // when
    List<ImportResponseDto.ImportDetails> result =
        dataImportService.importData(multipartFile, profiler);

    // then check if result is present
    assertNotNull(result);
    assertEquals((Integer) ORDERABLE_CORRECT_RECORDS.size(),
        result.get(0).getSuccessfulEntriesCount());

    // then fetch imported objects
    Orderable importedOrderable1 = orderableRepository
        .findFirstByProductCodeOrderByIdentityVersionNumberDesc(Code.code(ORDERABLE_CODE_1));
    Orderable importedOrderable2 = orderableRepository
        .findFirstByProductCodeOrderByIdentityVersionNumberDesc(Code.code(ORDERABLE_CODE_2));

    // then check if orderable version numbers were set or updated
    assertEquals((long) importedOrderable1.getVersionIdentity().getVersionNumber(), 2);
    assertEquals((long) importedOrderable2.getVersionIdentity().getVersionNumber(), 1);

    // then check if orderable was updated
    assertOrderables(importedOrderable1, ORDERABLE_NAME_1, ORDERABLE_DESCRIPTION,
        ORDERABLE_PACK_ROUNDING_THRESHOLD_1, ORDERABLE_PACK_SIZE_1,
        ORDERABLE_IS_ROUND_TO_ZERO, ORDERABLE_DISPENSABLE_1);

    // then check if orderable was created
    assertOrderables(importedOrderable2, ORDERABLE_NAME_2, ORDERABLE_DESCRIPTION,
        ORDERABLE_PACK_ROUNDING_THRESHOLD_2, ORDERABLE_PACK_SIZE_2,
        ORDERABLE_IS_ROUND_TO_ZERO, ORDERABLE_DISPENSABLE_2);
  }

  @Test
  public void shouldImportProgramOrderablesFromValidCsvFile()
      throws IOException, InterruptedException {
    // given
    Orderable persistedOrderable = createAndPersistOrderable(
        ORDERABLE_CODE_1, TEST_NAME, TEST_DISPENSABLE);
    createAndPersistOrderable(ORDERABLE_CODE_2, TEST_NAME, TEST_DISPENSABLE);

    createAndPersistProgramOrderable(persistedProgram, persistedOrderable,
        persistedOrderableDisplayCategory);

    MockMultipartFile multipartFile = createZippedCsv(PROGRAM_ORDERABLE_CORRECT_RECORDS,
        PROGRAM_ORDERABLE_CORRECT_HEADERS, PROGRAM_ORDERABLES_FILE);

    // when
    List<ImportResponseDto.ImportDetails> result =
        dataImportService.importData(multipartFile, profiler);

    // then check if result is present
    assertNotNull(result);
    assertEquals((Integer) PROGRAM_ORDERABLE_CORRECT_RECORDS.size(),
        result.get(0).getSuccessfulEntriesCount());

    // then fetch imported objects
    ProgramOrderable importedProgramOrderable1 = programOrderableRepository
        .findByProgramCodeOrderableCodeCategoryCode(
            PROGRAM_CODE, ORDERABLE_CODE_1, ORDERABLE_DISPLAY_CATEGORY);
    ProgramOrderable importedProgramOrderable2 = programOrderableRepository
        .findByProgramCodeOrderableCodeCategoryCode(
            PROGRAM_CODE, ORDERABLE_CODE_2, ORDERABLE_DISPLAY_CATEGORY);

    // then check if programOrderable was updated
    assertProgramOrderables(importedProgramOrderable1, persistedProgram,
        PROGRAM_ORDERABLE_DOSES_PER_PATIENT_1, PROGRAM_ORDERABLE_IS_ACTIVE_1,
        persistedOrderableDisplayCategory, PROGRAM_ORDERABLE_IS_FULL_SUPPLY_1,
        PROGRAM_ORDERABLE_DISPLAY_ORDER_1, PROGRAM_ORDERABLE_PRICE_PER_PACK_1);

    // then check if programOrderable was created
    assertProgramOrderables(importedProgramOrderable2, persistedProgram,
        PROGRAM_ORDERABLE_DOSES_PER_PATIENT_2, PROGRAM_ORDERABLE_IS_ACTIVE_2,
        persistedOrderableDisplayCategory, PROGRAM_ORDERABLE_IS_FULL_SUPPLY_2,
        PROGRAM_ORDERABLE_DISPLAY_ORDER_2, PROGRAM_ORDERABLE_PRICE_PER_PACK_2);
  }

  @Test
  public void shouldImportTradeItemFromValidCsvFile() throws IOException, InterruptedException {
    // given
    setUpThreeOrderableTradeItemFixture();

    MockMultipartFile multipartFile = createZippedCsv(TRADE_ITEM_CORRECT_RECORDS,
        TRADE_ITEM_CORRECT_HEADERS, TRADE_ITEM_FILE);

    // when
    List<ImportResponseDto.ImportDetails> result =
        dataImportService.importData(multipartFile, profiler);

    // then check if result is present
    assertNotNull(result);
    assertEquals((Integer) TRADE_ITEM_CORRECT_RECORDS.size(),
        result.get(0).getSuccessfulEntriesCount());

    // then fetch imported objects
    final Orderable importedOrderable1 = fetchImportedOrderable(ORDERABLE_CODE_1);
    final TradeItem importedTradeItem1 = fetchImportedTradeItem(ORDERABLE_CODE_1);
    final Orderable importedOrderable2 = fetchImportedOrderable(ORDERABLE_CODE_2);
    final TradeItem importedTradeItem2 = fetchImportedTradeItem(ORDERABLE_CODE_2);
    final Orderable importedOrderable3 = fetchImportedOrderable(ORDERABLE_CODE_3);
    final TradeItem importedTradeItem3 = fetchImportedTradeItem(ORDERABLE_CODE_3);

    // then check if orderable with commodityType identifier was updated
    assertTrue(importedOrderable1.getIdentifiers().containsKey(TRADE_ITEM));
    assertEquals(importedOrderable1.getTradeItemIdentifier(),
        importedTradeItem1.getId().toString());
    assertEquals(importedTradeItem1.getManufacturerOfTradeItem(), ITEM_MANUFACTURER_1);
    assertEquals(itemManufacturer1.getId(), importedTradeItem1.getManufacturer().getId());

    // then check if orderable with existing trade item was updated
    assertTrue(importedOrderable2.getIdentifiers().containsKey(TRADE_ITEM));
    assertEquals(importedOrderable2.getTradeItemIdentifier(),
        importedTradeItem2.getId().toString());
    assertEquals(importedTradeItem2.getManufacturerOfTradeItem(), ITEM_MANUFACTURER_2);
    assertEquals(itemManufacturer2.getId(), importedTradeItem2.getManufacturer().getId());

    // then check if orderable without any identifiers was updated
    assertTrue(importedOrderable3.getIdentifiers().containsKey(TRADE_ITEM));
    assertEquals(importedOrderable3.getTradeItemIdentifier(),
        importedTradeItem3.getId().toString());
    assertEquals(importedTradeItem3.getManufacturerOfTradeItem(), ITEM_MANUFACTURER_3);
    assertEquals(itemManufacturer3.getId(), importedTradeItem3.getManufacturer().getId());
  }

  @Test
  public void shouldImportTradeItemWithGtinFromValidCsvFile()
      throws IOException, InterruptedException {
    // given
    setUpThreeOrderableTradeItemFixture();

    MockMultipartFile multipartFile = createZippedCsv(TRADE_ITEM_GTIN_RECORDS,
        TRADE_ITEM_GTIN_HEADERS, TRADE_ITEM_FILE);

    // when
    List<ImportResponseDto.ImportDetails> result =
        dataImportService.importData(multipartFile, profiler);

    // then
    assertNotNull(result);
    assertEquals((Integer) TRADE_ITEM_GTIN_RECORDS.size(),
        result.get(0).getSuccessfulEntriesCount());

    final TradeItem importedTradeItem1 = fetchImportedTradeItem(ORDERABLE_CODE_1);
    final TradeItem importedTradeItem2 = fetchImportedTradeItem(ORDERABLE_CODE_2);
    final TradeItem importedTradeItem3 = fetchImportedTradeItem(ORDERABLE_CODE_3);

    // a shorter GTIN is stored zero-padded to the 14-digit form (create path)
    assertEquals(GTIN_13_PADDED, importedTradeItem1.getGtin().getGtin());
    // and via the update path onto an existing trade item
    assertEquals(GTIN_8_PADDED, importedTradeItem2.getGtin().getGtin());
    // a blank gtin cell registers no GTIN
    assertNull(importedTradeItem3.getGtin());
  }

  @Test
  public void shouldRejectUnregisteredManufacturerNameInCsv()
      throws IOException, InterruptedException {
    // given
    setUpThreeOrderableTradeItemFixture();
    MockMultipartFile multipartFile = createZippedCsv(
        Arrays.asList(Arrays.asList(ORDERABLE_CODE_3, "Not Registered Ltd")),
        TRADE_ITEM_CORRECT_HEADERS, TRADE_ITEM_FILE);

    // when
    try {
      dataImportService.importData(multipartFile, profiler);
      fail("Expected the import to be rejected");
    } catch (ValidationMessageException ex) {
      // then
      assertEquals(ERROR_MANUFACTURER_NAME_NOT_REGISTERED, ex.asMessage().getKey());
    }
    assertNull(fetchImportedOrderable(ORDERABLE_CODE_3).getTradeItemIdentifier());
  }

  @Test
  public void shouldImportTradeItemByManufacturerCode() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    importTradeItems(Arrays.asList(PRODUCT_CODE, MANUFACTURER_CODE), Arrays.asList(
        Arrays.asList(ORDERABLE_CODE_1, itemManufacturer1.getCode().toLowerCase(Locale.ENGLISH)),
        Arrays.asList(ORDERABLE_CODE_2, itemManufacturer2.getCode()),
        Arrays.asList(ORDERABLE_CODE_3, itemManufacturer3.getCode())));

    assertLinked(ORDERABLE_CODE_1, itemManufacturer1);
    assertLinked(ORDERABLE_CODE_2, itemManufacturer2);
    assertLinked(ORDERABLE_CODE_3, itemManufacturer3);
  }

  @Test
  public void shouldPreferManufacturerCodeOverName() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    importTradeItems(
        Arrays.asList(PRODUCT_CODE, MANUFACTURER_OF_TRADE_ITEM, MANUFACTURER_CODE),
        singletonList(Arrays.asList(ORDERABLE_CODE_2, ITEM_MANUFACTURER_2,
            itemManufacturer1.getCode())));

    assertLinked(ORDERABLE_CODE_2, itemManufacturer1);
  }

  @Test
  public void shouldImportOldFileByManufacturerName() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    importTradeItems(TRADE_ITEM_GTIN_HEADERS, TRADE_ITEM_GTIN_RECORDS);

    assertLinked(ORDERABLE_CODE_1, itemManufacturer1);
    assertLinked(ORDERABLE_CODE_2, itemManufacturer2);
    assertLinked(ORDERABLE_CODE_3, itemManufacturer3);
  }

  @Test
  public void shouldKeepManufacturerWhenRowHasNeither() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    importTradeItems(
        Arrays.asList(PRODUCT_CODE, MANUFACTURER_OF_TRADE_ITEM, MANUFACTURER_CODE),
        singletonList(Arrays.asList(ORDERABLE_CODE_2, "", "")));

    assertLinked(ORDERABLE_CODE_2, testManufacturer);
  }

  @Test
  public void shouldKeepManufacturerWhenFileHasNoManufacturerColumns()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    importTradeItems(Arrays.asList(PRODUCT_CODE, "gtin"), Arrays.asList(
        Arrays.asList(ORDERABLE_CODE_2, GTIN_13),
        Arrays.asList(ORDERABLE_CODE_3, GTIN_8)));

    assertLinked(ORDERABLE_CODE_2, testManufacturer);
    assertEquals(GTIN_13_PADDED, fetchImportedTradeItem(ORDERABLE_CODE_2).getGtin().getGtin());
    TradeItem created = fetchImportedTradeItem(ORDERABLE_CODE_3);
    assertNull(created.getManufacturer());
    assertNull(created.getManufacturerOfTradeItem());
  }

  @Test
  public void shouldAssignCommodityTypeFromGenericProductCode()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    final CommodityType commodityType = persistCommodityType();
    createGenericProduct(GENERIC_CODE_1, commodityType);

    importTradeItems(Arrays.asList(PRODUCT_CODE, GENERIC_PRODUCT_CODE),
        singletonList(Arrays.asList(ORDERABLE_CODE_3, GENERIC_CODE_1)));

    assertEquals(commodityType.getClassificationId(),
        classificationId(fetchImportedTradeItem(ORDERABLE_CODE_3),
            commodityType.getClassificationSystem()));
  }

  @Test
  public void shouldKeepClassificationsWhenGenericProductCodeEmpty()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    TradeItem stored = fetchImportedTradeItem(ORDERABLE_CODE_2);
    stored.assignCommodityType("cSys", "cId");
    tradeItemRepository.saveAndFlush(stored);

    importTradeItems(Arrays.asList(PRODUCT_CODE, MANUFACTURER_OF_TRADE_ITEM),
        singletonList(Arrays.asList(ORDERABLE_CODE_2, TEST_MANUFACTURER)));
    importTradeItems(
        Arrays.asList(PRODUCT_CODE, MANUFACTURER_OF_TRADE_ITEM, GENERIC_PRODUCT_CODE),
        singletonList(Arrays.asList(ORDERABLE_CODE_2, TEST_MANUFACTURER, "")));

    TradeItem result = fetchImportedTradeItem(ORDERABLE_CODE_2);
    assertEquals(1, result.getClassifications().size());
    assertEquals("cId", classificationId(result, "cSys"));
  }

  @Test
  public void shouldRejectUnknownGenericProductCode() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    assertTradeItemImportRejected(Arrays.asList(PRODUCT_CODE, GENERIC_PRODUCT_CODE),
        singletonList(Arrays.asList(ORDERABLE_CODE_3, UNKNOWN)), ERROR_GENERIC_PRODUCT_NOT_FOUND);
  }

  @Test
  public void shouldRejectNonGenericProductCode() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    // the orderable with ORDERABLE_CODE_2 carries a trade item, not a commodity type
    assertTradeItemImportRejected(Arrays.asList(PRODUCT_CODE, GENERIC_PRODUCT_CODE),
        singletonList(Arrays.asList(ORDERABLE_CODE_3, ORDERABLE_CODE_2)),
        ERROR_GENERIC_PRODUCT_NOT_COMMODITY_TYPE);
  }

  @Test
  public void shouldRejectUnknownProductCodeAsInvalidFile()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    assertTradeItemImportRejected(Arrays.asList(PRODUCT_CODE, MANUFACTURER_CODE), Arrays.asList(
        Arrays.asList(ORDERABLE_CODE_3, itemManufacturer1.getCode()),
        Arrays.asList(UNKNOWN, itemManufacturer1.getCode())),
        "Orderable with code: " + UNKNOWN + " not found!");
  }

  @Test
  public void shouldRejectMalformedTradeItemIdentifierAsInvalidFile()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    createAndPersistOrderable(UNKNOWN, TEST_NAME, TEST_DISPENSABLE, Pair.of(TRADE_ITEM, "abc"));

    assertTradeItemImportRejected(Arrays.asList(PRODUCT_CODE, MANUFACTURER_CODE), Arrays.asList(
        Arrays.asList(ORDERABLE_CODE_3, itemManufacturer1.getCode()),
        Arrays.asList(UNKNOWN, itemManufacturer1.getCode())),
        "Could not find trade item with id: abc");
  }

  @Test
  public void shouldRejectInvalidGtinBeforeChangingAnyRow()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    assertTradeItemImportRejected(
        Arrays.asList(PRODUCT_CODE, MANUFACTURER_CODE, "gtin"), Arrays.asList(
            Arrays.asList(ORDERABLE_CODE_2, itemManufacturer1.getCode(), ""),
            Arrays.asList(ORDERABLE_CODE_3, itemManufacturer1.getCode(), "123")),
        ERROR_GTIN_INVALID_LENGTH);

    assertLinked(ORDERABLE_CODE_2, testManufacturer);
  }

  @Test
  public void shouldRejectGtinDuplicatedWithinFile() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    assertTradeItemImportRejected(TRADE_ITEM_GTIN_HEADERS, Arrays.asList(
        Arrays.asList(ORDERABLE_CODE_2, ITEM_MANUFACTURER_2, GTIN_13),
        Arrays.asList(ORDERABLE_CODE_3, ITEM_MANUFACTURER_3, GTIN_13_PADDED)),
        ERROR_GTIN_DUPLICATED);

    assertNull(fetchImportedTradeItem(ORDERABLE_CODE_2).getGtin());
  }

  @Test
  public void shouldRejectGtinHeldByAnotherTradeItem() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    TradeItem holder = fetchImportedTradeItem(ORDERABLE_CODE_2);
    holder.setGtin(new Gtin(GTIN_13));
    tradeItemRepository.saveAndFlush(holder);

    assertTradeItemImportRejected(TRADE_ITEM_GTIN_HEADERS, singletonList(
        Arrays.asList(ORDERABLE_CODE_3, ITEM_MANUFACTURER_3, GTIN_13)),
        ERROR_GTIN_DUPLICATED);
  }

  @Test
  public void shouldKeepOwnGtinOnReimport() throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    TradeItem stored = fetchImportedTradeItem(ORDERABLE_CODE_2);
    stored.setGtin(new Gtin(GTIN_13));
    tradeItemRepository.saveAndFlush(stored);

    importTradeItems(TRADE_ITEM_GTIN_HEADERS, singletonList(
        Arrays.asList(ORDERABLE_CODE_2, ITEM_MANUFACTURER_2, GTIN_13)));

    assertEquals(GTIN_13_PADDED, fetchImportedTradeItem(ORDERABLE_CODE_2).getGtin().getGtin());
  }

  @Test
  public void shouldReimportTradeItemExportedUnderTwoProductCodes()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    final Orderable firstVersion = fetchImportedOrderable(ORDERABLE_CODE_2);
    TradeItem stored = fetchImportedTradeItem(ORDERABLE_CODE_2);
    stored.setGtin(new Gtin(GTIN_13));
    tradeItemRepository.saveAndFlush(stored);
    Orderable renamedVersion = new OrderableDataBuilder()
        .withProductCode(Code.code(RENAMED_CODE))
        .withFullProductName(TEST_NAME)
        .withDispensable(TEST_DISPENSABLE)
        .withVersionNumber(firstVersion.getVersionNumber() + 1)
        .withIdentifier(TRADE_ITEM, stored.getId().toString())
        .buildAsNew();
    renamedVersion.setId(firstVersion.getId());
    orderableRepository.saveAndFlush(renamedVersion);
    final String exported = exportTradeItemCsv();
    assertTrue(exportedLine(exported, ORDERABLE_CODE_2).contains(GTIN_13_PADDED));
    assertTrue(exportedLine(exported, RENAMED_CODE).contains(GTIN_13_PADDED));

    dataImportService.importData(zip(TRADE_ITEM_FILE, exported), profiler);

    assertEquals(exported, exportTradeItemCsv());
  }

  @Test
  public void shouldRejectWholeFileBeforeChangingAnyRow()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();

    // rows are processed in product code order, so the valid row comes first
    assertTradeItemImportRejected(Arrays.asList(PRODUCT_CODE, MANUFACTURER_CODE), Arrays.asList(
        Arrays.asList(ORDERABLE_CODE_2, itemManufacturer1.getCode()),
        Arrays.asList(ORDERABLE_CODE_3, UNKNOWN)), ERROR_MANUFACTURER_NOT_FOUND);

    assertLinked(ORDERABLE_CODE_2, testManufacturer);
  }

  @Test
  public void shouldExportManufacturerCodeAndGenericProductCode() throws IOException {
    setUpLinkedAndClassifiedTradeItem();

    String csv = exportTradeItemCsv();

    assertTrue(csv.startsWith(
        "productCode,manufacturerOfTradeItem,gtin,manufacturerCode,genericProductCode\n"));
    assertEquals(String.join(",", ORDERABLE_CODE_2, ITEM_MANUFACTURER_1, "",
        itemManufacturer1.getCode(), GENERIC_CODE_1), exportedLine(csv, ORDERABLE_CODE_2));
  }

  @Test
  public void shouldReimportExportUnchanged() throws IOException, InterruptedException {
    setUpLinkedAndClassifiedTradeItem();
    final String exported = exportTradeItemCsv();

    dataImportService.importData(zip(TRADE_ITEM_FILE, exported), profiler);

    assertEquals(exported, exportTradeItemCsv());
    assertLinked(ORDERABLE_CODE_2, itemManufacturer1);
  }

  @Test
  public void shouldExportGenericProductCodeOfLatestVersionOnly()
      throws IOException, InterruptedException {
    setUpThreeOrderableTradeItemFixture();
    final CommodityType commodityType = persistCommodityType();
    final Orderable olderGeneric = createGenericProduct(GENERIC_CODE_1, commodityType);
    Orderable newerVersion = new OrderableDataBuilder()
        .withProductCode(Code.code(GENERIC_CODE_1))
        .withFullProductName(TEST_NAME)
        .withDispensable(TEST_DISPENSABLE)
        .withVersionNumber(olderGeneric.getVersionNumber() + 1)
        .buildAsNew();
    newerVersion.setId(olderGeneric.getId());
    orderableRepository.saveAndFlush(newerVersion);
    createGenericProduct(GENERIC_CODE_2, commodityType);
    TradeItem stored = fetchImportedTradeItem(ORDERABLE_CODE_2);
    stored.assignCommodityType(commodityType);
    tradeItemRepository.saveAndFlush(stored);

    String exported = exportTradeItemCsv();

    assertTrue(exportedLine(exported, ORDERABLE_CODE_2).endsWith("," + GENERIC_CODE_2));
    dataImportService.importData(zip(TRADE_ITEM_FILE, exported), profiler);
  }

  @Test
  public void shouldIncludeGtinInExportableTradeItemCsvModels() {
    // given a trade item that carries a (short) GTIN, linked to an orderable
    TradeItem tradeItem = new TradeItemDataBuilder()
        .withManufacturer(testManufacturer)
        .buildAsNew();
    tradeItem.setGtin(new Gtin(GTIN_8));
    tradeItemRepository.saveAndFlush(tradeItem);

    createAndPersistOrderable(
        ORDERABLE_CODE_1, TEST_NAME, TEST_DISPENSABLE,
        Pair.of(TRADE_ITEM, tradeItem.getId().toString()));

    // when the shared export projection is read
    List<TradeItemCsvModel> exported = tradeItemRepository.findAllTradeItemCsvModels();

    // then it carries the stored (normalized) GTIN alongside code and manufacturer
    TradeItemCsvModel exportedModel = exported.stream()
        .filter(model -> ORDERABLE_CODE_1.equals(model.getCode()))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no exported model for code " + ORDERABLE_CODE_1));
    assertEquals(GTIN_8_PADDED, exportedModel.getGtin());
    assertEquals(TEST_MANUFACTURER, exportedModel.getManufacturerOfTradeItem());
  }

  private void setUpThreeOrderableTradeItemFixture() {
    final TradeItem persistedTradeItem1 = createAndPersistTradeItem(testManufacturer);
    final TradeItem persistedTradeItem2 = createAndPersistTradeItem(testManufacturer);

    createAndPersistOrderable(
        ORDERABLE_CODE_1, TEST_NAME, TEST_DISPENSABLE,
        Pair.of(COMMODITY_TYPE, persistedTradeItem1.getId().toString()));
    createAndPersistOrderable(
        ORDERABLE_CODE_2, TEST_NAME, TEST_DISPENSABLE,
        Pair.of(TRADE_ITEM, persistedTradeItem2.getId().toString()));
    createAndPersistOrderable(ORDERABLE_CODE_3, TEST_NAME, TEST_DISPENSABLE);
  }

  private void setUpLinkedAndClassifiedTradeItem() {
    setUpThreeOrderableTradeItemFixture();
    final CommodityType commodityType = persistCommodityType();
    createGenericProduct(GENERIC_CODE_1, commodityType);
    TradeItem stored = fetchImportedTradeItem(ORDERABLE_CODE_2);
    stored.assignManufacturer(itemManufacturer1);
    stored.assignCommodityType(commodityType);
    tradeItemRepository.saveAndFlush(stored);
  }

  private CommodityType persistCommodityType() {
    return commodityTypeRepository.save(new CommodityTypeDataBuilder().buildAsNew());
  }

  private Orderable createGenericProduct(String code, CommodityType commodityType) {
    return createAndPersistOrderable(code, TEST_NAME, TEST_DISPENSABLE,
        Pair.of(COMMODITY_TYPE, commodityType.getId().toString()));
  }

  private void importTradeItems(List<String> headers, List<List<String>> rows)
      throws IOException, InterruptedException {
    dataImportService.importData(createZippedCsv(rows, headers, TRADE_ITEM_FILE), profiler);
  }

  private void assertTradeItemImportRejected(List<String> headers, List<List<String>> rows,
      String messageKey) throws IOException, InterruptedException {
    try {
      importTradeItems(headers, rows);
      fail("Expected the import to be rejected with " + messageKey);
    } catch (ValidationMessageException ex) {
      assertEquals(messageKey, ex.asMessage().getKey());
    }
    assertNull(fetchImportedOrderable(ORDERABLE_CODE_3).getTradeItemIdentifier());
  }

  private void assertLinked(String orderableCode, Manufacturer manufacturer) {
    TradeItem tradeItem = fetchImportedTradeItem(orderableCode);
    assertEquals(manufacturer.getId(), tradeItem.getManufacturer().getId());
    assertEquals(manufacturer.getName(), tradeItem.getManufacturerOfTradeItem());
  }

  private String classificationId(TradeItem tradeItem, String classificationSystem) {
    return tradeItem.getClassifications().stream()
        .filter(c -> classificationSystem.equals(c.getClassificationSystem()))
        .map(c -> c.getClassificationId())
        .findFirst()
        .orElse(null);
  }

  private String exportTradeItemCsv() throws IOException {
    byte[] zip = dataExportService.exportData(new DataExportParams(
        ImmutableMap.of(DataExportParams.DATA, TRADE_ITEM, DataExportParams.FORMAT, "csv")));
    try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(zip))) {
      ZipEntry entry;
      while ((entry = input.getNextEntry()) != null) {
        if (TRADE_ITEM_FILE.equals(entry.getName())) {
          ByteArrayOutputStream content = new ByteArrayOutputStream();
          byte[] buffer = new byte[4096];
          int read;
          while ((read = input.read(buffer)) > 0) {
            content.write(buffer, 0, read);
          }
          return new String(content.toByteArray(), StandardCharsets.UTF_8)
              .replace("\r\n", "\n");
        }
      }
    }
    throw new AssertionError("no " + TRADE_ITEM_FILE + " in the export");
  }

  private String exportedLine(String csv, String productCode) {
    return Arrays.stream(csv.split("\n"))
        .filter(line -> line.startsWith(productCode + ","))
        .findFirst()
        .orElseThrow(() -> new AssertionError("no exported line for " + productCode));
  }

  private MockMultipartFile zip(String fileName, String content) throws IOException {
    ByteArrayOutputStream zipOutputStream = new ByteArrayOutputStream();
    try (ZipOutputStream zip = new ZipOutputStream(zipOutputStream)) {
      zip.putNextEntry(new ZipEntry(fileName));
      zip.write(content.getBytes(StandardCharsets.UTF_8));
      zip.closeEntry();
    }
    return new MockMultipartFile(TEST_ZIP, TEST_ZIP,
        "application/zip", zipOutputStream.toByteArray());
  }

  private Orderable fetchImportedOrderable(String orderableCode) {
    return orderableRepository
        .findFirstByProductCodeOrderByIdentityVersionNumberDesc(Code.code(orderableCode));
  }

  private TradeItem fetchImportedTradeItem(String orderableCode) {
    return tradeItemRepository.findById(
        UUID.fromString(fetchImportedOrderable(orderableCode).getTradeItemIdentifier())).get();
  }

  private void assertOrderables(Orderable importedOrderable, String name, String description,
                                long packRoundingThreshold, long packSize,
                                boolean isRoundToZero, Dispensable dispensable) {
    assertEquals(name, importedOrderable.getFullProductName());
    assertEquals(description, importedOrderable.getDescription());
    assertEquals(packRoundingThreshold, importedOrderable.getPackRoundingThreshold());
    assertEquals(packSize, importedOrderable.getNetContent());
    assertEquals(isRoundToZero, importedOrderable.isRoundToZero());
    assertEquals(dispensable, importedOrderable.getDispensable());
  }

  private void assertProgramOrderables(ProgramOrderable importedProgramOrderable, Program program,
                                       Integer dosesPerPatient, boolean active,
                                       OrderableDisplayCategory category, boolean fullSupply,
                                       int displayOrder, Money pricePerPack) {
    assertEquals(program, importedProgramOrderable.getProgram());
    assertEquals(dosesPerPatient, importedProgramOrderable.getDosesPerPatient());
    assertEquals(active, importedProgramOrderable.isActive());
    assertEquals(category, importedProgramOrderable.getOrderableDisplayCategory());
    assertEquals(fullSupply, importedProgramOrderable.isFullSupply());
    assertEquals(displayOrder, importedProgramOrderable.getDisplayOrder());
    assertEquals(pricePerPack, importedProgramOrderable.getPricePerPack());
  }

  private static Dispensable createDispensable(String key, String value) {
    Map<String, String> map = new HashMap<>();
    map.put(key, value);
    DispensableDto dto = new DispensableDto();
    dto.setAttributes(map);
    return Dispensable.createNew(dto);
  }

  private Program createAndPersistProgram(String code) {
    Program program = new ProgramDataBuilder()
        .withCode(code)
        .build();
    programRepository.save(program);
    return program;
  }

  private Orderable createAndPersistOrderable(String code, String name, Dispensable dispensable) {
    Orderable orderable = new OrderableDataBuilder().withProductCode(Code.code(code))
        .withFullProductName(name)
        .withDispensable(dispensable)
        .buildAsNew();
    orderableRepository.saveAndFlush(orderable);
    return orderable;
  }

  private Orderable createAndPersistOrderable(String code, String name, Dispensable dispensable,
                                              Pair<String, Object> identifier) {
    Orderable orderable = new OrderableDataBuilder().withProductCode(Code.code(code))
        .withFullProductName(name)
        .withDispensable(dispensable)
        .withIdentifier(identifier.getFirst(), identifier.getSecond())
        .buildAsNew();
    orderableRepository.saveAndFlush(orderable);
    return orderable;
  }

  private OrderableDisplayCategory createAndPersistOrderableDisplayCategory(String code) {
    OrderableDisplayCategory orderableDisplayCategory =
        new OrderableDisplayCategoryDataBuilder().withCode(Code.code(code)).buildAsNew();
    orderableDisplayCategoryRepository.save(orderableDisplayCategory);
    return orderableDisplayCategory;
  }

  private ProgramOrderable createAndPersistProgramOrderable(
      Program program, Orderable orderable, OrderableDisplayCategory orderableDisplayCategory) {
    ProgramOrderable programOrderable = new ProgramOrderableDataBuilder()
        .withProgram(program).withProduct(orderable).withOrderableDisplayCategory(
              orderableDisplayCategory).buildAsNew();
    programOrderableRepository.saveAndFlush(programOrderable);
    return programOrderable;
  }

  private TradeItem createAndPersistTradeItem(Manufacturer manufacturer) {
    TradeItem tradeItem = new TradeItemDataBuilder()
        .withManufacturer(manufacturer)
        .buildAsNew();
    tradeItemRepository.saveAndFlush(tradeItem);
    return tradeItem;
  }

  private Manufacturer createAndPersistManufacturer(String name) {
    return manufacturerRepository.saveAndFlush(
        new ManufacturerDataBuilder().withName(name).buildAsNew());
  }

  private MockMultipartFile createZippedCsv(List<List<String>> fields,
                                            List<String> headers,
                                            String fileName) throws IOException {
    ByteArrayOutputStream csvOutputStream = new ByteArrayOutputStream();
    OutputStreamWriter csvWriter = new OutputStreamWriter(csvOutputStream);

    CSVPrinter csvPrinter = new CSVPrinter(csvWriter, CSVFormat.DEFAULT);
    csvPrinter.printRecord(headers);
    for (List<String> row: fields) {
      csvPrinter.printRecord(row);
    }
    csvPrinter.close();

    ByteArrayOutputStream zipOutputStream = new ByteArrayOutputStream();
    ZipOutputStream zip = new ZipOutputStream(zipOutputStream);

    ZipEntry zipEntry = new ZipEntry(fileName);
    zip.putNextEntry(zipEntry);
    zip.write(csvOutputStream.toByteArray());
    zip.closeEntry();

    return new MockMultipartFile(TEST_ZIP, TEST_ZIP,
        "application/zip", zipOutputStream.toByteArray());
  }

}
