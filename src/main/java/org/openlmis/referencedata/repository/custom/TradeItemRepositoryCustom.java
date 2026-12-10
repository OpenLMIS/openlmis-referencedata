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

package org.openlmis.referencedata.repository.custom;

import java.util.Set;
import java.util.UUID;
import org.openlmis.referencedata.domain.TradeItem;

public interface TradeItemRepositoryCustom {

  Iterable<TradeItem> findByClassificationId(String classificationId);

  Iterable<TradeItem> findByClassificationIdLike(String classificationId);

  /**
   * Finds trade items matching every given filter. A null classification id or an empty set of
   * manufacturer ids leaves that filter out.
   *
   * @param classificationId the classification id, matched fully or as a substring
   * @param fullMatch        whether the classification id must match fully
   * @param manufacturerIds  ids of the manufacturers the trade items must be linked to
   * @return the matching trade items
   */
  Iterable<TradeItem> search(String classificationId, boolean fullMatch,
      Set<UUID> manufacturerIds);
}
