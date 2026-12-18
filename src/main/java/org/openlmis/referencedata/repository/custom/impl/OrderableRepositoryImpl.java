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

import static java.util.stream.Collectors.joining;
import static org.apache.commons.collections4.CollectionUtils.isEmpty;
import static org.apache.commons.collections4.CollectionUtils.isNotEmpty;
import static org.apache.commons.lang3.StringUtils.isNotBlank;

import java.sql.Timestamp;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.persistence.EntityManager;
import javax.persistence.PersistenceContext;
import javax.persistence.Query;
import javax.persistence.TypedQuery;
import javax.persistence.criteria.CriteriaBuilder;
import javax.persistence.criteria.CriteriaQuery;
import javax.persistence.criteria.Join;
import javax.persistence.criteria.JoinType;
import javax.persistence.criteria.Predicate;
import javax.persistence.criteria.Root;
import javax.persistence.criteria.Subquery;
import org.apache.commons.collections4.ListUtils;
import org.apache.commons.collections4.SetUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.hibernate.jpa.QueryHints;
import org.hibernate.transform.DistinctRootEntityResultTransformer;
import org.openlmis.referencedata.domain.Orderable;
import org.openlmis.referencedata.domain.Program;
import org.openlmis.referencedata.domain.ProgramOrderable;
import org.openlmis.referencedata.domain.VersionIdentity;
import org.openlmis.referencedata.repository.OrderableRepository;
import org.openlmis.referencedata.repository.custom.OrderableRepositoryCustom;
import org.openlmis.referencedata.repository.custom.OrderableRepositoryCustom.SearchParams;
import org.openlmis.referencedata.util.Pagination;
import org.slf4j.ext.XLogger;
import org.slf4j.ext.XLoggerFactory;
import org.slf4j.profiler.Profiler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public class OrderableRepositoryImpl extends IdentitiesSearchableRepository<SearchParams>
    implements OrderableRepositoryCustom {

  static final String FULL_PRODUCT_NAME = "fullProductName";
  static final String PRODUCT_CODE = "productCode";
  static final String VERSION_NUMBER = "versionNumber";
  static final String ID = "id";
  static final String PROGRAM_ORDERABLES = "programOrderables";
  static final String IDENTITY = "identity";
  static final String PROGRAM = "program";
  static final String CODE = "code";
  private static final XLogger XLOGGER = XLoggerFactory.getXLogger(OrderableRepositoryImpl.class);
  private static final String FROM_ORDERABLES_TABLE = " FROM referencedata.orderables AS o";
  private static final String NATIVE_PROGRAM_ORDERABLE_JOIN =
      " JOIN referencedata.program_orderables AS po"
          + "  ON o.id = po.orderableId AND o.versionNumber = po.orderableVersionNumber";
  private static final String NATIVE_PROGRAM_ORDERABLE_INNER_JOIN =
      " INNER" + NATIVE_PROGRAM_ORDERABLE_JOIN;
  private static final String NATIVE_PROGRAM_JOIN =
      " JOIN referencedata.programs AS p"
          + "  ON p.id = po.programId";
  private static final String NATIVE_PROGRAM_INNER_JOIN =
      " INNER" + NATIVE_PROGRAM_JOIN;
  private static final String NATIVE_LATEST_ORDERABLE_INNER_JOIN =
      " INNER JOIN (SELECT id, MAX (versionNumber) AS versionNumber"
          + "  FROM referencedata.orderables GROUP BY id) AS latest"
          + "  ON o.id = latest.id AND o.versionNumber = latest.versionNumber";
  static final String NATIVE_SELECT_LAST_UPDATED = "SELECT o.lastupdated "
      + FROM_ORDERABLES_TABLE + NATIVE_LATEST_ORDERABLE_INNER_JOIN;
  static final String NATIVE_COUNT_LAST_UPDATED = "SELECT COUNT(*) "
      + FROM_ORDERABLES_TABLE + NATIVE_LATEST_ORDERABLE_INNER_JOIN;
  private static final String ORDER_BY_LAST_UPDATED_DESC_LIMIT_1 = " ORDER BY o.lastupdated"
      + " DESC LIMIT 1";
  private static final String WHERE = " WHERE ";
  private static final String AND = " AND ";
  private static final String GMT = "GMT";
  private static final String ORDERABLE = "orderable";
  private static final String LATEST_ORDERABLE_ALIAS = "latest";
  private static final String TRADE_ITEM = "tradeItem";
  private static final String COMMODITY_TYPE = "commodityType";
  @PersistenceContext
  private EntityManager entityManager;
  @Autowired
  private OrderableRepository orderableRepository;

  /**
   * This method is supposed to retrieve all orderables with matched parameters. Method is ignoring
   * case for orderable code and name. To find all wanted orderables by code and name we use
   * criteria query and like operator.
   *
   * @return List of orderables matching the parameters.
   */
  @Override
  public Page<Orderable> search(SearchParams searchParams, Pageable pageable) {
    Profiler profiler = new Profiler("ORDERABLE_REPOSITORY_SEARCH_BY_PARAMS");
    profiler.setLogger(XLOGGER);

    profiler.start("CALCULATE_FULL_LIST_SIZE");
    CriteriaBuilder builder = entityManager.getCriteriaBuilder();
    List<VersionIdentity> identityList = new ArrayList<>();
    Set<Pair<UUID, Long>> identityPairs = searchParams.getIdentityPairs();

    Set<UUID> tradeItemId = searchParams.getTradeItemId();
    if (!tradeItemId.isEmpty()) {
      identityPairs = narrowIdentities(identityPairs, getIdentitiesByTradeItemId(tradeItemId));
      if (identityPairs.isEmpty()) {
        profiler.stop().log();
        return Pagination.getPage(Collections.emptyList(), pageable, 0);
      }
    }

    Set<UUID> commodityTypeId = searchParams.getCommodityTypeId();
    if (!commodityTypeId.isEmpty()) {
      identityPairs = narrowIdentities(identityPairs,
          getIdentitiesByIdentifier(COMMODITY_TYPE, commodityTypeId));
      if (identityPairs.isEmpty()) {
        profiler.stop().log();
        return Pagination.getPage(Collections.emptyList(), pageable, 0);
      }
    }

    Long total = getTotal(searchParams, identityPairs, identityList, builder, pageable);

    if (total < 1) {
      profiler.stop().log();
      return Pagination.getPage(Collections.emptyList(), pageable, 0);
    }

    profiler.start("GET_VERSION_IDENTITY");
    List<VersionIdentity> identities = getIdentities(searchParams, identityList, builder, pageable);

    profiler.start("RETRIEVE_ORDERABLES");
    List<Orderable> orderables = new ArrayList<>();
    for (List<VersionIdentity> partition : ListUtils.partition(identities, MAX_IDENTITIES_SIZE)) {
      orderables.addAll(retrieveOrderables(partition));
    }

    profiler.stop().log();
    return Pagination.getPage(orderables, pageable, total);
  }

  /**
   * This method is supposed to get the latest last update date from the retrieved orderables
   * based on params passed to the request.
   *
   * @return ZonedDateTime of the latest last updated orderable.
   */
  @Override
  public ZonedDateTime findLatestModifiedDateByParams(SearchParams searchParams) {
    Profiler profiler = new Profiler("GET_ZONED_DATE_TIME_FROM_PARAMS");
    profiler.setLogger(XLOGGER);

    profiler.start("CALCULATE_FULL_LIST_SIZE_LAST_UPDATED");
    Query countNativeQuery = getLastUpdatedQuery(searchParams, true);
    int total = ((Number) countNativeQuery.getSingleResult()).intValue();

    if (total <= 0) {
      profiler.stop().log();
      return null;
    }

    profiler.start("GET_ZONED_DATE_TIME_QUERY");
    Query query = getLastUpdatedQuery(searchParams, false);
    Timestamp timestamp = (Timestamp) query.getSingleResult();
    profiler.stop().log();
    return ZonedDateTime.of(timestamp.toLocalDateTime(), ZoneId.of(GMT));
  }

  @Override
  <E> TypedQuery<E> prepareQuery(SearchParams searchParams, CriteriaQuery<E> query,
                                 boolean count, Collection<VersionIdentity> identities,
                                 Pageable pageable) {

    CriteriaBuilder builder = entityManager.getCriteriaBuilder();
    Root<Orderable> root = query.from(Orderable.class);
    root.alias(ORDERABLE);

    CriteriaQuery<E> newQuery;

    if (count) {
      CriteriaQuery<Long> countQuery = (CriteriaQuery<Long>) query;
      newQuery = (CriteriaQuery<E>) countQuery.select(builder.count(root));
    } else {
      CriteriaQuery<VersionIdentity> typeQuery = (CriteriaQuery<VersionIdentity>) query;
      newQuery = (CriteriaQuery<E>) typeQuery.select(root.get(IDENTITY));
    }

    Predicate where = prepareParams(root, newQuery, searchParams, identities);

    newQuery.where(where);

    if (!count) {
      newQuery.groupBy(
          root.get(IDENTITY).get(ID),
          root.get(IDENTITY).get(VERSION_NUMBER),
          root.get(FULL_PRODUCT_NAME));
      newQuery.orderBy(builder.asc(root.get(FULL_PRODUCT_NAME)));

      return entityManager.createQuery(query)
          .setMaxResults(pageable.getPageSize())
          .setFirstResult(Math.toIntExact(pageable.getOffset()));
    }

    return entityManager.createQuery(newQuery);
  }

  private <E> Predicate prepareParams(Root<Orderable> root, CriteriaQuery<E> query,
                                      SearchParams searchParams,
                                      Collection<VersionIdentity> identities) {
    CriteriaBuilder builder = entityManager.getCriteriaBuilder();
    Predicate where = builder.conjunction();

    if (null != searchParams) {
      Set<String> programCodes = getProgramCodesLowerCase(searchParams);
      if (!programCodes.isEmpty()) {
        Join<Orderable, ProgramOrderable> poJoin = root.join(PROGRAM_ORDERABLES, JoinType.INNER);
        Join<ProgramOrderable, Program> programJoin = poJoin.join(PROGRAM, JoinType.INNER);
        where = builder.and(where, builder.lower(programJoin.get(CODE).get(CODE))
            .in(programCodes));
      }

      if (isEmpty(identities)) {
        Subquery<String> latestOrderablesQuery = createSubQuery(query, builder);
        where = builder.and(where, builder.in(builder.concat(
                root.get(IDENTITY).get(ID).as(String.class),
                root.get(IDENTITY).get(VERSION_NUMBER)).as(String.class))
            .value(latestOrderablesQuery));
      } else {
        where = builder.and(where, builder.in(root.get(IDENTITY)).value(identities));
      }

      if (isNotEmpty(searchParams.getExactCodes())) {
        where =
            builder.and(where, root.get(PRODUCT_CODE).get(CODE).in(searchParams.getExactCodes()));
      } else if (isNotBlank(searchParams.getCode())) {
        where = builder.and(where, builder.like(builder.lower(root.get(PRODUCT_CODE).get(CODE)),
            "%" + searchParams.getCode().toLowerCase() + "%"));
      }

      if (isNotBlank(searchParams.getName())) {
        where = builder.and(where, builder.like(builder.lower(root.get(FULL_PRODUCT_NAME)),
            "%" + searchParams.getName().toLowerCase() + "%"));
      }
    } else {
      Subquery<String> latestOrderablesQuery = createSubQuery(query, builder);
      where = builder.and(where, builder.in(builder.concat(
              root.get(IDENTITY).get(ID).as(String.class),
              root.get(IDENTITY).get(VERSION_NUMBER)).as(String.class))
          .value(latestOrderablesQuery));
    }

    return where;
  }

  private Set<String> getProgramCodesLowerCase(SearchParams searchParams) {
    return Optional.ofNullable(searchParams)
        .map(SearchParams::getProgramCodes)
        .orElse(Collections.emptySet())
        .stream()
        .filter(Objects::nonNull)
        .map(String::toLowerCase)
        .collect(Collectors.toSet());
  }

  private Subquery<String> createSubQuery(CriteriaQuery query, CriteriaBuilder builder) {
    Subquery<String> latestOrderablesQuery = query.subquery(String.class);
    Root<Orderable> latestOrderablesRoot = latestOrderablesQuery.from(Orderable.class);
    latestOrderablesRoot.alias(LATEST_ORDERABLE_ALIAS);

    latestOrderablesQuery.select(
        builder.concat(
            latestOrderablesRoot.get(IDENTITY).get(ID).as(String.class),
            builder.max(latestOrderablesRoot.get(IDENTITY).get(VERSION_NUMBER)).as(String.class)));
    latestOrderablesQuery.groupBy(latestOrderablesRoot.get(IDENTITY).get(ID));

    return latestOrderablesQuery;
  }

  private Query getLastUpdatedQuery(SearchParams searchParams, boolean count) {
    String startNativeQuery = count ? NATIVE_COUNT_LAST_UPDATED : NATIVE_SELECT_LAST_UPDATED;
    StringBuilder builder = new StringBuilder(startNativeQuery);
    List<String> wheres = new ArrayList<>();

    // FIXME: Don't build raw HQL
    if (null != searchParams) {
      Set<String> programCodes = getProgramCodesLowerCase(searchParams);
      if (!isEmpty(programCodes)) {
        builder.append(NATIVE_PROGRAM_ORDERABLE_INNER_JOIN + NATIVE_PROGRAM_INNER_JOIN);
        final String queryCondition = "LOWER (p.code) IN (" + toHqlInList(programCodes) + ")";
        wheres.add(queryCondition);
      }

      if (isNotEmpty(searchParams.getExactCodes())) {
        final String queryCondition =
            "o.code IN (" + toHqlInList(searchParams.getExactCodes()) + ")";
        wheres.add(queryCondition);
      } else if (null != searchParams.getCode()) {
        final String queryCondition = "LOWER (o.code) LIKE '%"
            + searchParams.getCode().toLowerCase() + "%'";
        wheres.add(queryCondition);
      }

      if (null != searchParams.getName()) {
        final String queryCondition = "LOWER (o.fullproductname) LIKE '%"
            + searchParams.getName().toLowerCase() + "%'";
        wheres.add(queryCondition);
      }

      if (!wheres.isEmpty()) {
        builder.append(WHERE).append(String.join(AND, wheres));
      }
    }

    if (!count) {
      builder.append(ORDER_BY_LAST_UPDATED_DESC_LIMIT_1);
    }
    String builderText = builder.toString();
    XLOGGER.info("QueryParamString: {}", builderText);
    return entityManager.createNativeQuery(builderText);
  }

  private String toHqlInList(Set<String> textValues) {
    return textValues.stream().map(text -> '\'' + text + '\'').collect(joining(", "));
  }

  private List<Orderable> retrieveOrderables(Collection<VersionIdentity> identities) {
    CriteriaBuilder criteriaBuilder = entityManager.getCriteriaBuilder();
    CriteriaQuery<Orderable> criteriaQuery = criteriaBuilder.createQuery(Orderable.class);
    Root<Orderable> root = criteriaQuery.from(Orderable.class);
    criteriaQuery.select(root);
    criteriaQuery.where(root.get(IDENTITY).in(identities));
    criteriaQuery.orderBy(criteriaBuilder.asc(root.get(FULL_PRODUCT_NAME)));

    return retrieveOrderables(criteriaQuery);
  }

  // appropriate class has been passed in the EntityManager.createQuery method
  @SuppressWarnings("unchecked")
  private List<Orderable> retrieveOrderables(CriteriaQuery<Orderable> criteriaQuery) {
    return entityManager
        .createQuery(criteriaQuery)
        .setHint(QueryHints.HINT_READONLY, true)
        .setHint("javax.persistence.fetchgraph",
            entityManager.getEntityGraph("graph.Orderable"))
        .unwrap(org.hibernate.query.Query.class)
        .setResultTransformer(DistinctRootEntityResultTransformer.INSTANCE)
        .list();
  }

  /**
   * Returns the latest version identity pairs of the orderables with the supplied trade item ids.
   *
   * @param tradeItemId Ids of trade items
   * @return Identity pairs matching supplied trade item ids
   */
  public Set<Pair<UUID, Long>> getIdentitiesByTradeItemId(Set<UUID> tradeItemId) {
    return getIdentitiesByIdentifier(TRADE_ITEM, tradeItemId);
  }

  private Set<Pair<UUID, Long>> getIdentitiesByIdentifier(String key, Set<UUID> values) {
    List<Map<String, String>> identities = orderableRepository.getIdentitiesByIdentifier(
        key,
        values.stream().map(UUID::toString).collect(Collectors.toSet())
    );

    return identities.stream()
        .filter(item -> item.containsKey(ID) && item.containsKey(VERSION_NUMBER))
        .map(item -> Pair.of(UUID.fromString(item.get(ID)), Long.valueOf(item.get(VERSION_NUMBER))))
        .collect(Collectors.toSet());
  }

  // An empty current set means no identity filter yet, so the matches become the filter.
  private Set<Pair<UUID, Long>> narrowIdentities(Set<Pair<UUID, Long>> current,
      Set<Pair<UUID, Long>> matches) {
    return current.isEmpty() ? matches : SetUtils.intersection(matches, current).toSet();
  }

}
