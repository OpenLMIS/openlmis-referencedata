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

package org.openlmis.referencedata.web;

import static org.openlmis.referencedata.domain.RightName.MANUFACTURERS_MANAGE;

import java.util.UUID;
import org.openlmis.referencedata.domain.Manufacturer;
import org.openlmis.referencedata.dto.ManufacturerDto;
import org.openlmis.referencedata.exception.NotFoundException;
import org.openlmis.referencedata.repository.ManufacturerRepository;
import org.openlmis.referencedata.service.ManufacturerSearchParams;
import org.openlmis.referencedata.service.ManufacturerService;
import org.openlmis.referencedata.util.Message;
import org.openlmis.referencedata.util.Pagination;
import org.openlmis.referencedata.util.messagekeys.ManufacturerMessageKeys;
import org.openlmis.referencedata.validate.ManufacturerValidator;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;

@Controller
@RequestMapping(ManufacturerController.RESOURCE_PATH)
@Transactional
public class ManufacturerController extends BaseController {

  public static final String RESOURCE_PATH = API_PATH + "/manufacturers";

  @Autowired
  private ManufacturerRepository manufacturerRepository;

  @Autowired
  private ManufacturerValidator validator;

  @Autowired
  private ManufacturerService manufacturerService;

  /**
   * Creates a new manufacturer. An id in the request body is ignored.
   */
  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  @ResponseBody
  public ManufacturerDto createManufacturer(@RequestBody ManufacturerDto manufacturerDto,
      BindingResult bindingResult) {
    rightService.checkAdminRight(MANUFACTURERS_MANAGE);

    manufacturerDto.setId(null);
    manufacturerDto.normalize();
    validator.validate(manufacturerDto, bindingResult);
    throwValidationMessageExceptionIfErrors(bindingResult);

    Manufacturer manufacturer = Manufacturer.newInstance(manufacturerDto);
    return ManufacturerDto.newInstance(manufacturerRepository.save(manufacturer));
  }

  /**
   * Updates the manufacturer with the given id. The id in the path wins over one in the body.
   */
  @PutMapping("/{id}")
  @ResponseStatus(HttpStatus.OK)
  @ResponseBody
  public ManufacturerDto updateManufacturer(@PathVariable("id") UUID id,
      @RequestBody ManufacturerDto manufacturerDto, BindingResult bindingResult) {
    rightService.checkAdminRight(MANUFACTURERS_MANAGE);

    final Manufacturer manufacturer = findManufacturer(id);

    manufacturerDto.setId(id);
    manufacturerDto.normalize();
    validator.validate(manufacturerDto, bindingResult);
    throwValidationMessageExceptionIfErrors(bindingResult);

    return ManufacturerDto.newInstance(manufacturerService.update(manufacturer, manufacturerDto));
  }

  /**
   * Gets the manufacturer with the given id.
   */
  @GetMapping("/{id}")
  @ResponseStatus(HttpStatus.OK)
  @ResponseBody
  public ManufacturerDto getManufacturer(@PathVariable("id") UUID id) {
    return ManufacturerDto.newInstance(findManufacturer(id));
  }

  /**
   * Finds manufacturers matching the parameters, ordered by name.
   */
  @GetMapping
  @ResponseStatus(HttpStatus.OK)
  @ResponseBody
  public Page<ManufacturerDto> searchManufacturers(ManufacturerSearchParams params,
      Pageable pageable) {
    Page<Manufacturer> page = manufacturerRepository.search(params, pageable);
    return Pagination.getPage(
        ManufacturerDto.newInstances(page.getContent()), pageable, page.getTotalElements());
  }

  /**
   * Gets the audit log of the manufacturer with the given id.
   */
  @GetMapping("/{id}/auditLog")
  @ResponseStatus(HttpStatus.OK)
  @ResponseBody
  public ResponseEntity<String> getManufacturerAuditLog(
      @PathVariable("id") UUID id,
      @RequestParam(name = "author", required = false, defaultValue = "") String author,
      @RequestParam(name = "changedPropertyName", required = false, defaultValue = "")
          String changedPropertyName,
      //Because JSON is all we formally support, returnJSON is excluded from our JavaDoc
      @RequestParam(name = "returnJSON", required = false, defaultValue = "true")
          boolean returnJson,
      Pageable page) {
    rightService.checkAdminRight(MANUFACTURERS_MANAGE);
    findManufacturer(id);

    return getAuditLogResponse(Manufacturer.class, id, author, changedPropertyName, page,
        returnJson);
  }

  private Manufacturer findManufacturer(UUID id) {
    return manufacturerRepository.findById(id)
        .orElseThrow(() -> new NotFoundException(
            new Message(ManufacturerMessageKeys.ERROR_NOT_FOUND_WITH_ID, id)));
  }
}
