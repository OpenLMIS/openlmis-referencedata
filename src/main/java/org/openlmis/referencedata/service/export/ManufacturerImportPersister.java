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

import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.stream.Collectors;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ImportResponseDto;
import org.openlmis.referencedata.dto.ManufacturerCsvModel;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.exception.NotFoundException;
import org.openlmis.referencedata.exception.ValidationMessageException;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.service.ManufacturerService;
import org.openlmis.referencedata.util.EasyBatchUtils;
import org.openlmis.referencedata.util.FileHelper;
import org.openlmis.referencedata.util.Message;
import org.openlmis.referencedata.util.TransactionUtils;
import org.openlmis.referencedata.util.messagekeys.ManufacturerMessageKeys;
import org.openlmis.referencedata.validate.ManufacturerValidator;
import org.slf4j.profiler.Profiler;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.Errors;
import org.springframework.validation.FieldError;

/**
 * Imports manufacturer.csv. A row whose code matches a stored manufacturer, ignoring case,
 * updates it; any other row creates one. Every row is validated as the API validates it before
 * anything is saved, so a row that fails validation rejects the whole file. Rows are then saved
 * in batches, each in its own transaction: a database error in a later batch, such as a
 * concurrent insert of the same code, leaves the earlier batches saved.
 */
@Service(ManufacturerImportPersister.MANUFACTURER_FILE_NAME)
public class ManufacturerImportPersister
    implements DataImportPersister<Manufacturer, ManufacturerCsvModel, ManufacturerDto> {

  public static final String MANUFACTURER_FILE_NAME = "manufacturer.csv";

  @Autowired private FileHelper fileHelper;
  @Autowired private ManufacturerRepository manufacturerRepository;
  @Autowired private ManufacturerValidator validator;
  @Autowired private ManufacturerService manufacturerService;
  @Autowired private TransactionUtils transactionUtils;

  @Autowired
  @Qualifier("importExecutorService")
  private ExecutorService importExecutorService;

  @Override
  public ImportResponseDto.ImportDetails processAndPersist(InputStream dataStream,
      Profiler profiler) throws InterruptedException {
    profiler.start("READ_CSV");
    List<ManufacturerDto> importedDtos = fileHelper
        .readCsv(ManufacturerCsvModel.class, dataStream)
        .stream()
        .map(ManufacturerCsvModel::toDto)
        .collect(Collectors.toList());
    importedDtos.forEach(ManufacturerDto::normalize);

    profiler.start("VALIDATE");
    verifyUniqueWithinFile(importedDtos);
    for (ManufacturerDto dto : importedDtos) {
      manufacturerRepository.findByCodeIgnoreCase(dto.getCode())
          .ifPresent(existing -> dto.setId(existing.getId()));
      validate(dto);
    }

    profiler.start("CREATE_OR_UPDATE_SAVE_ALL");
    List<ManufacturerDto> result = new EasyBatchUtils(importExecutorService)
        .processInBatches(
            importedDtos,
            batch -> transactionUtils.runInOwnTransaction(() -> importBatch(batch)));

    profiler.start("RETURN");
    return new ImportResponseDto.ImportDetails(
        MANUFACTURER_FILE_NAME,
        importedDtos.size(),
        result.size(),
        0,
        new ArrayList<>());
  }

  private void verifyUniqueWithinFile(List<ManufacturerDto> dtos) {
    Set<String> codes = new HashSet<>();
    Set<String> names = new HashSet<>();

    for (ManufacturerDto dto : dtos) {
      if (dto.getCode() != null && !codes.add(dto.getCode().toUpperCase(Locale.ENGLISH))) {
        throw new ValidationMessageException(
            ManufacturerMessageKeys.ERROR_IMPORT_DUPLICATED_CODE, dto.getCode());
      }
      if (dto.getName() != null && !names.add(dto.getName().toUpperCase(Locale.ENGLISH))) {
        throw new ValidationMessageException(
            ManufacturerMessageKeys.ERROR_IMPORT_DUPLICATED_NAME, dto.getName());
      }
    }
  }

  private void validate(ManufacturerDto dto) {
    Errors errors = new BeanPropertyBindingResult(dto, "manufacturer");
    validator.validate(dto, errors);

    FieldError error = errors.getFieldError();
    if (error != null) {
      throw new ValidationMessageException(new Message(error.getCode(), error.getArguments()));
    }
  }

  private List<ManufacturerDto> importBatch(List<ManufacturerDto> batch) {
    List<Manufacturer> toSave = new ArrayList<>(batch.size());

    for (ManufacturerDto dto : batch) {
      if (dto.getId() == null) {
        toSave.add(Manufacturer.newInstance(dto));
      } else {
        Manufacturer existing = manufacturerRepository.findById(dto.getId())
            .orElseThrow(() -> new NotFoundException(new Message(
                ManufacturerMessageKeys.ERROR_NOT_FOUND_WITH_ID, dto.getId())));
        toSave.add(manufacturerService.update(existing, dto));
      }
    }

    return ManufacturerDto.newInstances(manufacturerRepository.saveAll(toSave));
  }
}
