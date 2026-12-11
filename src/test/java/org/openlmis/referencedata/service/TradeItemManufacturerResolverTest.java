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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.fail;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.testbuilder.ManufacturerDataBuilder;
import org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys;

@RunWith(MockitoJUnitRunner.class)
@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemManufacturerResolverTest {

  private static final String MERCK = "Merck";

  @Mock
  private ManufacturerRepository repository;

  @InjectMocks
  private TradeItemManufacturerResolver resolver;

  private final Manufacturer merck = new ManufacturerDataBuilder()
      .withCode("MERCK").withName(MERCK).build();
  private final Manufacturer inactive = new ManufacturerDataBuilder()
      .withCode("OLD").withName("Old Pharma").withActive(false).build();

  @Test
  public void shouldResolveById() {
    when(repository.findById(merck.getId())).thenReturn(Optional.of(merck));

    assertSame(merck, resolver.resolve(merck.getId(), null, null, null));
  }

  @Test
  public void shouldResolveByCodeWhenNoId() {
    when(repository.findByCodeIgnoreCase("merck")).thenReturn(Optional.of(merck));

    assertSame(merck, resolver.resolve(null, "merck", null, null));
  }

  @Test
  public void shouldResolveByNameWhenNeitherGiven() {
    when(repository.findByTrimmedName(" merck ")).thenReturn(Optional.of(merck));

    assertSame(merck, resolver.resolve(null, null, " merck ", null));
  }

  @Test
  public void shouldReturnNullWhenNothingGiven() {
    assertNull(resolver.resolve(null, null, null, null));
    assertNull(resolver.resolve(null, " ", "  ", null));
    verify(repository, never()).findByTrimmedName(any());
  }

  @Test
  public void shouldPreferIdOverNameWhenBothGiven() {
    when(repository.findById(merck.getId())).thenReturn(Optional.of(merck));

    assertSame(merck, resolver.resolve(merck.getId(), null, "Other", null));
    verify(repository, never()).findByTrimmedName(any());
  }

  @Test
  public void shouldRejectUnknownId() {
    UUID unknown = UUID.randomUUID();
    when(repository.findById(unknown)).thenReturn(Optional.empty());

    assertRejected(TradeItemMessageKeys.ERROR_MANUFACTURER_NOT_FOUND, unknown.toString(),
        () -> resolver.resolve(unknown, null, null, null));
  }

  @Test
  public void shouldRejectUnknownCode() {
    when(repository.findByCodeIgnoreCase("NOPE")).thenReturn(Optional.empty());

    assertRejected(TradeItemMessageKeys.ERROR_MANUFACTURER_NOT_FOUND, "NOPE",
        () -> resolver.resolve(null, "NOPE", null, null));
  }

  @Test
  public void shouldRejectUnknownName() {
    when(repository.findByTrimmedName("Unknown Co")).thenReturn(Optional.empty());

    assertRejected(TradeItemMessageKeys.ERROR_MANUFACTURER_NAME_NOT_REGISTERED, "Unknown Co",
        () -> resolver.resolve(null, null, "Unknown Co", null));
  }

  @Test
  public void shouldRejectInactiveManufacturer() {
    when(repository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

    assertRejected(TradeItemMessageKeys.ERROR_MANUFACTURER_INACTIVE, "OLD",
        () -> resolver.resolve(inactive.getId(), null, null, merck));
  }

  @Test
  public void shouldAcceptInactiveCurrentManufacturerById() {
    when(repository.findById(inactive.getId())).thenReturn(Optional.of(inactive));

    assertSame(inactive, resolver.resolve(inactive.getId(), null, null, inactive));
  }

  @Test
  public void shouldAcceptInactiveCurrentManufacturerByName() {
    when(repository.findByTrimmedName("Old Pharma")).thenReturn(Optional.of(inactive));

    assertSame(inactive, resolver.resolve(null, null, "Old Pharma", inactive));
  }

  private void assertRejected(String key, String parameter, Runnable call) {
    try {
      call.run();
      fail("expected " + key);
    } catch (ValidationMessageException ex) {
      assertEquals(key + ": " + parameter, ex.asMessage().toString());
    }
  }
}
