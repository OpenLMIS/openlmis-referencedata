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
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.common.collect.ImmutableMap;
import com.google.common.util.concurrent.MoreExecutors;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.persistence.EntityManager;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.openlmis.referencedata.Application;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.ImportResponseDto;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.testbuilder.TradeItemDataBuilder;
import org.openlmis.referencedata.util.EasyBatchUtils;
import org.openlmis.referencedata.util.TransactionUtils;
import org.openlmis.referencedata.util.messagekeys.ManufacturerMessageKeys;
import org.openlmis.referencedata.web.export.DataExportParams;
import org.slf4j.profiler.Profiler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;

@RunWith(SpringRunner.class)
@SpringBootTest(classes = {Application.class, DataImportService.class})
@ActiveProfiles({"test", "test-run"})
@Transactional
@SuppressWarnings("PMD.TooManyMethods")
public class ManufacturerImportPersisterIntegrationTest {

  private static final String HEADER = "code,name,countryCode,active,address,email\n";
  private static final String MERCK_CODE = "MERCK";
  private static final String MERCK_NAME = "Merck";
  private static final String MERCK_ROW = "MERCK,Merck,us,,Rahway,info@merck.com\n";

  @Autowired private ManufacturerImportPersister persister;
  @Autowired private ManufacturerRepository repository;
  @Autowired private DataExportService dataExportService;
  @Autowired private TradeItemRepository tradeItemRepository;
  @Autowired private EntityManager entityManager;

  @Mock
  private TransactionUtils transactionUtils;

  @Before
  public void setUp() {
    ReflectionTestUtils.setField(
        persister, "importExecutorService", MoreExecutors.newDirectExecutorService());
    ReflectionTestUtils.setField(persister, "transactionUtils", transactionUtils);
    when(transactionUtils.runInOwnTransaction(any(Supplier.class)))
        .thenAnswer(invocation -> ((Supplier) invocation.getArgument(0)).get());
  }

  @Test
  public void shouldCreateNewManufacturers() throws InterruptedException {
    ImportResponseDto.ImportDetails details = importCsv(HEADER + MERCK_ROW);

    assertEquals(Integer.valueOf(1), details.getTotalEntriesCount());
    assertEquals(Integer.valueOf(1), details.getSuccessfulEntriesCount());
    Manufacturer merck = repository.findByCodeIgnoreCase(MERCK_CODE)
        .orElseThrow(AssertionError::new);
    assertEquals(MERCK_NAME, merck.getName());
    assertEquals("US", merck.getCountryCode());
    assertTrue(merck.isActive());
    assertEquals("Rahway", merck.getAddress());
    assertEquals("info@merck.com", merck.getEmail());
  }

  @Test
  public void shouldUpdateExistingManufacturerByCodeIgnoringCase() throws InterruptedException {
    repository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode(MERCK_CODE)
        .withName(MERCK_NAME)
        .withCountryCode("US")
        .withActive(false)
        .withExtraData(ImmutableMap.of("key", "value"))
        .buildAsNew());

    importCsv(HEADER + "merck,Merck & Co.,US,,,\n");

    assertEquals(1, repository.count());
    Manufacturer merck = repository.findByCodeIgnoreCase(MERCK_CODE)
        .orElseThrow(AssertionError::new);
    assertEquals("Merck & Co.", merck.getName());
    assertFalse(merck.isActive());
    assertEquals(ImmutableMap.of("key", "value"), merck.getExtraData());
  }

  @Test
  public void shouldRenameLinkedTradeItemsOnReimport() throws InterruptedException {
    Manufacturer merck = repository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode(MERCK_CODE)
        .withName(MERCK_NAME)
        .withCountryCode("US")
        .buildAsNew());
    final TradeItem tradeItem = tradeItemRepository.saveAndFlush(new TradeItemDataBuilder()
        .withManufacturer(merck)
        .buildAsNew());

    importCsv(HEADER + "MERCK,Merck & Co.,US,,,\n");
    entityManager.flush();
    entityManager.clear();

    TradeItem result = tradeItemRepository.findById(tradeItem.getId())
        .orElseThrow(AssertionError::new);
    assertEquals("Merck & Co.", result.getManufacturerOfTradeItem());
    assertEquals(merck.getId(), result.getManufacturer().getId());
  }

  @Test
  public void shouldRejectInvalidRowAndPersistNothing() throws InterruptedException {
    assertImportRejected(HEADER + MERCK_ROW + "ACME,Acme,XX,,,\n",
        ManufacturerMessageKeys.ERROR_COUNTRY_CODE_INVALID);
  }

  @Test
  public void shouldRejectUnknownCountryOnCreate() throws InterruptedException {
    assertImportRejected(HEADER + "ACME,Acme,ZZ,,,\n",
        ManufacturerMessageKeys.ERROR_COUNTRY_CODE_UNKNOWN_NOT_ALLOWED);
  }

  @Test
  public void shouldRejectDuplicateCodeInFileAndPersistNothing() throws InterruptedException {
    StringBuilder csv = new StringBuilder(HEADER).append("ACME,Acme,US,,,\n");
    for (int i = 0; i <= EasyBatchUtils.DEFAULT_BATCH_SIZE; i++) {
      csv.append("CODE").append(i).append(",Name ").append(i).append(",US,,,\n");
    }
    csv.append("acme,Acme Two,US,,,\n");

    assertImportRejected(csv.toString(), ManufacturerMessageKeys.ERROR_IMPORT_DUPLICATED_CODE);
  }

  @Test
  public void shouldRejectDuplicateNameInFileAndPersistNothing() throws InterruptedException {
    assertImportRejected(HEADER + "ACME,Acme,US,,,\n" + "ACME2, acme ,US,,,\n",
        ManufacturerMessageKeys.ERROR_IMPORT_DUPLICATED_NAME);
  }

  @Test
  public void shouldExportManufacturersWithMapping() throws IOException {
    repository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode("SANOFI").withName("sanofi").withCountryCode("FR").buildAsNew());
    repository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode(MERCK_CODE).withName(MERCK_NAME).withCountryCode("US")
        .withAddress("Rahway").withEmail("info@merck.com").buildAsNew());

    Map<String, String> files = unzip(dataExportService.exportData(new DataExportParams(
        ImmutableMap.of(DataExportParams.DATA, "manufacturer", DataExportParams.FORMAT, "csv"))));

    assertEquals("code,name,countryCode,active,address,email\n"
            + "MERCK,Merck,US,true,Rahway,info@merck.com\n"
            + "SANOFI,sanofi,FR,true,,\n",
        files.get("manufacturer.csv").replace("\r\n", "\n"));
    assertTrue(files.containsKey("manufacturer_mapping.csv"));
  }

  private ImportResponseDto.ImportDetails importCsv(String csv) throws InterruptedException {
    InputStream stream = new ByteArrayInputStream(csv.getBytes(StandardCharsets.UTF_8));
    return persister.processAndPersist(stream, mock(Profiler.class));
  }

  private void assertImportRejected(String csv, String messageKey) throws InterruptedException {
    try {
      importCsv(csv);
      fail("Expected the import to be rejected with " + messageKey);
    } catch (ValidationMessageException ex) {
      assertEquals(messageKey, ex.asMessage().getKey());
    }
    assertEquals(0, repository.count());
  }

  private Map<String, String> unzip(byte[] zip) throws IOException {
    Map<String, String> files = new HashMap<>();
    try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(zip))) {
      ZipEntry entry;
      while ((entry = input.getNextEntry()) != null) {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int read;
        while ((read = input.read(buffer)) > 0) {
          content.write(buffer, 0, read);
        }
        files.put(entry.getName(), new String(content.toByteArray(), StandardCharsets.UTF_8));
      }
    }
    return files;
  }
}
