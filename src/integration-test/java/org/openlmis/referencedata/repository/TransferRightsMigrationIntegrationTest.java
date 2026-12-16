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

package org.openlmis.referencedata.repository;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StreamUtils;

@RunWith(SpringRunner.class)
@SpringBootTest
@ActiveProfiles({"test", "test-run"})
@Transactional
public class TransferRightsMigrationIntegrationTest {

  private static final String MIGRATION =
      "db/migration/20261216120000000__add_transfer_rights.sql";

  private static final UUID TRANSFER_CLERK_ID =
      UUID.fromString("b75362ef-c707-4183-8e1c-e30d531f94f4");

  private static final Set<String> TRANSFER_RIGHTS = new HashSet<>(Arrays.asList(
      "TRANSFERS_VIEW", "TRANSFERS_REQUEST", "TRANSFERS_SEND", "TRANSFERS_RECEIVE"));

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Test
  public void shouldCreateTransferRightsOfFulfillmentType() {
    List<Map<String, Object>> rights = jdbcTemplate.queryForList(
        "SELECT name, type FROM referencedata.rights WHERE name LIKE 'TRANSFERS\\_%'");

    assertEquals(TRANSFER_RIGHTS.size(), rights.size());
    for (Map<String, Object> right : rights) {
      assertTrue(TRANSFER_RIGHTS.contains((String) right.get("name")));
      assertEquals("ORDER_FULFILLMENT", right.get("type"));
    }
  }

  @Test
  public void shouldCreateTransferClerkRoleWithTransferRights() {
    assertEquals("Transfer Clerk", jdbcTemplate.queryForObject(
        "SELECT name FROM referencedata.roles WHERE id = ?", String.class, TRANSFER_CLERK_ID));
    assertEquals(TRANSFER_RIGHTS, rightsOf(TRANSFER_CLERK_ID));
  }

  @Test
  public void shouldBeIdempotent() throws IOException {
    final List<Map<String, Object>> rights = allRights();
    final List<Map<String, Object>> roles = allRoles();
    final List<Map<String, Object>> roleRights = allRoleRights();

    runMigration();

    assertEquals(rights, allRights());
    assertEquals(roles, allRoles());
    assertEquals(roleRights, allRoleRights());
  }

  @Test
  public void shouldLeaveExistingRoleWithTheSameNameUntouched() throws IOException {
    jdbcTemplate.update("DELETE FROM referencedata.role_rights WHERE roleid = ?",
        TRANSFER_CLERK_ID);
    jdbcTemplate.update("DELETE FROM referencedata.roles WHERE id = ?", TRANSFER_CLERK_ID);
    UUID existing = UUID.randomUUID();
    jdbcTemplate.update("INSERT INTO referencedata.roles (id, name) VALUES (?, ?)",
        existing, "TRANSFER CLERK");

    runMigration();

    assertEquals(0, (int) jdbcTemplate.queryForObject(
        "SELECT COUNT(*) FROM referencedata.roles WHERE id = ?", Integer.class,
        TRANSFER_CLERK_ID));
    assertTrue(rightsOf(existing).isEmpty());
  }

  private void runMigration() throws IOException {
    jdbcTemplate.execute(StreamUtils.copyToString(
        new ClassPathResource(MIGRATION).getInputStream(), StandardCharsets.UTF_8));
  }

  private Set<String> rightsOf(UUID roleId) {
    return new HashSet<>(jdbcTemplate.queryForList("SELECT r.name"
        + " FROM referencedata.role_rights rr JOIN referencedata.rights r ON r.id = rr.rightid"
        + " WHERE rr.roleid = ?", String.class, roleId));
  }

  private List<Map<String, Object>> allRights() {
    return jdbcTemplate.queryForList(
        "SELECT id, name, type FROM referencedata.rights ORDER BY id");
  }

  private List<Map<String, Object>> allRoles() {
    return jdbcTemplate.queryForList(
        "SELECT id, name, description FROM referencedata.roles ORDER BY id");
  }

  private List<Map<String, Object>> allRoleRights() {
    return jdbcTemplate.queryForList(
        "SELECT roleid, rightid FROM referencedata.role_rights ORDER BY roleid, rightid");
  }
}
