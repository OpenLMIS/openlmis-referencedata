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

import static java.util.stream.Collectors.toList;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.common.collect.ImmutableSet;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.Test;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.service.ManufacturerSearchParams;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

@SuppressWarnings("PMD.TooManyMethods")
public class ManufacturerRepositoryIntegrationTest
    extends BaseCrudRepositoryIntegrationTest<Manufacturer> {

  private static final String MERCK_CODE = "MERCK";
  private static final String MERCK = "Merck";
  private static final String SANOFI_CODE = "SANOFI";
  private static final String SANOFI = "sanofi";
  private static final String ACME_CODE = "ACME";
  private static final String ACME = "Acme";
  private static final String US = "US";
  private static final String FR = "FR";
  private static final String SERUM_CODE = "SERUM";
  private static final String SERUM = "Serum Institute of India";
  private static final String IN = "IN";

  private final Pageable pageable = PageRequest.of(0, 10);

  @Autowired
  private ManufacturerRepository repository;

  @Override
  ManufacturerRepository getRepository() {
    return repository;
  }

  @Override
  Manufacturer generateInstance() {
    return new ManufacturerDataBuilder().buildAsNew();
  }

  @Test
  public void shouldSearchByPartialNameIgnoringCase() {
    Manufacturer serum = save(SERUM_CODE, SERUM, IN, true);
    save(MERCK_CODE, MERCK, US, true);

    Page<Manufacturer> result = repository.search(
        new ManufacturerSearchParams(null, null, "sER", null, null), pageable);

    assertEquals(Collections.singletonList(serum), result.getContent());
  }

  @Test
  public void shouldSearchByExactCodeIgnoringCase() {
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);

    assertEquals(Collections.singletonList(merck), repository.search(
        new ManufacturerSearchParams(null, "merck", null, null, null), pageable).getContent());
    assertTrue(repository.search(
        new ManufacturerSearchParams(null, "MER", null, null, null), pageable).isEmpty());
  }

  @Test
  public void shouldSearchByIds() {
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);
    Manufacturer sanofi = save(SANOFI_CODE, SANOFI, FR, true);
    save(ACME_CODE, ACME, US, true);

    Page<Manufacturer> result = repository.search(new ManufacturerSearchParams(
        ImmutableSet.of(merck.getId(), sanofi.getId()), null, null, null, null), pageable);

    assertEquals(Arrays.asList(merck, sanofi), result.getContent());
  }

  @Test
  public void shouldSearchByCountryCodeIgnoringCase() {
    Manufacturer sanofi = save(SANOFI_CODE, SANOFI, FR, true);
    save(MERCK_CODE, MERCK, US, true);

    Page<Manufacturer> result = repository.search(
        new ManufacturerSearchParams(null, null, null, "fr", null), pageable);

    assertEquals(Collections.singletonList(sanofi), result.getContent());
  }

  @Test
  public void shouldSearchByActiveFlag() {
    save(MERCK_CODE, MERCK, US, true);
    Manufacturer inactive = save(ACME_CODE, ACME, US, false);

    Page<Manufacturer> result = repository.search(
        new ManufacturerSearchParams(null, null, null, null, false), pageable);

    assertEquals(Collections.singletonList(inactive), result.getContent());
  }

  @Test
  public void shouldCombineFilters() {
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);
    save(ACME_CODE, ACME, US, false);
    save(SANOFI_CODE, SANOFI, FR, true);

    Page<Manufacturer> result = repository.search(
        new ManufacturerSearchParams(null, null, "m", US, true), pageable);

    assertEquals(Collections.singletonList(merck), result.getContent());
  }

  @Test
  public void shouldSortByNameIgnoringCase() {
    Manufacturer serum = save(SERUM_CODE, SERUM, IN, true);
    Manufacturer sanofi = save(SANOFI_CODE, SANOFI, FR, true);
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);

    List<String> names = repository.search(
            new ManufacturerSearchParams(null, null, null, null, null), pageable)
        .getContent().stream().map(Manufacturer::getName).collect(toList());

    assertEquals(
        Arrays.asList(merck.getName(), sanofi.getName(), serum.getName()), names);
  }

  @Test
  public void shouldPageAndCount() {
    save(MERCK_CODE, MERCK, US, true);
    save(SANOFI_CODE, SANOFI, FR, true);
    Manufacturer serum = save(SERUM_CODE, SERUM, IN, true);

    Page<Manufacturer> result = repository.search(
        new ManufacturerSearchParams(null, null, null, null, null), PageRequest.of(1, 2));

    assertEquals(3, result.getTotalElements());
    assertEquals(Collections.singletonList(serum), result.getContent());
  }

  @Test(expected = DataIntegrityViolationException.class)
  public void shouldRejectDuplicateCodeIgnoringCase() {
    save(ACME_CODE, ACME, US, true);
    repository.saveAndFlush(
        new ManufacturerDataBuilder().withCode("acme").withName("Other").buildAsNew());
  }

  @Test(expected = DataIntegrityViolationException.class)
  public void shouldRejectDuplicateTrimmedNameIgnoringCase() {
    save(ACME_CODE, ACME, US, true);
    repository.saveAndFlush(
        new ManufacturerDataBuilder().withCode("OTHER").withName(" ACME ").buildAsNew());
  }

  @Test
  public void shouldFindByCodeIgnoringCase() {
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);

    assertEquals(merck, repository.findByCodeIgnoreCase("merck").orElse(null));
    assertTrue(repository.existsByCodeIgnoreCase(MERCK));
    assertFalse(repository.existsByCodeIgnoreCaseAndIdIsNot("merck", merck.getId()));
  }

  @Test
  public void shouldFindByTrimmedNameIgnoringCase() {
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);

    assertTrue(repository.existsByTrimmedName(" merck "));
    assertFalse(repository.existsByTrimmedName("Merc"));
    assertFalse(repository.existsByTrimmedNameAndIdIsNot(" MERCK", merck.getId()));
  }

  @Test
  public void shouldFindManufacturerByTrimmedNameIgnoringCase() {
    Manufacturer merck = save(MERCK_CODE, MERCK, US, true);
    save(SANOFI_CODE, SANOFI, FR, true);

    assertEquals(Optional.of(merck), repository.findByTrimmedName("  MERCK "));
    assertEquals(Optional.empty(), repository.findByTrimmedName("Merck & Co"));
  }

  private Manufacturer save(String code, String name, String countryCode, boolean active) {
    return repository.saveAndFlush(new ManufacturerDataBuilder()
        .withCode(code)
        .withName(name)
        .withCountryCode(countryCode)
        .withActive(active)
        .buildAsNew());
  }
}
