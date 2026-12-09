package com.tarasantoniuk.finance.sales.salesinvoice.controller;

import com.jayway.jsonpath.JsonPath;
import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import com.tarasantoniuk.finance.core.item.enums.VatCategory;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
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
import org.junit.jupiter.api.Nested;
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
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Full stack against PostgreSQL: authorization, organization scoping, numbering on posting and the
 * receivable written to counterparty settlements.
 */
@AutoConfigureMockMvc
@DisplayName("Sales invoices")
class SalesInvoiceControllerIntegrationTest extends BaseIntegrationTest {

    private static final LocalDate ISSUE_DATE = LocalDate.of(2026, 11, 20);
    private static final long UNKNOWN_ID = 999_999L;

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private ItemRepository itemRepository;
    @Autowired private CounterpartyRepository counterpartyRepository;
    @Autowired private SettlementService settlementService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Organization otherOrganization;
    private Counterparty customer;
    private Counterparty supplier;
    private Contract contract;
    private Currency currency;
    private Item consulting;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        currency = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        otherOrganization = factoryCore.createOrganization("Other LLC", "UA200", country);
        customer = factoryCore.createCustomerCounterparty();
        supplier = factoryCore.createSupplierCounterparty();
        contract = factoryCore.createCustomerContract(organization, customer);
        consulting = item();
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Nested
    @DisplayName("Drafts")
    class Drafts {

        @Test
        void create_AsUser_ShouldComputeTotalsWithoutNumber() throws Exception {
            asUser(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson(ISSUE_DATE, contract)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.number").value(nullValue()))
                    .andExpect(jsonPath("$.customerName").value(customer.getName()))
                    .andExpect(jsonPath("$.contractNumber").value(contract.getNumber()))
                    .andExpect(jsonPath("$.lines[0].unitCode").value("HUR"))
                    .andExpect(jsonPath("$.totalNet").value(480.0))
                    .andExpect(jsonPath("$.totalVat").value(96.0))
                    .andExpect(jsonPath("$.totalGross").value(576.0));
        }

        @Test
        void create_WithSupplierContract_ShouldReturn400() throws Exception {
            Contract supplierContract = factoryCore.createSupplierContract(organization, customer);

            asUser(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson(ISSUE_DATE, supplierContract)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("CUSTOMER is required")));
        }

        @Test
        void create_ForSupplierOnlyCounterparty_ShouldReturn400() throws Exception {
            String body = invoiceJson(ISSUE_DATE, contract)
                    .replace("\"customerId\":" + customer.getId(), "\"customerId\":" + supplier.getId());

            asUser(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("not a customer")));
        }

        @Test
        void create_WithoutLines_ShouldReturn400() throws Exception {
            String body = invoiceJson(ISSUE_DATE, contract).replaceAll("\"lines\":\\[.*]", "\"lines\":[]");

            asUser(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void getById_OfAnotherOrganization_ShouldReturn403() throws Exception {
            long id = createDraft(ISSUE_DATE);

            perform(get("/api/sales-invoices/{id}", id), UserRole.USER, otherOrganization)
                    .andExpect(status().isForbidden());
        }

        @Test
        void search_ShouldFilterByCustomerAndStatus() throws Exception {
            createDraft(ISSUE_DATE);
            asUser(post("/api/sales-invoices/{id}/post", createDraft(ISSUE_DATE))).andExpect(status().isOk());

            asUser(get("/api/sales-invoices").param("customerId", customer.getId().toString())
                    .param("status", "POSTED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.length()").value(1))
                    .andExpect(jsonPath("$.content[0].number").value("SI-2026-00001"));
        }

        @Test
        void update_Draft_ShouldReplaceLines() throws Exception {
            long id = createDraft(ISSUE_DATE);
            String body = invoiceJson(ISSUE_DATE, contract).replace("\"quantity\":8", "\"quantity\":10");

            asUser(put("/api/sales-invoices/{id}", id).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.totalNet").value(600.0));
        }

        @Test
        void delete_UnnumberedDraftAsAdmin_ShouldReturn204() throws Exception {
            long id = createDraft(ISSUE_DATE);

            asUser(delete("/api/sales-invoices/{id}", id)).andExpect(status().isForbidden());
            perform(delete("/api/sales-invoices/{id}", id), UserRole.ADMIN, null).andExpect(status().isNoContent());
        }
    }

    @Nested
    @DisplayName("Validation and lookups")
    class Validation {

        @Test
        void create_WithDueDateBeforeIssueDate_ShouldReturn400() throws Exception {
            String body = invoiceJson(ISSUE_DATE, contract)
                    .replace("\"dueDate\":\"" + ISSUE_DATE.plusDays(30), "\"dueDate\":\"" + ISSUE_DATE.minusDays(1));

            create(body).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("before the issue date")));
        }

        @Test
        void create_WithUnknownCurrency_ShouldReturn404() throws Exception {
            create(invoiceJson(ISSUE_DATE, contract)
                    .replace("\"currencyId\":" + currency.getId(), "\"currencyId\":" + UNKNOWN_ID))
                    .andExpect(status().isNotFound());
        }

        @Test
        void create_WithUnknownCustomer_ShouldReturn404() throws Exception {
            create(invoiceJson(ISSUE_DATE, contract)
                    .replace("\"customerId\":" + customer.getId(), "\"customerId\":" + UNKNOWN_ID))
                    .andExpect(status().isNotFound());
        }

        @Test
        void create_ForInactiveCustomer_ShouldReturn400() throws Exception {
            customer.setIsActive(false);
            counterpartyRepository.save(customer);

            create(invoiceJson(ISSUE_DATE, contract)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("is inactive")));
        }

        @Test
        void create_WithUnknownItem_ShouldReturn404() throws Exception {
            create(invoiceJson(ISSUE_DATE, contract)
                    .replace("\"itemId\":" + consulting.getId(), "\"itemId\":" + UNKNOWN_ID))
                    .andExpect(status().isNotFound());
        }

        @Test
        void create_WithInactiveItem_ShouldReturn400() throws Exception {
            consulting.setIsActive(false);
            itemRepository.save(consulting);

            create(invoiceJson(ISSUE_DATE, contract)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("CONS-H is inactive")));
        }

        @Test
        void create_WithVatCategoryOrRateAlone_ShouldReturn400() throws Exception {
            create(invoiceJson(ISSUE_DATE, contract).replace("\"unitPriceNet\":60.00", "\"unitPriceNet\":60.00,\"vatCategory\":\"S\""))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("VAT category and rate together")));
            create(invoiceJson(ISSUE_DATE, contract).replace("\"unitPriceNet\":60.00", "\"unitPriceNet\":60.00,\"vatRate\":20.00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("VAT category and rate together")));
        }

        @Test
        void create_WithGoodsLineButNoWarehouse_ShouldReturn400() throws Exception {
            Item goods = new Item();
            goods.setCode("LAPTOP");
            goods.setName("Laptop");
            goods.setType(ItemType.GOODS);
            goods.setUnitCode("H87");
            goods.setVatCategory(VatCategory.S);
            goods.setVatRate(new BigDecimal("20.00"));
            goods = itemRepository.save(goods);

            create(invoiceJson(ISSUE_DATE, contract).replace("\"itemId\":" + consulting.getId(), "\"itemId\":" + goods.getId()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("A warehouse is required")));
        }

        @Test
        void post_AfterTheItemBecameGoods_ShouldAskForAWarehouse() throws Exception {
            long id = createDraft(ISSUE_DATE);
            consulting.setType(ItemType.GOODS);
            itemRepository.save(consulting);

            asUser(post("/api/sales-invoices/{id}/post", id))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("A warehouse is required")));
        }

        @Test
        void create_WithPostingDateTime_ShouldUseIt() throws Exception {
            create(invoiceJson(ISSUE_DATE, contract).replace("\"currencyId\"", "\"postingDateTime\":\"2026-11-21T15:30:00\",\"currencyId\""))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.postingDateTime").value("2026-11-21T15:30:00"));
        }

        @Test
        void post_WithZeroTotal_ShouldReturn400() throws Exception {
            String response = create(invoiceJson(ISSUE_DATE, contract).replace("\"unitPriceNet\":60.00", "\"unitPriceNet\":0"))
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();

            asUser(post("/api/sales-invoices/{id}/post", idOf(response)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("must be positive")));
        }

        @Test
        void getAndPost_UnknownInvoice_ShouldReturn404() throws Exception {
            asUser(get("/api/sales-invoices/{id}", UNKNOWN_ID)).andExpect(status().isNotFound());
            asUser(post("/api/sales-invoices/{id}/post", UNKNOWN_ID)).andExpect(status().isNotFound());
        }

        @Test
        void search_AsAdmin_ShouldSeeEveryOrganization() throws Exception {
            perform(get("/api/sales-invoices"), UserRole.ADMIN, null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content.length()").value(0));
            createDraft(ISSUE_DATE);

            perform(get("/api/sales-invoices"), UserRole.ADMIN, null)
                    .andExpect(jsonPath("$.content.length()").value(1));
        }

        private ResultActions create(String body) throws Exception {
            return asUser(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON).content(body));
        }
    }

    @Nested
    @DisplayName("Numbering on posting")
    class Numbering {

        @Test
        void post_ShouldAssignConsecutiveNumbersPerOrganizationAndYear() throws Exception {
            postInvoice(createDraft(ISSUE_DATE)).andExpect(jsonPath("$.number").value("SI-2026-00001"));
            postInvoice(createDraft(ISSUE_DATE)).andExpect(jsonPath("$.number").value("SI-2026-00002"));
            postInvoice(createDraft(LocalDate.of(2027, 1, 5))).andExpect(jsonPath("$.number").value("SI-2027-00001"));
        }

        @Test
        void post_InAnotherOrganization_ShouldStartItsOwnSeries() throws Exception {
            postInvoice(createDraft(ISSUE_DATE)).andExpect(jsonPath("$.number").value("SI-2026-00001"));
            Contract otherContract = factoryCore.createCustomerContract(otherOrganization, customer);

            String response = perform(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson(ISSUE_DATE, otherContract)), UserRole.USER, otherOrganization)
                    .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
            perform(post("/api/sales-invoices/{id}/post", idOf(response)), UserRole.USER, otherOrganization)
                    .andExpect(jsonPath("$.number").value("SI-2026-00001"));
        }

        @Test
        void unpostAndRepost_ShouldKeepTheNumber() throws Exception {
            long id = createDraft(ISSUE_DATE);
            postInvoice(id);
            long second = createDraft(ISSUE_DATE);

            asUser(post("/api/sales-invoices/{id}/unpost", id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.number").value("SI-2026-00001"));
            postInvoice(id).andExpect(jsonPath("$.number").value("SI-2026-00001"));
            postInvoice(second).andExpect(jsonPath("$.number").value("SI-2026-00002"));
        }

        @Test
        void delete_NumberedDraft_ShouldReturn409() throws Exception {
            long id = createDraft(ISSUE_DATE);
            postInvoice(id);
            asUser(post("/api/sales-invoices/{id}/unpost", id)).andExpect(status().isOk());

            perform(delete("/api/sales-invoices/{id}", id), UserRole.ADMIN, null)
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("SI-2026-00001")));
        }

        @Test
        void post_Twice_ShouldReturn409() throws Exception {
            long id = createDraft(ISSUE_DATE);
            postInvoice(id);

            asUser(post("/api/sales-invoices/{id}/post", id)).andExpect(status().isConflict());
        }
    }

    @Nested
    @DisplayName("Receivables")
    class Receivables {

        @Test
        void post_ShouldOpenReceivableShownInReports() throws Exception {
            postInvoice(createDraft(ISSUE_DATE));

            asUser(get("/api/settlements/receivables"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].counterpartyId").value(customer.getId()))
                    .andExpect(jsonPath("$[0].balance").value(576.0));
            asUser(get("/api/settlements/payables")).andExpect(jsonPath("$.length()").value(0));
            asUser(get("/api/settlements/balances"))
                    .andExpect(jsonPath("$[0].balance").value(-576.0))
                    .andExpect(jsonPath("$[0].contracts[0].contractType").value("CUSTOMER"))
                    .andExpect(jsonPath("$[0].contracts[0].documents[0].documentType").value("SalesInvoice"));
        }

        @Test
        void post_ShouldConsumeCustomerAdvance() throws Exception {
            settlementService.postPayment(key(), new DocumentRef("BankReceipt", 1L),
                    LocalDateTime.of(2026, 11, 1, 10, 0), new BigDecimal("100.00"), List.of());

            postInvoice(createDraft(ISSUE_DATE));

            asUser(get("/api/settlements/receivables"))
                    .andExpect(jsonPath("$[0].balance").value(476.0))
                    .andExpect(jsonPath("$[0].openItems").value(1));
        }

        @Test
        void unpost_ShouldRemoveReceivable() throws Exception {
            long id = createDraft(ISSUE_DATE);
            postInvoice(id);

            asUser(post("/api/sales-invoices/{id}/unpost", id)).andExpect(status().isOk());

            asUser(get("/api/settlements/receivables")).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        void unpost_WithReceiptAllocated_ShouldReturn409() throws Exception {
            long id = createDraft(ISSUE_DATE);
            postInvoice(id);
            settlementService.postPayment(key(), new DocumentRef("BankReceipt", 2L),
                    LocalDateTime.of(2026, 11, 25, 10, 0), new BigDecimal("50.00"), List.of());

            asUser(post("/api/sales-invoices/{id}/unpost", id)).andExpect(status().isConflict());
        }

        @Test
        void receivables_OfOverdueInvoice_ShouldShowOverdueAmount() throws Exception {
            postInvoice(createDraft(LocalDate.now().minusDays(60)));

            asUser(get("/api/settlements/receivables"))
                    .andExpect(jsonPath("$[0].overdue").value(576.0));
        }
    }

    private ResultActions postInvoice(long id) throws Exception {
        return asUser(post("/api/sales-invoices/{id}/post", id)).andExpect(status().isOk());
    }

    private long createDraft(LocalDate issueDate) throws Exception {
        String response = asUser(post("/api/sales-invoices").contentType(MediaType.APPLICATION_JSON)
                .content(invoiceJson(issueDate, contract)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return idOf(response);
    }

    private static long idOf(String response) {
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private String invoiceJson(LocalDate issueDate, Contract invoiceContract) {
        return """
                {"customerId":%d,"contractId":%d,"issueDate":"%s","dueDate":"%s","currencyId":%d,
                 "lines":[{"itemId":%d,"quantity":8,"unitPriceNet":60.00}]}
                """.formatted(customer.getId(), invoiceContract.getId(), issueDate, issueDate.plusDays(30),
                currency.getId(), consulting.getId());
    }

    private Item item() {
        Item item = new Item();
        item.setCode("CONS-H");
        item.setName("Consulting hour");
        item.setType(ItemType.SERVICE);
        item.setUnitCode("HUR");
        item.setVatCategory(VatCategory.S);
        item.setVatRate(new BigDecimal("20.00"));
        return itemRepository.save(item);
    }

    private SettlementKey key() {
        return new SettlementKey(organization.getId(), customer.getId(), contract.getId(), currency.getId());
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request, UserRole.USER, organization);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, UserRole role, Organization userOrganization)
            throws Exception {
        User user = new User();
        user.setId(role.ordinal() + 940_000L);
        user.setEmail(role.name().toLowerCase() + "@sales.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
