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
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import org.openlmis.referencedata.domain.Code;
import org.openlmis.referencedata.domain.Gtin;
import org.openlmis.referencedata.domain.Orderable;
import org.openlmis.referencedata.domain.TradeItem;
import org.openlmis.referencedata.dto.ImportResponseDto;
import org.openlmis.referencedata.dto.OrderableDto;
import org.openlmis.referencedata.dto.TradeItemCsvModel;
import org.openlmis.referencedata.dto.TradeItemDto;
import org.openlmis.referencedata.exception.NotFoundException;
import org.openlmis.referencedata.repository.OrderableRepository;
import org.openlmis.referencedata.repository.TradeItemRepository;
import org.openlmis.referencedata.service.TradeItemManufacturerResolver;
import org.openlmis.referencedata.util.EasyBatchUtils;
import org.openlmis.referencedata.util.FileHelper;
import org.openlmis.referencedata.util.Message;
import org.openlmis.referencedata.util.TransactionUtils;
import org.slf4j.profiler.Profiler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;

@Service(TradeItemImportPersister.TRADE_ITEM_FILE_NAME)
public class TradeItemImportPersister
    implements DataImportPersister<Orderable, TradeItemCsvModel, OrderableDto> {

  public static final String TRADE_ITEM_FILE_NAME = "tradeItem.csv";

  private static final String TRADE_ITEM_IDENTIFIER_KEY = "tradeItem";

  @Autowired private FileHelper fileHelper;
  @Autowired private TradeItemRepository tradeItemRepository;
  @Autowired private OrderableRepository orderableRepository;
  @Autowired private TransactionUtils transactionUtils;
  @Autowired private TradeItemManufacturerResolver manufacturerResolver;

  @Autowired
  @Qualifier("importExecutorService")
  private ExecutorService importExecutorService;

  @Override
  public ImportResponseDto.ImportDetails processAndPersist(InputStream dataStream,
                                                           Profiler profiler)
      throws InterruptedException {
    profiler.start("READ_CSV");
    List<TradeItemCsvModel> importedDtos = fileHelper.readCsv(TradeItemCsvModel.class, dataStream);

    profiler.start("CREATE_OR_UPDATE_SAVE_ALL");
    List<OrderableDto> result =
        new EasyBatchUtils(importExecutorService)
            .processInBatches(
                importedDtos,
                batch -> transactionUtils.runInOwnTransaction(() -> importBatch(batch)),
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

  private List<OrderableDto> importBatch(List<TradeItemCsvModel> importedDtosBatch) {
    final List<Orderable> toPersistBatch = createOrUpdate(importedDtosBatch);
    final List<Orderable> persistedObjects = orderableRepository.saveAll(toPersistBatch);

    return OrderableDto.newInstances(persistedObjects);
  }

  private List<Orderable> createOrUpdate(List<TradeItemCsvModel> dtoList) {
    Map<Orderable, TradeItem> tradeItemPersistMap = prepareTradeItems(dtoList);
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

  private Map<Orderable, TradeItem> prepareTradeItems(List<TradeItemCsvModel> dtoList) {
    Map<Orderable, TradeItem> tradeItemPersistMap = new LinkedHashMap<>();

    for (TradeItemCsvModel dto : dtoList) {
      Orderable orderable =
          orderableRepository.findFirstByProductCodeOrderByIdentityVersionNumberDesc(
              Code.code(dto.getCode()));

      if (orderable == null) {
        throw new NotFoundException(
            new Message("Orderable with code: " + dto.getCode() + " not found!"));
      }

      TradeItem tradeItem;
      Map<String, String> identifiers = orderable.getIdentifiers();

      if (identifiers == null || !identifiers.containsKey(TRADE_ITEM_IDENTIFIER_KEY)) {
        tradeItem = TradeItem.newInstance(new TradeItemDto(), null);
      } else {
        String tradeItemIdentifier = identifiers.get(TRADE_ITEM_IDENTIFIER_KEY);
        tradeItem =
            tradeItemRepository
                .findById(UUID.fromString(tradeItemIdentifier))
                .orElseThrow(
                    () ->
                        new NotFoundException(
                            "Could not find trade item with id: " + tradeItemIdentifier));
      }

      applyCsvFields(tradeItem, dto);

      tradeItemPersistMap.put(orderable, tradeItem);
    }

    return tradeItemPersistMap;
  }

  private void applyCsvFields(TradeItem tradeItem, TradeItemCsvModel dto) {
    tradeItem.assignManufacturer(manufacturerResolver.resolve(
        null, null, dto.getManufacturerOfTradeItem(), tradeItem.getManufacturer()));
    if (dto.getGtin() != null) {
      tradeItem.setGtin(new Gtin(dto.getGtin()));
    }
  }
}
