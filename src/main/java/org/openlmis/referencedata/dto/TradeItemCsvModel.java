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

package org.openlmis.referencedata.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.openlmis.referencedata.web.csv.model.ImportField;

/**
 * This class represents the data model retrieved from the db for the data export functionality.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class TradeItemCsvModel {

  private static final String PRODUCT_CODE = "productCode";
  private static final String MANUFACTURER_OF_TRADE_ITEM = "manufacturerOfTradeItem";
  private static final String GTIN = "gtin";
  private static final String MANUFACTURER_CODE = "manufacturerCode";
  private static final String GENERIC_PRODUCT_CODE = "genericProductCode";

  // Field order must match the @ConstructorResult column order in
  // TradeItem.findAllTradeItemCsvModels: the CSV export projection maps by @AllArgsConstructor.
  @ImportField(name = PRODUCT_CODE, type = "code", mandatory = true)
  private String code;

  @ImportField(name = MANUFACTURER_OF_TRADE_ITEM)
  private String manufacturerOfTradeItem;

  @ImportField(name = GTIN)
  private String gtin;

  @ImportField(name = MANUFACTURER_CODE)
  private String manufacturerCode;

  @ImportField(name = GENERIC_PRODUCT_CODE)
  private String genericProductCode;

}
