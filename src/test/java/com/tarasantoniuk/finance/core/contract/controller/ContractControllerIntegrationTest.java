package com.tarasantoniuk.finance.core.contract.controller;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.security.jwt.service.JwtService;
import com.tarasantoniuk.finance.security.user.entity.User;
import com.tarasantoniuk.finance.security.user.enums.UserRole;
import com.tarasantoniuk.finance.settlement.model.DocumentRef;
import com.tarasantoniuk.finance.settlement.model.SettlementKey;
import com.tarasantoniuk.finance.settlement.service.SettlementService;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full stack against PostgreSQL: JWT filter, authorization, organization scoping and the rules that
 * keep a contract's counterparty, type and currency fixed.
 */
@AutoConfigureMockMvc
@DisplayName("Contracts")
class ContractControllerIntegrationTest extends BaseIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private SettlementService settlementService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Organization otherOrganization;
    private Counterparty supplier;
    private Currency currency;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        currency = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        otherOrganization = factoryCore.createOrganization("Other LLC", "UA200", country);
        supplier = factoryCore.createSupplierCounterparty();
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Test
    void create_AsUser_ShouldUseOwnOrganization() throws Exception {
        asUser(post("/api/contracts").contentType(MediaType.APPLICATION_JSON).content(contractJson("2026/15", "SUPPLIER")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.organizationId").value(organization.getId()))
                .andExpect(jsonPath("$.counterpartyName").value(supplier.getName()))
                .andExpect(jsonPath("$.type").value("SUPPLIER"))
                .andExpect(jsonPath("$.currencyId").value(currency.getId()))
                .andExpect(jsonPath("$.currencyCode").value("UAH"))
                .andExpect(jsonPath("$.isActive").value(true));
    }

    @Test
    void create_WithDuplicateNumber_ShouldReturn409() throws Exception {
        asUser(post("/api/contracts").contentType(MediaType.APPLICATION_JSON).content(contractJson("2026/15", "SUPPLIER")))
                .andExpect(status().isCreated());

        asUser(post("/api/contracts").contentType(MediaType.APPLICATION_JSON).content(contractJson("2026/15", "CUSTOMER")))
                .andExpect(status().isConflict());
    }

    @Test
    void create_WithoutType_ShouldReturn400() throws Exception {
        String body = contractJson("2026/15", "SUPPLIER").replace("\"type\":\"SUPPLIER\",", "");

        asUser(post("/api/contracts").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
    }

    @Test
    void update_ShouldChangeNumberAndKeepFixedFields() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);

        asUser(put("/api/contracts/{id}", contract.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(contractJsonWithoutCurrency("2026/16", "SUPPLIER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value("2026/16"));
    }

    @Test
    void update_ChangingType_ShouldReturn400() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);

        asUser(put("/api/contracts/{id}", contract.getId()).contentType(MediaType.APPLICATION_JSON)
                .content(contractJsonWithoutCurrency("2026/16", "CUSTOMER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("cannot change")));
    }

    @Test
    void getById_OfAnotherOrganization_ShouldReturn403() throws Exception {
        Contract foreign = factoryCore.createSupplierContract(otherOrganization, supplier);

        asUser(get("/api/contracts/{id}", foreign.getId())).andExpect(status().isForbidden());
    }

    @Test
    void search_AsUser_ShouldListOnlyOwnOrganization() throws Exception {
        factoryCore.createSupplierContract(organization, supplier);
        factoryCore.createSupplierContract(otherOrganization, supplier);

        asUser(get("/api/contracts").param("counterpartyId", supplier.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].organizationId").value(organization.getId()));
    }

    @Test
    void deactivate_ShouldHideFromActiveSearch() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);

        asUser(patch("/api/contracts/{id}/deactivate", contract.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));
        asUser(get("/api/contracts").param("activeOnly", "true"))
                .andExpect(jsonPath("$.content.length()").value(0));
    }

    @Test
    void getAndActivate_ShouldReturnTheContractActiveAgain() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);
        asUser(patch("/api/contracts/{id}/deactivate", contract.getId())).andExpect(status().isOk());

        asUser(patch("/api/contracts/{id}/activate", contract.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(true));
        asUser(get("/api/contracts/{id}", contract.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.number").value(contract.getNumber()));
    }

    @Test
    void delete_AsUser_ShouldReturn403() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);

        asUser(delete("/api/contracts/{id}", contract.getId())).andExpect(status().isForbidden());
    }

    @Test
    void delete_WithSettlements_ShouldReturn409() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);
        settlementService.postInvoice(
                new SettlementKey(organization.getId(), supplier.getId(), contract.getId(), currency.getId()),
                new DocumentRef("PurchaseInvoice", 1L), LocalDateTime.now(), LocalDate.now(), BigDecimal.TEN);

        perform(delete("/api/contracts/{id}", contract.getId()), UserRole.ADMIN, organization)
                .andExpect(status().isConflict());
    }

    @Test
    void delete_Unused_AsAdmin_ShouldReturn204() throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);

        perform(delete("/api/contracts/{id}", contract.getId()), UserRole.ADMIN, organization)
                .andExpect(status().isNoContent());
    }

    private String contractJson(String number, String type) {
        return """
                {"counterpartyId":%d,"type":"%s","number":"%s","contractDate":"2026-01-10","currencyId":%d}
                """.formatted(supplier.getId(), type, number, currency.getId());
    }

    private String contractJsonWithoutCurrency(String number, String type) {
        return """
                {"counterpartyId":%d,"type":"%s","number":"%s","contractDate":"2026-01-10"}
                """.formatted(supplier.getId(), type, number);
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request, UserRole.USER, organization);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, UserRole role, Organization userOrganization)
            throws Exception {
        User user = new User();
        user.setId(role.ordinal() + 930_000L);
        user.setEmail(role.name().toLowerCase() + "@contracts.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
