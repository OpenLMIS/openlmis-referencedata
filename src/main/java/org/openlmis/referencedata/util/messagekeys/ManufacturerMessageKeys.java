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

package org.openlmis.referencedata.util.messagekeys;

public abstract class ManufacturerMessageKeys extends MessageKeys {
  private static final String ERROR = join(SERVICE_ERROR, "manufacturer");
  private static final String CODE = "code";
  private static final String NAME = "name";
  private static final String COUNTRY_CODE = "countryCode";
  private static final String EMAIL = "email";
  private static final String IMPORT = "import";

  public static final String ERROR_NULL = join(ERROR, NULL);
  public static final String ERROR_NOT_FOUND = join(ERROR, NOT_FOUND);
  public static final String ERROR_NOT_FOUND_WITH_ID = join(ERROR, NOT_FOUND, WITH, ID);
  public static final String ERROR_CODE_REQUIRED = join(ERROR, CODE, REQUIRED);
  public static final String ERROR_CODE_DUPLICATED = join(ERROR, CODE, DUPLICATED);
  public static final String ERROR_NAME_REQUIRED = join(ERROR, NAME, REQUIRED);
  public static final String ERROR_NAME_TOO_LONG = join(ERROR, NAME, "tooLong");
  public static final String ERROR_NAME_DUPLICATED = join(ERROR, NAME, DUPLICATED);
  public static final String ERROR_COUNTRY_CODE_REQUIRED = join(ERROR, COUNTRY_CODE, REQUIRED);
  public static final String ERROR_COUNTRY_CODE_INVALID = join(ERROR, COUNTRY_CODE, INVALID);
  public static final String ERROR_COUNTRY_CODE_UNKNOWN_NOT_ALLOWED =
      join(ERROR, COUNTRY_CODE, "unknownNotAllowed");
  public static final String ERROR_EMAIL_INVALID = join(ERROR, EMAIL, INVALID);
  public static final String ERROR_IMPORT_DUPLICATED_CODE = join(ERROR, IMPORT, CODE, DUPLICATED);
  public static final String ERROR_IMPORT_DUPLICATED_NAME = join(ERROR, IMPORT, NAME, DUPLICATED);
}
