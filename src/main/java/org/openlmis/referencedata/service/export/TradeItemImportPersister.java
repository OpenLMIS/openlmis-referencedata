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

package org.openlmis.referencedata.service.export;

import static org.openlmis.referencedata.util.EasyBatchUtils.DEFAULT_BATCH_SIZE;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import lombok.AllArgsConstructor;
import lombok.Getter;
import org.apache.commons.lang3.StringUtils;
import org.openlmis.referencedata.domain.Code;
import org.openlmis.referencedata.domain.CommodityType;
import org.openlmis.referencedata.domain.Gtin;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.domain.Orderable;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.ImportResponseDto;
import org.openlmis.referencedata.dto.OrderableDto;
import org.openlmis.referencedata.dto.TradeItemCsvModel;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.exception.NotFoundException;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.CommodityTypeRepository;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.repository.OrderableRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.service.TradeItemManufacturerResolver;
import org.openlmis.referencedata.util.EasyBatchUtils;
import org.openlmis.referencedata.util.FileHelper;
import org.openlmis.referencedata.util.Message;
import org.openlmis.referencedata.util.TransactionUtils;
import org.openlmis.referencedata.util.messagekeys.TradeItemMessageKeys;
import org.slf4j.profiler.Profiler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service(TradeItemImportPersister.TRADE_ITEM_FILE_NAME)
@SuppressWarnings("PMD.TooManyMethods")
public class TradeItemImportPersister
    implements DataImportPersister<Orderable, TradeItemCsvModel, OrderableDto> {

  public static final String TRADE_ITEM_FILE_NAME = "tradeItem.csv";

  private static final String TRADE_ITEM_IDENTIFIER_KEY = "tradeItem";

  @Autowired private FileHelper fileHelper;
  @Autowired private TradeItemRepository tradeItemRepository;
  @Autowired private OrderableRepository orderableRepository;
  @Autowired private TransactionUtils transactionUtils;
  @Autowired private TradeItemManufacturerResolver manufacturerResolver;
  @Autowired private ManufacturerRepository manufacturerRepository;
  @Autowired private CommodityTypeRepository commodityTypeRepository;

  @Autowired
  @Qualifier("importExecutorService")
  private ExecutorService importExecutorService;

  @Override
  public ImportResponseDto.ImportDetails processAndPersist(InputStream dataStream,
                                                           Profiler profiler)
      throws InterruptedException {
    profiler.start("READ_CSV");
    List<TradeItemCsvModel> importedDtos = fileHelper.readCsv(TradeItemCsvModel.class, dataStream);

    profiler.start("RESOLVE_REFERENCES");
    final Map<TradeItemCsvModel, ResolvedRow> resolvedRows;
    try {
      resolvedRows = transactionUtils.runInOwnTransaction(() -> resolveAll(importedDtos));
    } catch (NotFoundException ex) {
      // a missing orderable or trade item is a problem with the file, not a missing resource
      throw new ValidationMessageException(ex, ex.asMessage());
    }

    profiler.start("CREATE_OR_UPDATE_SAVE_ALL");
    List<OrderableDto> result =
        new EasyBatchUtils(importExecutorService)
            .processInBatches(
                importedDtos,
                batch -> transactionUtils.runInOwnTransaction(
                    () -> importBatch(batch, resolvedRows)),
                this::splitTradeItems);

    profiler.start("RETURN");
    return new ImportResponseDto.ImportDetails(
        TRADE_ITEM_FILE_NAME,
        importedDtos.size(),
        result.size(),
        0,
        new ArrayList<>()
    );
  }

  private List<List<TradeItemCsvModel>> splitTradeItems(List<TradeItemCsvModel> allItems) {
    // Sort to group items of the same orderable
    allItems.sort(Comparator.comparing(TradeItemCsvModel::getCode));

    List<List<TradeItemCsvModel>> result = new ArrayList<>();
    List<TradeItemCsvModel> currentBatch = new ArrayList<>();
    for (TradeItemCsvModel currentItem : allItems) {
      // Put items of the same orderable in the same batch
      if (currentBatch.size() > DEFAULT_BATCH_SIZE
          && !currentItem.getCode().equals(currentBatch.get(currentBatch.size() - 1).getCode())) {
        result.add(currentBatch);
        currentBatch = new ArrayList<>();
      }

      currentBatch.add(currentItem);
    }
    result.add(currentBatch);

    return result;
  }

  /**
   * Resolves the orderable, the manufacturer and the generic product of every row, and checks its
   * GTIN, before anything is saved, so that one bad row rejects the whole file.
   */
  private Map<TradeItemCsvModel, ResolvedRow> resolveAll(List<TradeItemCsvModel> dtoList) {
    Map<TradeItemCsvModel, ResolvedRow> resolved = new IdentityHashMap<>();
    Map<String, UUID> gtinHolders = new HashMap<>();
    Map<List<String>, Manufacturer> manufacturersByReference = new HashMap<>();
    Map<String, UUID> commodityTypeIdsByGenericCode = new HashMap<>();
    for (TradeItemCsvModel dto : dtoList) {
      TradeItem current = findCurrentTradeItem(findOrderable(dto.getCode()));
      verifyGtin(dto.getGtin(), current, gtinHolders);
      Manufacturer manufacturer = resolveManufacturer(dto,
          current == null ? null : current.getManufacturer(), manufacturersByReference);
      UUID commodityTypeId = StringUtils.isBlank(dto.getGenericProductCode())
          ? null
          : commodityTypeIdsByGenericCode.computeIfAbsent(
              dto.getGenericProductCode(), this::resolveCommodityTypeId);
      resolved.put(dto, new ResolvedRow(
          manufacturer == null ? null : manufacturer.getId(), commodityTypeId));
    }
    return resolved;
  }

  /**
   * Empty manufacturer columns keep the current link, as an empty gtin keeps the GTIN. A code
   * decides alone when given, so the lookup is shared by every row with the same code, else name.
   */
  private Manufacturer resolveManufacturer(TradeItemCsvModel dto, Manufacturer current,
      Map<List<String>, Manufacturer> manufacturersByReference) {
    String code = dto.getManufacturerCode();
    String name = dto.getManufacturerOfTradeItem();
    if (StringUtils.isBlank(code) && StringUtils.isBlank(name)) {
      return current;
    }
    List<String> reference = StringUtils.isNotBlank(code)
        ? Arrays.asList(code, null)
        : Arrays.asList(null, name);
    Manufacturer manufacturer = manufacturersByReference.computeIfAbsent(reference,
        key -> manufacturerResolver.find(null, key.get(0), key.get(1)));
    manufacturerResolver.requireUsable(manufacturer, current);
    return manufacturer;
  }

  /**
   * Rejects an invalid GTIN, or one that another trade item holds or claims elsewhere in the file.
   * The export lists a trade item once per product code its orderable has had, so the same GTIN
   * may repeat for the same trade item. Moving a GTIN between trade items takes two imports: the
   * unique constraint is checked row by row.
   */
  private void verifyGtin(String value, TradeItem current, Map<String, UUID> gtinHolders) {
    if (value == null) {
      return;
    }
    String gtin = new Gtin(value).getGtin();
    UUID currentId = current == null ? null : current.getId();
    boolean heldByAnother = tradeItemRepository.findByGtin(gtin)
        .filter(holder -> !holder.getId().equals(currentId))
        .isPresent();
    boolean claimedInFile = gtinHolders.containsKey(gtin)
        && (currentId == null || !currentId.equals(gtinHolders.get(gtin)));
    gtinHolders.put(gtin, currentId);
    if (claimedInFile || heldByAnother) {
      throw new ValidationMessageException(TradeItemMessageKeys.ERROR_GTIN_DUPLICATED);
    }
  }

  private UUID resolveCommodityTypeId(String genericProductCode) {
    if (StringUtils.isBlank(genericProductCode)) {
      return null;
    }
    Orderable genericProduct =
        orderableRepository.findFirstByProductCodeOrderByIdentityVersionNumberDesc(
            Code.code(genericProductCode));
    if (genericProduct == null) {
      throw new ValidationMessageException(
          TradeItemMessageKeys.ERROR_GENERIC_PRODUCT_NOT_FOUND, genericProductCode);
    }
    UUID commodityTypeId = toUuid(genericProduct.getCommodityTypeIdentifier());
    if (commodityTypeId == null || !commodityTypeRepository.existsById(commodityTypeId)) {
      throw new ValidationMessageException(
          TradeItemMessageKeys.ERROR_GENERIC_PRODUCT_NOT_COMMODITY_TYPE, genericProductCode);
    }
    return commodityTypeId;
  }

  private static UUID toUuid(String value) {
    if (value == null) {
      return null;
    }
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException ex) {
      return null;
    }
  }

  private List<OrderableDto> importBatch(List<TradeItemCsvModel> importedDtosBatch,
      Map<TradeItemCsvModel, ResolvedRow> resolvedRows) {
    final List<Orderable> toPersistBatch = createOrUpdate(importedDtosBatch, resolvedRows);
    final List<Orderable> persistedObjects = orderableRepository.saveAll(toPersistBatch);

    return OrderableDto.newInstances(persistedObjects);
  }

  private List<Orderable> createOrUpdate(List<TradeItemCsvModel> dtoList,
      Map<TradeItemCsvModel, ResolvedRow> resolvedRows) {
    Map<Orderable, TradeItem> tradeItemPersistMap = prepareTradeItems(dtoList, resolvedRows);
    List<TradeItem> tradeItems = tradeItemRepository.saveAll(tradeItemPersistMap.values());

    Iterator<Map.Entry<Orderable, TradeItem>> tradeItemMapIterator =
        tradeItemPersistMap.entrySet().iterator();
    Iterator<TradeItem> updatedTradeItemsIterator = tradeItems.iterator();

    Map<Orderable, TradeItem> updatedMap = new LinkedHashMap<>();
    while (tradeItemMapIterator.hasNext()) {
      Map.Entry<Orderable, TradeItem> entry = tradeItemMapIterator.next();
      TradeItem updatedTradeItem = updatedTradeItemsIterator.next();
      entry.setValue(updatedTradeItem);
      updatedMap.put(entry.getKey(), entry.getValue());
    }

    return prepareOrderables(updatedMap);
  }

  private List<Orderable> prepareOrderables(Map<Orderable, TradeItem> entityMap) {
    List<Orderable> orderablePersistList = new LinkedList<>();

    for (Map.Entry<Orderable, TradeItem> entry : entityMap.entrySet()) {
      Orderable orderable = entry.getKey();
      TradeItem tradeItem = entry.getValue();

      UUID tradeItemId = tradeItem.getId();
      Map<String, String> identifiers = new HashMap<>();
      identifiers.put(TRADE_ITEM_IDENTIFIER_KEY, tradeItemId.toString());
      orderable.setIdentifiers(identifiers);

      orderablePersistList.add(orderable);
    }

    return orderablePersistList;
  }

  private Map<Orderable, TradeItem> prepareTradeItems(List<TradeItemCsvModel> dtoList,
      Map<TradeItemCsvModel, ResolvedRow> resolvedRows) {
    Map<Orderable, TradeItem> tradeItemPersistMap = new LinkedHashMap<>();

    for (TradeItemCsvModel dto : dtoList) {
      Orderable orderable = findOrderable(dto.getCode());
      TradeItem tradeItem = findCurrentTradeItem(orderable);
      if (tradeItem == null) {
        tradeItem = TradeItem.newInstance(new TradeItemDto(), null);
      }

      applyCsvFields(tradeItem, dto, resolvedRows.get(dto));

      tradeItemPersistMap.put(orderable, tradeItem);
    }

    return tradeItemPersistMap;
  }

  private Orderable findOrderable(String code) {
    Orderable orderable =
        orderableRepository.findFirstByProductCodeOrderByIdentityVersionNumberDesc(
            Code.code(code));

    if (orderable == null) {
      throw new NotFoundException(
          new Message("Orderable with code: " + code + " not found!"));
    }
    return orderable;
  }

  private TradeItem findCurrentTradeItem(Orderable orderable) {
    Map<String, String> identifiers = orderable.getIdentifiers();
    if (identifiers == null || !identifiers.containsKey(TRADE_ITEM_IDENTIFIER_KEY)) {
      return null;
    }

    String tradeItemIdentifier = identifiers.get(TRADE_ITEM_IDENTIFIER_KEY);
    UUID tradeItemId = toUuid(tradeItemIdentifier);
    return Optional.ofNullable(tradeItemId)
        .flatMap(tradeItemRepository::findById)
        .orElseThrow(
            () -> new NotFoundException(
                "Could not find trade item with id: " + tradeItemIdentifier));
  }

  private void applyCsvFields(TradeItem tradeItem, TradeItemCsvModel dto, ResolvedRow resolved) {
    tradeItem.assignManufacturer(resolved.getManufacturerId() == null
        ? null
        : manufacturerRepository.findById(resolved.getManufacturerId())
            .orElseThrow(IllegalStateException::new));
    if (dto.getGtin() != null) {
      tradeItem.setGtin(new Gtin(dto.getGtin()));
    }
    if (resolved.getCommodityTypeId() != null) {
      CommodityType commodityType = commodityTypeRepository
          .findById(resolved.getCommodityTypeId())
          .orElseThrow(IllegalStateException::new);
      tradeItem.assignCommodityType(commodityType);
    }
  }

  /**
   * What the pre-pass resolved for one row: ids only, as the batch reloads in its own transaction.
   */
  @Getter
  @AllArgsConstructor
  private static final class ResolvedRow {
    private final UUID manufacturerId;
    private final UUID commodityTypeId;
  }
}
