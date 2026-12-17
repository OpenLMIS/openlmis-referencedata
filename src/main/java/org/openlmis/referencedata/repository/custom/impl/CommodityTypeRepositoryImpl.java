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

import static org.openlmis.referencedata.util.messagekeys.CommodityTypeMessageKeys.ERROR_INVALID_SORTING_COLUMN;

import java.util.ArrayList;
import java.util.List;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Expression;
import javax.persistence.criteria.JoinType;
import javax.persistence.criteria.Order;
import javax.persistence.criteria.Path;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.openlmis.referencedata.domain.CommodityType;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.custom.CommodityTypeRepositoryCustom;
import org.openlmis.referencedata.service.CommodityTypeSearchParams;
import org.openlmis.referencedata.util.Pagination;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

public class CommodityTypeRepositoryImpl implements CommodityTypeRepositoryCustom {

  private static final String ID = "id";
  private static final String NAME = "name";
  private static final String CLASSIFICATION_SYSTEM = "classificationSystem";
  private static final String CLASSIFICATION_ID = "classificationId";
  private static final String PARENT = "parent";
  private static final String PARENT_NAME = "parent.name";
  private static final char ESCAPE = '\\';

  @PersistenceContext
  private EntityManager entityManager;

  /**
   * Finds commodity types matching every given parameter. Name and classification ID match any
   * part and the classification system matches the whole value, all ignoring case; the parent ID
   * matches direct children only. Sorts ignoring case by the pageable's sort, or by name if it has
   * none; the ID breaks ties, so that pages never overlap.
   */
  @Override
  public Page<CommodityType> search(CommodityTypeSearchParams searchParams, Pageable pageable) {
    CriteriaBuilder builder = entityManager.getCriteriaBuilder();

    CriteriaQuery<CommodityType> query = builder.createQuery(CommodityType.class);
    Root<CommodityType> root = query.from(CommodityType.class);
    root.fetch(PARENT, JoinType.LEFT);
    query.select(root)
        .where(buildPredicate(builder, root, searchParams))
        .orderBy(buildOrders(builder, root, pageable.getSort()));

    CriteriaQuery<Long> countQuery = builder.createQuery(Long.class);
    Root<CommodityType> countRoot = countQuery.from(CommodityType.class);
    countQuery.select(builder.count(countRoot))
        .where(buildPredicate(builder, countRoot, searchParams));
    Long count = entityManager.createQuery(countQuery).getSingleResult();

    Pair<Integer, Integer> maxAndFirst = PageableUtil.querysMaxAndFirstResult(pageable);
    List<CommodityType> result = entityManager.createQuery(query)
        .setMaxResults(maxAndFirst.getLeft())
        .setFirstResult(maxAndFirst.getRight())
        .getResultList();

    return Pagination.getPage(result, pageable, count);
  }

  private Predicate buildPredicate(CriteriaBuilder builder, Root<CommodityType> root,
      CommodityTypeSearchParams params) {
    Predicate predicate = builder.conjunction();

    if (StringUtils.isNotBlank(params.getName())) {
      predicate = builder.and(predicate, contains(builder, root.get(NAME), params.getName()));
    }

    if (StringUtils.isNotBlank(params.getClassificationSystem())) {
      predicate = builder.and(predicate, builder.equal(
          builder.upper(root.get(CLASSIFICATION_SYSTEM)),
          params.getClassificationSystem().trim().toUpperCase()));
    }

    if (StringUtils.isNotBlank(params.getClassificationId())) {
      predicate = builder.and(predicate,
          contains(builder, root.get(CLASSIFICATION_ID), params.getClassificationId()));
    }

    if (params.getParentId() != null) {
      predicate = builder.and(predicate,
          builder.equal(root.get(PARENT).get(ID), params.getParentId()));
    }

    return predicate;
  }

  private Predicate contains(CriteriaBuilder builder, Expression<String> path, String value) {
    String escaped = value.trim().toUpperCase()
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_");
    return builder.like(builder.upper(path), "%" + escaped + "%", ESCAPE);
  }

  private List<Order> buildOrders(CriteriaBuilder builder, Root<CommodityType> root, Sort sort) {
    List<Order> orders = new ArrayList<>();
    for (Sort.Order order : sort.and(Sort.by(NAME))) {
      Expression<String> expression = builder.upper(getSortPath(root, order.getProperty()));
      orders.add(order.isAscending() ? builder.asc(expression) : builder.desc(expression));
    }
    orders.add(builder.asc(root.get(ID)));
    return orders;
  }

  private Path<String> getSortPath(Root<CommodityType> root, String property) {
    switch (property) {
      case NAME:
      case CLASSIFICATION_SYSTEM:
      case CLASSIFICATION_ID:
        return root.get(property);
      case PARENT_NAME:
        return root.join(PARENT, JoinType.LEFT).get(NAME);
      default:
        throw new ValidationMessageException(ERROR_INVALID_SORTING_COLUMN, property);
    }
  }
}
