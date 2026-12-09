package com.tarasantoniuk.finance.inventory.warehouse.controller;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.security.jwt.service.JwtService;
import com.tarasantoniuk.finance.security.user.entity.User;
import com.tarasantoniuk.finance.security.user.enums.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full stack against PostgreSQL: authorization rules, organization scoping and code uniqueness.
 */
@AutoConfigureMockMvc
@DisplayName("Warehouses")
class WarehouseControllerIntegrationTest extends BaseIntegrationTest {

    private static final String WAREHOUSES = "/api/warehouses";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Organization otherOrganization;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        otherOrganization = factoryCore.createOrganization("Other LLC", "UA200", country);
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Test
    void create_AsUser_ShouldUseOwnOrganization() throws Exception {
        asUser(post(WAREHOUSES).contentType(MediaType.APPLICATION_JSON).content(json("MAIN", "Main warehouse")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationId").value(organization.getId()))
                .andExpect(jsonPath("$.code").value("MAIN"))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    @Test
    void create_AsGuest_ShouldReturn403() throws Exception {
        perform(post(WAREHOUSES).contentType(MediaType.APPLICATION_JSON).content(json("MAIN", "Main")),
                UserRole.GUEST, organization)
                .andExpect(status().isForbidden());
    }

    @Test
    void create_WithUsedCode_ShouldReturn409() throws Exception {
        factoryInventory.createWarehouse(organization, "MAIN");

        asUser(post(WAREHOUSES).contentType(MediaType.APPLICATION_JSON).content(json("MAIN", "Second")))
                .andExpect(status().isConflict());
    }

    @Test
    void create_WithCodeUsedByOtherOrganization_ShouldSucceed() throws Exception {
        factoryInventory.createWarehouse(otherOrganization, "MAIN");

        asUser(post(WAREHOUSES).contentType(MediaType.APPLICATION_JSON).content(json("MAIN", "Main")))
                .andExpect(status().isCreated());
    }

    @Test
    void create_WithoutName_ShouldReturn400() throws Exception {
        asUser(post(WAREHOUSES).contentType(MediaType.APPLICATION_JSON).content("{\"code\":\"MAIN\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getById_OfOtherOrganization_ShouldReturn403() throws Exception {
        Warehouse foreign = factoryInventory.createWarehouse(otherOrganization, "FOREIGN");

        asUser(get(WAREHOUSES + "/" + foreign.getId())).andExpect(status().isForbidden());
    }

    @Test
    void search_AsUser_ShouldSeeOwnWarehousesOnly() throws Exception {
        factoryInventory.createWarehouse(organization, "B");
        factoryInventory.createWarehouse(organization, "A");
        factoryInventory.createWarehouse(otherOrganization, "FOREIGN");

        asUser(get(WAREHOUSES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].code").value("A"));
    }

    @Test
    void search_ActiveOnly_ShouldSkipInactive() throws Exception {
        Warehouse closed = factoryInventory.createWarehouse(organization, "CLOSED");
        factoryInventory.createWarehouse(organization, "OPEN");
        asUser(patch(WAREHOUSES + "/" + closed.getId() + "/deactivate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        asUser(get(WAREHOUSES).param("activeOnly", "true"))
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].code").value("OPEN"));
    }

    @Test
    void update_ShouldChangeNameAndCode() throws Exception {
        Warehouse warehouse = factoryInventory.createWarehouse(organization, "MAIN");

        asUser(put(WAREHOUSES + "/" + warehouse.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(json("CENTRAL", "Central warehouse")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("CENTRAL"))
                .andExpect(jsonPath("$.name").value("Central warehouse"));
    }

    @Test
    void update_ToAnotherOrganization_ShouldReturn400() throws Exception {
        Warehouse warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        String body = "{\"organizationId\":%d,\"code\":\"MAIN\",\"name\":\"Main\"}".formatted(otherOrganization.getId());

        perform(put(WAREHOUSES + "/" + warehouse.getId()).contentType(MediaType.APPLICATION_JSON).content(body),
                UserRole.ADMIN, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot change")));
    }

    @Test
    void getAndActivate_ShouldReturnTheWarehouseActiveAgain() throws Exception {
        Warehouse warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        asUser(patch(WAREHOUSES + "/" + warehouse.getId() + "/deactivate")).andExpect(status().isOk());

        asUser(patch(WAREHOUSES + "/" + warehouse.getId() + "/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(true));
        asUser(get(WAREHOUSES + "/" + warehouse.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("MAIN"));
    }

    @Test
    void search_AsAdmin_ShouldSeeEveryOrganization() throws Exception {
        factoryInventory.createWarehouse(organization, "MAIN");
        factoryInventory.createWarehouse(otherOrganization, "FOREIGN");

        perform(get(WAREHOUSES), UserRole.ADMIN, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2));
    }

    @Test
    void update_NamingTheSameOrganization_ShouldSucceed() throws Exception {
        Warehouse warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        String body = "{\"organizationId\":%d,\"code\":\"MAIN\",\"name\":\"Renamed\"}".formatted(organization.getId());

        perform(put(WAREHOUSES + "/" + warehouse.getId()).contentType(MediaType.APPLICATION_JSON).content(body),
                UserRole.ADMIN, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Renamed"));
    }

    @Test
    void create_AsAdminForUnknownOrganization_ShouldReturn404() throws Exception {
        String body = "{\"organizationId\":999999,\"code\":\"MAIN\",\"name\":\"Main\"}";

        perform(post(WAREHOUSES).contentType(MediaType.APPLICATION_JSON).content(body), UserRole.ADMIN, null)
                .andExpect(status().isNotFound());
    }

    @Test
    void delete_AsUser_ShouldReturn403_AndAsAdmin_ShouldDelete() throws Exception {
        Warehouse warehouse = factoryInventory.createWarehouse(organization, "MAIN");

        asUser(delete(WAREHOUSES + "/" + warehouse.getId())).andExpect(status().isForbidden());
        perform(delete(WAREHOUSES + "/" + warehouse.getId()), UserRole.ADMIN, null).andExpect(status().isNoContent());
        perform(get(WAREHOUSES + "/" + warehouse.getId()), UserRole.ADMIN, null).andExpect(status().isNotFound());
    }

    private static String json(String code, String name) {
        return "{\"code\":\"%s\",\"name\":\"%s\",\"address\":\"Kyiv\"}".formatted(code, name);
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request, UserRole.USER, organization);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, UserRole role, Organization userOrganization)
            throws Exception {
        User user = new User();
        user.setId(role.ordinal() + 930_000L);
        user.setEmail(role.name().toLowerCase() + "@warehouses.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
