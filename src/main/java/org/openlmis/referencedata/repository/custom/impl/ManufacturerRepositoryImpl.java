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

import static org.apache.commons.collections4.CollectionUtils.isNotEmpty;

import java.util.List;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.repository.custom.ManufacturerRepositoryCustom;
import org.openlmis.referencedata.service.ManufacturerSearchParams;
import org.openlmis.referencedata.util.Pagination;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class ManufacturerRepositoryImpl implements ManufacturerRepositoryCustom {

  private static final String NAME = "name";

  @PersistenceContext
  private EntityManager entityManager;

  /**
   * Finds manufacturers matching every given parameter, ordered by name ignoring case. Name
   * matches any part, ignoring case; code and country code match whole values, ignoring case.
   * The pageable's sort is not applied.
   */
  @Override
  public Page<Manufacturer> search(ManufacturerSearchParams searchParams, Pageable pageable) {
    CriteriaBuilder builder = entityManager.getCriteriaBuilder();

    CriteriaQuery<Long> countQuery = builder.createQuery(Long.class);
    Root<Manufacturer> countRoot = countQuery.from(Manufacturer.class);
    countQuery.select(builder.count(countRoot))
        .where(buildPredicate(builder, countRoot, searchParams));
    Long count = entityManager.createQuery(countQuery).getSingleResult();

    CriteriaQuery<Manufacturer> query = builder.createQuery(Manufacturer.class);
    Root<Manufacturer> root = query.from(Manufacturer.class);
    query.select(root)
        .where(buildPredicate(builder, root, searchParams))
        .orderBy(builder.asc(builder.upper(root.get(NAME))));

    Pair<Integer, Integer> maxAndFirst = PageableUtil.querysMaxAndFirstResult(pageable);
    List<Manufacturer> result = entityManager.createQuery(query)
        .setMaxResults(maxAndFirst.getLeft())
        .setFirstResult(maxAndFirst.getRight())
        .getResultList();

    return Pagination.getPage(result, pageable, count);
  }

  private Predicate buildPredicate(CriteriaBuilder builder, Root<Manufacturer> root,
      ManufacturerSearchParams params) {
    Predicate predicate = builder.conjunction();

    if (isNotEmpty(params.getId())) {
      predicate = builder.and(predicate, root.get("id").in(params.getId()));
    }

    if (StringUtils.isNotBlank(params.getCode())) {
      predicate = builder.and(predicate, builder.equal(
          builder.upper(root.get("code")), params.getCode().trim().toUpperCase()));
    }

    if (StringUtils.isNotBlank(params.getName())) {
      predicate = builder.and(predicate, builder.like(
          builder.upper(root.get(NAME)), "%" + params.getName().trim().toUpperCase() + "%"));
    }

    if (StringUtils.isNotBlank(params.getCountryCode())) {
      predicate = builder.and(predicate, builder.equal(
          builder.upper(root.get("countryCode")), params.getCountryCode().trim().toUpperCase()));
    }

    if (params.getActive() != null) {
      predicate = builder.and(predicate, builder.equal(root.get("active"), params.getActive()));
    }

    return predicate;
  }
}
