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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;

@RunWith(SpringRunner.class)
@SpringBootTest
@ActiveProfiles({"test", "test-run"})
@Transactional
@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemManufacturerMigrationIntegrationTest {

  private static final String CONVERSION =
      "db/migration/20261210180000001__link_trade_items_to_manufacturers.sql";

  private static final String MERCK = "Merck";
  private static final String ACME = "Acme";

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private ManufacturerRepository manufacturerRepository;

  @Test
  public void shouldNullBlankText() throws IOException {
    final UUID empty = insertTradeItem("");
    final UUID spaces = insertTradeItem("   ");
    final UUID otherWhitespace = insertTradeItem(" \t\r\n ");

    runConversion();

    assertNull(textOf(empty));
    assertNull(manufacturerIdOf(empty));
    assertNull(textOf(spaces));
    assertNull(manufacturerIdOf(spaces));
    assertNull(textOf(otherWhitespace));
    assertNull(manufacturerIdOf(otherWhitespace));
  }

  @Test
  public void shouldCreateOneManufacturerPerCaseInsensitiveName() throws IOException {
    final UUID first = insertTradeItem(MERCK);
    final UUID second = insertTradeItem("MERCK ");
    final UUID third = insertTradeItem(MERCK);

    runConversion();

    List<Map<String, Object>> created = manufacturersNamedIgnoringCase(MERCK);
    assertEquals(1, created.size());
    Map<String, Object> merck = created.get(0);
    assertEquals(MERCK, merck.get("name"));
    assertEquals("MERCK", merck.get("code"));
    assertEquals("ZZ", merck.get("countrycode"));
    assertEquals(true, merck.get("active"));

    for (UUID tradeItem : new UUID[] {first, second, third}) {
      assertEquals(merck.get("id"), manufacturerIdOf(tradeItem));
      assertEquals(MERCK, textOf(tradeItem));
    }
  }

  @Test
  public void shouldReuseExistingManufacturerByName() throws IOException {
    Manufacturer gsk = manufacturerRepository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode("GSK").withName("GlaxoSmithKline").withCountryCode("GB").buildAsNew());
    UUID tradeItem = insertTradeItem("glaxosmithkline");

    runConversion();

    assertEquals(1, manufacturersNamedIgnoringCase("GlaxoSmithKline").size());
    assertEquals(gsk.getId(), manufacturerIdOf(tradeItem));
    assertEquals("GlaxoSmithKline", textOf(tradeItem));
  }

  @Test
  public void shouldSuffixCollidingCodes() throws IOException {
    manufacturerRepository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode("ACME").withName("Acme Corp").buildAsNew());
    final UUID acme = insertTradeItem(ACME);
    final UUID acmeBang = insertTradeItem("ACME!");

    runConversion();

    assertEquals("ACME_2", codeOfManufacturer("ACME!"));
    assertEquals("ACME_3", codeOfManufacturer(ACME));
    assertEquals(ACME, textOf(acme));
    assertEquals("ACME!", textOf(acmeBang));
  }

  @Test
  public void shouldDeriveCodeForNameWithoutAlphanumerics() throws IOException {
    UUID tradeItem = insertTradeItem("***");

    runConversion();

    assertEquals("MANUFACTURER", codeOfManufacturer("***"));
    assertEquals("***", textOf(tradeItem));
  }

  @Test
  public void shouldBeIdempotent() throws IOException {
    insertTradeItem(MERCK);
    insertTradeItem("merck");
    insertTradeItem(" ");
    insertTradeItem(ACME);

    runConversion();
    List<Map<String, Object>> manufacturers = allManufacturers();
    List<Map<String, Object>> tradeItems = allTradeItems();

    runConversion();

    assertEquals(manufacturers, allManufacturers());
    assertEquals(tradeItems, allTradeItems());
  }

  private UUID insertTradeItem(String text) {
    UUID id = UUID.randomUUID();
    jdbcTemplate.update("INSERT INTO referencedata.trade_items (id, manufactureroftradeitem)"
        + " VALUES (?, ?)", id, text);
    return id;
  }

  private void runConversion() throws IOException {
    jdbcTemplate.execute(StreamUtils.copyToString(
        new ClassPathResource(CONVERSION).getInputStream(), StandardCharsets.UTF_8));
  }

  private String textOf(UUID tradeItem) {
    return jdbcTemplate.queryForObject("SELECT manufactureroftradeitem"
        + " FROM referencedata.trade_items WHERE id = ?", String.class, tradeItem);
  }

  private UUID manufacturerIdOf(UUID tradeItem) {
    return jdbcTemplate.queryForObject("SELECT manufacturerid"
        + " FROM referencedata.trade_items WHERE id = ?", UUID.class, tradeItem);
  }

  private String codeOfManufacturer(String name) {
    return jdbcTemplate.queryForObject("SELECT code FROM referencedata.manufacturers"
        + " WHERE name = ?", String.class, name);
  }

  private List<Map<String, Object>> manufacturersNamedIgnoringCase(String name) {
    return jdbcTemplate.queryForList("SELECT * FROM referencedata.manufacturers"
        + " WHERE UPPER(TRIM(name)) = UPPER(TRIM(?))", name);
  }

  private List<Map<String, Object>> allManufacturers() {
    return jdbcTemplate.queryForList("SELECT id, code, name, countrycode, active"
        + " FROM referencedata.manufacturers ORDER BY id");
  }

  private List<Map<String, Object>> allTradeItems() {
    return jdbcTemplate.queryForList("SELECT id, manufacturerid, manufactureroftradeitem"
        + " FROM referencedata.trade_items ORDER BY id");
  }
}
