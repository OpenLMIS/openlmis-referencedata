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

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import javax.persistence.CascadeType;
import javax.persistence.Column;
import javax.persistence.ColumnResult;
import javax.persistence.ConstructorResult;
import javax.persistence.Embedded;
import javax.persistence.Entity;
import javax.persistence.FetchType;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.NamedNativeQueries;
import javax.persistence.NamedNativeQuery;
import javax.persistence.OneToMany;
import javax.persistence.SqlResultSetMapping;
import javax.persistence.SqlResultSetMappings;
import javax.persistence.Table;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.javers.core.metamodel.annotation.DiffIgnore;
import org.javers.core.metamodel.annotation.TypeName;
import org.openlmis.referencedata.dto.TradeItemClassificationDto;
import org.openlmis.referencedata.dto.TradeItemCsvModel;
import org.openlmis.referencedata.dto.TradeItemManufacturerDto;

/**
 * TradeItems represent branded/produced/physical products.  A TradeItem is used for Product's that
 * are made and then bought/sold/exchanged.  Unlike a {@link CommodityType} a TradeItem usually
 * has one and only one manufacturer and is shipped in exactly one primary package.
 *
 * <p>TradeItem's also may:
 * <ul>
 *   <li>have a GlobalTradeItemNumber</li>
 *   <li>a MSRP</li>
 * </ul>
 */
@NamedNativeQueries(
        @NamedNativeQuery(name = "TradeItem.findAllTradeItemCsvModels",
                query = "select ti.manufactureroftradeitem, oio.code, ti.gtin, \n"
                        + "(select m.code from referencedata.manufacturers m \n"
                        + "where m.id = ti.manufacturerid) as manufacturercode, \n"
                        + "(select MIN(go.code) \n"
                        + "from referencedata.trade_item_classifications c \n"
                        + "inner join referencedata.commodity_types ct \n"
                        + "on ct.classificationsystem = c.classificationsystem \n"
                        + "and ct.classificationid = c.classificationid \n"
                        + "inner join referencedata.orderable_identifiers goi \n"
                        + "on goi.\"key\" = 'commodityType' \n"
                        + "and goi.value = cast(ct.id as varchar) \n"
                        + "inner join referencedata.orderables go \n"
                        + "on go.id = goi.orderableid \n"
                        + "and go.versionnumber = goi.orderableversionnumber \n"
                        + "where c.tradeitemid = ti.id \n"
                        + "and go.versionnumber = (select MAX(lo.versionnumber) \n"
                        + "from referencedata.orderables lo where lo.id = go.id)) \n"
                        + "as genericproductcode \n"
                        + "from referencedata.trade_items ti, \n"
                        + "(select oi.value, o.code, MAX(o.versionnumber) \n"
                        + "from referencedata.orderable_identifiers oi \n"
                        + "inner join referencedata.orderables o \n"
                        + "on oi.orderableid = o.id \n"
                        + "where oi.\"key\" = 'tradeItem' \n"
                        + "group by oi.value, o.code) as oio \n"
                        + "where ti.id = cast(oio.value as uuid) ",
                resultSetMapping = "TradeItem.tradeItemCsvModel")
)
@SqlResultSetMappings(
        @SqlResultSetMapping(
                name = "TradeItem.tradeItemCsvModel",
                classes = @ConstructorResult(
                        targetClass = TradeItemCsvModel.class,
                        columns = {
                                @ColumnResult(name = "code", type = String.class),
                                @ColumnResult(name = "manufacturerOfTradeItem",
                                        type = String.class),
                                @ColumnResult(name = "gtin", type = String.class),
                                @ColumnResult(name = "manufacturerCode", type = String.class),
                                @ColumnResult(name = "genericProductCode", type = String.class)
                        }
                )
        )
)
@Entity
@Table(name = "trade_items", schema = "referencedata")
@NoArgsConstructor
@TypeName("TradeItem")
public final class TradeItem extends BaseEntity {

  @Getter
  private String manufacturerOfTradeItem;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "manufacturerid")
  @Getter
  private Manufacturer manufacturer;

  @OneToMany(mappedBy = "tradeItem", cascade = CascadeType.ALL, orphanRemoval = true)
  @Getter
  @DiffIgnore
  private List<TradeItemClassification> classifications;

  @Column(unique = true, columnDefinition = "text")
  @Getter
  @Setter
  @Embedded
  private Gtin gtin;

  public TradeItem(Manufacturer manufacturer, List<TradeItemClassification> classifications) {
    this.classifications = classifications;
    assignManufacturer(manufacturer);
  }

  /**
   * Links the given manufacturer, or none. The manufacturer text is always its name, so it is
   * never set on its own.
   */
  public void assignManufacturer(Manufacturer manufacturer) {
    this.manufacturer = manufacturer;
    this.manufacturerOfTradeItem = manufacturer == null ? null : manufacturer.getName();
  }

  /**
   * A TradeItem can fulfill for the given product if the product is this trade item or if this
   * product's CommodityType is the given product.
   * @param product the product we'd like to fulfill for.
   * @return true if we can fulfill for the given product, false otherwise.
   */
  public boolean canFulfill(CommodityType product) {
    for (TradeItemClassification classification : classifications) {
      if (product.getClassificationSystem().equals(classification.getClassificationSystem())
          && product.getClassificationId().equals(classification.getClassificationId())) {
        return true;
      }
    }
    return false;
  }

  /**
   * Assigns a commodity type to this trade item - will associate this trade item
   * with the classification system of the provided commodity type.
   * @param commodityType the commodity type to associate with
   */
  public void assignCommodityType(CommodityType commodityType) {
    assignCommodityType(commodityType.getClassificationSystem(),
            commodityType.getClassificationId());
  }

  /**
   * Assigns to the classification system and classification id.
   * @param classificationSystem the classification system
   * @param classificationId the id of the classification system.
   */
  public void assignCommodityType(String classificationSystem, String classificationId) {
    TradeItemClassification existingClassification =
        findClassificationBySystem(classificationSystem);

    if (existingClassification == null) {
      classifications.add(new TradeItemClassification(this, classificationSystem,
          classificationId));
    } else {
      existingClassification.setClassificationId(classificationId);
    }
  }

  TradeItemClassification findClassificationBySystem(String classificationSystem) {
    for (TradeItemClassification classification : classifications) {
      if (Objects.equals(classificationSystem, classification.getClassificationSystem())) {
        return classification;
      }
    }
    return null;
  }

  /**
   * Updates this trade item in place from a full representation. A null GTIN clears it. A null
   * classification list leaves the classifications unchanged; otherwise they are matched by
   * classification system: a matching one is updated, a new system is added and a system missing
   * from the list is removed. The list itself is never replaced, so orphan removal can track it.
   *
   * @param importer instance of {@link Importer}
   */
  public void updateFrom(Importer importer, Manufacturer manufacturer) {
    assignManufacturer(manufacturer);
    gtin = importer.getGtin() == null ? null : new Gtin(importer.getGtin());

    if (importer.getClassifications() != null) {
      Set<String> systems = importer.getClassifications().stream()
          .map(TradeItemClassificationDto::getClassificationSystem)
          .collect(Collectors.toSet());
      classifications.removeIf(c -> !systems.contains(c.getClassificationSystem()));
      importer.getClassifications().forEach(c ->
          assignCommodityType(c.getClassificationSystem(), c.getClassificationId()));
    }
  }

  /** Creates new instance based on data from {@link Importer}.
   *
   * @param importer instance of {@link Importer}
   * @return new instance of TradeItem.
   */
  public static TradeItem newInstance(Importer importer, Manufacturer manufacturer) {
    TradeItem tradeItem = new TradeItem();
    tradeItem.id = importer.getId();
    tradeItem.assignManufacturer(manufacturer);
    tradeItem.classifications = new ArrayList<>();
    if (importer.getGtin() != null) {
      tradeItem.gtin = new Gtin(importer.getGtin());
    }
    if (importer.getClassifications() != null) {
      importer.getClassifications().forEach(oe ->
          tradeItem.classifications.add(TradeItemClassification.newInstance(oe, tradeItem)));
    }

    return tradeItem;
  }

  /**
   * Export this object to the specified exporter (DTO).
   *
   * @param exporter exporter to export to
   */
  public void export(Exporter exporter) {
    exporter.setId(id);
    exporter.setManufacturerOfTradeItem(manufacturerOfTradeItem);
    exporter.setManufacturer(TradeItemManufacturerDto.newInstance(manufacturer));
    if (gtin != null) {
      exporter.setGtin(gtin.getGtin());
    }
    exporter.setClassifications(TradeItemClassificationDto.newInstance(classifications));
  }

  public interface Importer {
    UUID getId();

    String getManufacturerOfTradeItem();

    TradeItemManufacturerDto getManufacturer();

    boolean isManufacturerPresent();

    List<TradeItemClassificationDto> getClassifications();

    String getGtin();
  }

  public interface Exporter {
    void setId(UUID id);

    void setManufacturerOfTradeItem(String manufacturerOfTradeItem);

    void setManufacturer(TradeItemManufacturerDto manufacturer);

    void setClassifications(List<TradeItemClassificationDto> classifications);

    void setGtin(String gtin);
  }
}
