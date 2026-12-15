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

package org.openlmis.referencedata.repository.custom.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Join;
import javax.persistence.criteria.JoinType;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.domain.TradeItemClassification;
import org.openlmis.referencedata.repository.custom.TradeItemRepositoryCustom;

public class TradeItemRepositoryImpl implements TradeItemRepositoryCustom {

  private static final String CLASSIFICATION_ID = "classificationId";
  private static final String CLASSIFICATIONS = "classifications";
  private static final String MANUFACTURER = "manufacturer";
  private static final String ID = "id";

  @PersistenceContext
  private EntityManager entityManager;

  @Override
  public Iterable<TradeItem> findByClassificationId(String classificationId) {
    return search(classificationId, true, null);
  }

  @Override
  public Iterable<TradeItem> findByClassificationIdLike(String classificationId) {
    return search(classificationId, false, null);
  }

  @Override
  public Iterable<TradeItem> search(String classificationId, boolean fullMatch,
      Set<UUID> manufacturerIds) {
    CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
    CriteriaQuery<TradeItem> query = criteriaBuilder.createQuery(TradeItem.class);
    Root<TradeItem> tiRoot = query.from(TradeItem.class);
    List<Predicate> predicates = new ArrayList<>();

    if (classificationId != null) {
      Join<TradeItem, TradeItemClassification> join = tiRoot.join(CLASSIFICATIONS, JoinType.LEFT);
      query.groupBy(tiRoot);
      predicates.add(fullMatch
          ? criteriaBuilder.equal(join.get(CLASSIFICATION_ID), classificationId)
          : criteriaBuilder.like(join.get(CLASSIFICATION_ID), '%' + classificationId + '%'));
    }
    if (manufacturerIds != null && !manufacturerIds.isEmpty()) {
      predicates.add(tiRoot.get(MANUFACTURER).get(ID).in(manufacturerIds));
    }

    query.where(predicates.toArray(new Predicate[0]));
    return entityManager.createQuery(query).getResultList();
  }
}
