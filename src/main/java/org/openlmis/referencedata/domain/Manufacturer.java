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

package org.openlmis.referencedata.domain;

import java.util.Map;
import javax.persistence.Column;
import javax.persistence.Embedded;
import javax.persistence.Entity;
import javax.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.javers.core.metamodel.annotation.TypeName;
import org.openlmis.referencedata.domain.ExtraDataEntity.ExtraDataExporter;
import org.openlmis.referencedata.domain.ExtraDataEntity.ExtraDataImporter;

@Entity
@Table(name = "manufacturers", schema = "referencedata")
@TypeName("Manufacturer")
@NoArgsConstructor
@Getter
@Setter
public class Manufacturer extends BaseEntity {

  @Column(nullable = false, columnDefinition = "text")
  private String code;

  @Column(nullable = false)
  private String name;

  @Column(nullable = false, length = 2)
  private String countryCode;

  @Column(nullable = false)
  private boolean active = true;

  @Column(columnDefinition = "text")
  private String address;

  @Column(columnDefinition = "text")
  private String email;

  @Embedded
  @Getter(AccessLevel.NONE)
  @Setter(AccessLevel.NONE)
  private ExtraDataEntity extraData = new ExtraDataEntity();

  /**
   * Creates a new manufacturer from the given importer. A missing active flag means active.
   */
  public static Manufacturer newInstance(Importer importer) {
    Manufacturer manufacturer = new Manufacturer();
    manufacturer.setId(importer.getId());
    manufacturer.updateFrom(importer);
    return manufacturer;
  }

  /**
   * Copies the importer's values. A null active flag or null extra data leaves the current value.
   */
  public void updateFrom(Importer importer) {
    code = importer.getCode();
    name = importer.getName();
    countryCode = importer.getCountryCode();
    address = importer.getAddress();
    email = importer.getEmail();

    if (importer.getActive() != null) {
      active = importer.getActive();
    }

    if (importer.getExtraData() != null) {
      extraData = ExtraDataEntity.defaultEntity(extraData);
      extraData.updateFrom(importer.getExtraData());
    }
  }

  /**
   * Exports the current state of the manufacturer.
   */
  public void export(Exporter exporter) {
    exporter.setId(id);
    exporter.setCode(code);
    exporter.setName(name);
    exporter.setCountryCode(countryCode);
    exporter.setActive(active);
    exporter.setAddress(address);
    exporter.setEmail(email);

    extraData = ExtraDataEntity.defaultEntity(extraData);
    extraData.export(exporter);
  }

  public Map<String, Object> getExtraData() {
    return ExtraDataEntity.defaultEntity(extraData).getExtraData();
  }

  public interface Exporter extends BaseExporter, ExtraDataExporter {

    void setCode(String code);

    void setName(String name);

    void setCountryCode(String countryCode);

    void setActive(Boolean active);

    void setAddress(String address);

    void setEmail(String email);

  }

  public interface Importer extends BaseImporter, ExtraDataImporter {

    String getCode();

    String getName();

    String getCountryCode();

    Boolean getActive();

    String getAddress();

    String getEmail();

  }
}
