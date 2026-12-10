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

package org.openlmis.referencedata.validate;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class EmailFormatTest {

  @Test
  public void shouldAcceptWellFormedAddresses() {
    assertTrue(EmailFormat.isValid("info@merck.com"));
    assertTrue(EmailFormat.isValid("first.last+tag@sub.example.org"));
  }

  @Test
  public void shouldRejectMalformedAddresses() {
    assertFalse(EmailFormat.isValid("a@b"));
    assertFalse(EmailFormat.isValid("no-at-sign.com"));
    assertFalse(EmailFormat.isValid("two@@example.com"));
    assertFalse(EmailFormat.isValid("space in@example.com"));
  }

  @Test
  public void shouldRejectNull() {
    assertFalse(EmailFormat.isValid(null));
  }
}
