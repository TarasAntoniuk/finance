package com.tarasantoniuk.finance.inventory;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.accountingpolicy.entity.AccountingPolicy;
import com.tarasantoniuk.finance.core.accountingpolicy.enums.InventoryValuationMethod;
import com.tarasantoniuk.finance.core.accountingpolicy.repository.AccountingPolicyRepository;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.security.jwt.service.JwtService;
import com.tarasantoniuk.finance.security.user.entity.User;
import com.tarasantoniuk.finance.security.user.enums.UserRole;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Sales invoices with goods lines issue them FIFO from the lots purchase invoices brought in.
 * Full stack against PostgreSQL.
 */
@AutoConfigureMockMvc
@DisplayName("Goods issued by sales invoices")
class SalesIssueStockIntegrationTest extends BaseIntegrationTest {

    private static final String PURCHASES = "/api/purchase-invoices";
    private static final String SALES = "/api/sales-invoices";
    private static final String BALANCES = "/api/inventory/reports/balances";
    private static final String TURNOVERS = "/api/inventory/reports/turnovers";
    private static final LocalDate FIRST_DELIVERY = LocalDate.of(2026, 4, 1);
    private static final LocalDate SECOND_DELIVERY = LocalDate.of(2026, 4, 10);
    private static final LocalDate SALE_DAY = LocalDate.of(2026, 4, 20);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;
    @Autowired private AccountingPolicyRepository accountingPolicyRepository;

    private Organization organization;
    private Counterparty supplier;
    private Counterparty customer;
    private Contract supplierContract;
    private Contract customerContract;
    private Currency uah;
    private AccountingPolicy policy;
    private Warehouse warehouse;
    private Item laptop;
    private Item installation;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        uah = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        supplier = factoryCore.createSupplierCounterparty();
        customer = factoryCore.createCustomerCounterparty();
        supplierContract = factoryCore.createSupplierContract(organization, supplier);
        customerContract = factoryCore.createCustomerContract(organization, customer);
        policy = factoryInventory.createAccountingPolicy(organization, SALE_DAY.getYear(), uah);
        warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        laptop = factoryInventory.createGoods("LAPTOP");
        installation = factoryInventory.createService("INSTALL");
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Nested
    @DisplayName("FIFO issue")
    class Fifo {

        private long firstDelivery;

        @BeforeEach
        void receiveTwoLots() throws Exception {
            firstDelivery = purchase("INV-1", FIRST_DELIVERY, line(laptop, "2", "1000.00"));
            purchase("INV-2", SECOND_DELIVERY, line(laptop, "3", "1200.00"));
        }

        @Test
        void post_ShouldTakeTheOldestLotFirst() throws Exception {
            long id = sale(SALE_DAY, line(laptop, "4", "1500.00"), line(installation, "1", "100.00"));

            asUser(post(SALES + "/" + id + "/post"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.warehouseId").value(warehouse.getId()))
                    .andExpect(jsonPath("$.lines[0].costOfGoods").value(4400.0))
                    .andExpect(jsonPath("$.lines[1].costOfGoods").doesNotExist())
                    .andExpect(jsonPath("$.costOfGoods").value(4400.0));

            asUser(get(BALANCES).param("date", SALE_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].lot.label").value(containsString("INV-2")))
                    .andExpect(jsonPath("$.lines[0].quantity").value(1.0))
                    .andExpect(jsonPath("$.lines[0].cost").value(1200.0));
        }

        @Test
        void post_WithTwoLinesOfOneItem_ShouldContinueFromWhereTheFirstStopped() throws Exception {
            long id = sale(SALE_DAY, line(laptop, "1", "1500.00"), line(laptop, "2", "1500.00"));

            asUser(post(SALES + "/" + id + "/post"))
                    .andExpect(jsonPath("$.lines[0].costOfGoods").value(1000.0))
                    .andExpect(jsonPath("$.lines[1].costOfGoods").value(2200.0));
        }

        @Test
        void post_ShouldShowInTheTurnovers() throws Exception {
            asUser(post(SALES + "/" + sale(SALE_DAY, line(laptop, "4", "1500.00")) + "/post"))
                    .andExpect(status().isOk());

            asUser(get(TURNOVERS).param("from", SALE_DAY.toString()).param("to", SALE_DAY.toString())
                    .param("groupBy", "ITEM"))
                    .andExpect(jsonPath("$.lines[0].openingQuantity").value(5.0))
                    .andExpect(jsonPath("$.lines[0].issueQuantity").value(4.0))
                    .andExpect(jsonPath("$.lines[0].issueCost").value(4400.0))
                    .andExpect(jsonPath("$.lines[0].closingCost").value(1200.0))
                    .andExpect(jsonPath("$.issueCost").value(4400.0));
        }

        @Test
        void post_MoreThanInStock_ShouldReturn422AndStayDraftWithoutNumber() throws Exception {
            long id = sale(SALE_DAY, line(laptop, "6", "1500.00"));

            asUser(post(SALES + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.message").value(containsString("LAPTOP: 6 to issue, but only 5")));
            asUser(get(SALES + "/" + id))
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.number").doesNotExist());
            asUser(get("/api/settlements/receivables")).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        void post_BeforeTheSecondDelivery_ShouldUseOnlyTheFirstLot() throws Exception {
            long id = sale(SECOND_DELIVERY.minusDays(1), line(laptop, "3", "1500.00"));

            asUser(post(SALES + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.message").value(containsString("only 2 received on or before")));
        }

        @Test
        void unpost_ShouldReturnTheGoodsToTheirLots() throws Exception {
            long id = sale(SALE_DAY, line(laptop, "4", "1500.00"));
            asUser(post(SALES + "/" + id + "/post")).andExpect(status().isOk());

            asUser(post(SALES + "/" + id + "/unpost"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines[0].costOfGoods").doesNotExist())
                    .andExpect(jsonPath("$.costOfGoods").doesNotExist());
            asUser(get(BALANCES).param("date", SALE_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.totalCost").value(5600.0));
        }

        @Test
        void unpostPurchase_WhileItsGoodsAreSold_ShouldReturn409UntilTheSaleIsUnposted() throws Exception {
            long saleId = sale(SALE_DAY, line(laptop, "1", "1500.00"));
            asUser(post(SALES + "/" + saleId + "/post")).andExpect(status().isOk());

            asUser(post(PURCHASES + "/" + firstDelivery + "/unpost")).andExpect(status().isConflict());

            asUser(post(SALES + "/" + saleId + "/unpost")).andExpect(status().isOk());
            asUser(post(PURCHASES + "/" + firstDelivery + "/unpost")).andExpect(status().isOk());
        }
    }

    /**
     * 3 units for 100.00: each take costs its share of what is left (100.00 / 3, then 66.67 / 2), so the
     * three takes add up to the lot's cost exactly.
     */
    @Test
    void post_PartOfALot_ShouldSplitItsCostWithoutLosingCents() throws Exception {
        purchase("INV-1", FIRST_DELIVERY, line(laptop, "3", "33.3333"));

        String first = postedSaleCost(line(laptop, "1", "50.00"));
        String second = postedSaleCost(line(laptop, "1", "50.00"));
        String last = postedSaleCost(line(laptop, "1", "50.00"));

        assertThat(List.of(first, second, last)).containsExactly("33.33", "33.34", "33.33");
        assertThat(List.of(first, second, last).stream().map(BigDecimal::new).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo("100.00");
    }

    @Test
    void post_WithGoodsAndNoWarehouse_ShouldBeRefusedOnCreate() throws Exception {
        asUser(post(SALES).contentType(MediaType.APPLICATION_JSON)
                .content(saleJson(SALE_DAY, null, line(laptop, "1", "10.00"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("warehouse is required")));
    }

    @Test
    void post_UnderLifoPolicy_ShouldReturn422() throws Exception {
        purchase("INV-1", FIRST_DELIVERY, line(laptop, "1", "1000.00"));
        policy.setInventoryValuationMethod(InventoryValuationMethod.LIFO);
        accountingPolicyRepository.save(policy);
        long id = sale(SALE_DAY, line(laptop, "1", "1500.00"));

        asUser(post(SALES + "/" + id + "/post"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(containsString("only FIFO is supported")));
    }

    private String postedSaleCost(String line) throws Exception {
        long id = sale(SALE_DAY, line);
        String response = asUser(post(SALES + "/" + id + "/post")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return response.replaceFirst("(?s).*\"costOfGoods\":([0-9.]+)\\}.*", "$1");
    }

    private long purchase(String number, LocalDate issueDate, String... lines) throws Exception {
        String body = """
                {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"%s","issueDate":"%s",
                 "currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(supplier.getId(), supplierContract.getId(), number, issueDate, uah.getId(),
                warehouse.getId(), String.join(",", lines));
        long id = created(asUser(post(PURCHASES).contentType(MediaType.APPLICATION_JSON).content(body)));
        asUser(post(PURCHASES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private long sale(LocalDate issueDate, String... lines) throws Exception {
        return created(asUser(post(SALES).contentType(MediaType.APPLICATION_JSON)
                .content(saleJson(issueDate, warehouse, lines))));
    }

    private String saleJson(LocalDate issueDate, Warehouse saleWarehouse, String... lines) {
        String warehouseId = saleWarehouse != null ? saleWarehouse.getId().toString() : "null";
        return """
                {"customerId":%d,"contractId":%d,"issueDate":"%s","currencyId":%d,"warehouseId":%s,"lines":[%s]}
                """.formatted(customer.getId(), customerContract.getId(), issueDate, uah.getId(), warehouseId,
                String.join(",", lines));
    }

    private static long created(ResultActions result) throws Exception {
        String response = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return Long.parseLong(response.replaceFirst("^\\{\"id\":(\\d+).*", "$1").replaceAll("(?s)[^0-9].*", ""));
    }

    private static String line(Item item, String quantity, String price) {
        return "{\"itemId\":%d,\"quantity\":%s,\"unitPriceNet\":%s}".formatted(item.getId(), quantity, price);
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        User user = new User();
        user.setId(UserRole.USER.ordinal() + 950_000L);
        user.setEmail("user@sales-stock.test");
        user.setRole(UserRole.USER);
        user.setOrganization(organization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
