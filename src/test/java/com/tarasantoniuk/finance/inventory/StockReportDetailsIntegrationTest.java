package com.tarasantoniuk.finance.inventory;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty.CounterpartyType;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotRepository;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.entity.PurchaseInvoice;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Stock reports in detail: supplier and lot filters, unit cost, quantities per unit, the movements behind
 * the turnovers and CSV export. Full stack against PostgreSQL.
 */
@AutoConfigureMockMvc
@DisplayName("Stock report details")
class StockReportDetailsIntegrationTest extends BaseIntegrationTest {

    private static final String PURCHASES = "/api/purchase-invoices";
    private static final String SALES = "/api/sales-invoices";
    private static final String REPORTS = "/api/inventory/reports";
    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 5, 4);
    private static final LocalDate SECOND_DAY = LocalDate.of(2026, 5, 11);
    private static final LocalDate SALE_DAY = LocalDate.of(2026, 5, 18);
    private static final String KILOGRAM = "KGM";
    private static final String PIECE = "C62";

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;
    @Autowired private InventoryLotRepository lotRepository;

    private Organization organization;
    private Currency uah;
    private Warehouse warehouse;
    private Counterparty alpha;
    private Counterparty beta;
    private Counterparty customer;
    private Contract customerContract;
    private Item laptop;
    private Item cable;
    private long alphaInvoice;
    private long saleInvoice;

    @BeforeEach
    void setUp() throws Exception {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        uah = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        alpha = factoryCore.createCounterparty("Alpha Supply", "SUP-A", CounterpartyType.SUPPLIER);
        beta = factoryCore.createCounterparty("Beta Trade", "SUP-B", CounterpartyType.SUPPLIER);
        customer = factoryCore.createCustomerCounterparty();
        customerContract = factoryCore.createCustomerContract(organization, customer);
        factoryInventory.createAccountingPolicy(organization, FIRST_DAY.getYear(), uah);
        warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        laptop = factoryInventory.createGoods("LAPTOP");
        cable = factoryInventory.createGoods("CABLE", KILOGRAM);

        alphaInvoice = purchase(alpha, "A-1", FIRST_DAY,
                line(laptop, "2", "1000.00"), line(laptop, "1", "1100.00"), line(cable, "10", "3.00"));
        purchase(beta, "B-1", SECOND_DAY, line(laptop, "1", "1200.00"));
        saleInvoice = sale(SALE_DAY, line(laptop, "2", "1500.00"));
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Nested
    @DisplayName("Balances and turnovers")
    class BalancesAndTurnovers {

        @Test
        void balances_ShouldNameTheSupplierAndTheUnitCostOfEachLot() throws Exception {
            asUser(get(REPORTS + "/balances").param("date", SECOND_DAY.toString())
                    .param("itemId", laptop.getId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[0].lot.supplier.name").value("Alpha Supply"))
                    .andExpect(jsonPath("$.lines[0].lot.documentType").value(PurchaseInvoice.DOCUMENT_TYPE))
                    .andExpect(jsonPath("$.lines[0].lot.documentId").value(alphaInvoice))
                    .andExpect(jsonPath("$.lines[0].quantity").value(3.0))
                    .andExpect(jsonPath("$.lines[0].cost").value(3100.0))
                    .andExpect(jsonPath("$.lines[0].unitCost").value(1033.3333))
                    .andExpect(jsonPath("$.lines[1].lot.supplier.name").value("Beta Trade"))
                    .andExpect(jsonPath("$.lines[1].unitCost").value(1200.0));
        }

        @Test
        void stockOnHand_ShouldListItemsOfAWarehouseByCode() throws Exception {
            asUser(get("/api/inventory/stock"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(2))
                    .andExpect(jsonPath("$[0].item.code").value("CABLE"))
                    .andExpect(jsonPath("$[0].onHand").value(10.0))
                    .andExpect(jsonPath("$[1].item.code").value("LAPTOP"))
                    .andExpect(jsonPath("$[1].onHand").value(2.0));
        }

        @Test
        void balances_OfOneSupplier_ShouldKeepItsLotsOnly() throws Exception {
            asUser(get(REPORTS + "/balances").param("date", SECOND_DAY.toString())
                    .param("supplierId", beta.getId().toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].lot.label").value(containsString("B-1")))
                    .andExpect(jsonPath("$.totalCost").value(1200.0));
        }

        @Test
        void balances_OfOneLot_ShouldKeepItOnly() throws Exception {
            Long cableLot = lotRepository.findByDocumentTypeAndDocumentIdAndItemId(PurchaseInvoice.DOCUMENT_TYPE,
                    alphaInvoice, cable.getId()).orElseThrow().getId();

            asUser(get(REPORTS + "/balances").param("date", SECOND_DAY.toString())
                    .param("lotId", cableLot.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].item.code").value("CABLE"))
                    .andExpect(jsonPath("$.lines[0].unitCost").value(3.0));
        }

        @Test
        void balances_ShouldTotalQuantitiesPerUnit() throws Exception {
            asUser(get(REPORTS + "/balances").param("date", SECOND_DAY.toString()).param("groupBy", "WAREHOUSE"))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].unitCost").doesNotExist())
                    .andExpect(jsonPath("$.quantityByUnit.length()").value(2))
                    .andExpect(jsonPath("$.quantityByUnit[0].unitCode").value(PIECE))
                    .andExpect(jsonPath("$.quantityByUnit[0].quantity").value(4.0))
                    .andExpect(jsonPath("$.quantityByUnit[1].unitCode").value(KILOGRAM))
                    .andExpect(jsonPath("$.quantityByUnit[1].quantity").value(10.0));
        }

        @Test
        void turnovers_ShouldTotalQuantitiesPerUnitAndPriceTheClosing() throws Exception {
            asUser(get(REPORTS + "/turnovers").param("from", SECOND_DAY.toString()).param("to", SALE_DAY.toString())
                    .param("groupBy", "ITEM").param("itemId", laptop.getId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines[0].closingQuantity").value(2.0))
                    .andExpect(jsonPath("$.lines[0].closingCost").value(2233.33))
                    .andExpect(jsonPath("$.lines[0].closingUnitCost").value(1116.665))
                    .andExpect(jsonPath("$.quantityByUnit.length()").value(1))
                    .andExpect(jsonPath("$.quantityByUnit[0].openingQuantity").value(3.0))
                    .andExpect(jsonPath("$.quantityByUnit[0].receiptQuantity").value(1.0))
                    .andExpect(jsonPath("$.quantityByUnit[0].issueQuantity").value(2.0))
                    .andExpect(jsonPath("$.quantityByUnit[0].closingQuantity").value(2.0));
        }
    }

    @Nested
    @DisplayName("Movements")
    class Movements {

        @Test
        void movements_ShouldListEachDocumentWithWhatIsLeftOfItsLot() throws Exception {
            asUser(get(REPORTS + "/movements").param("from", FIRST_DAY.toString()).param("to", SALE_DAY.toString())
                    .param("itemId", laptop.getId().toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines.length()").value(3))
                    .andExpect(jsonPath("$.lines[0].direction").value("RECEIPT"))
                    .andExpect(jsonPath("$.lines[0].documentLabel").value("Purchase invoice A-1, Alpha Supply"))
                    .andExpect(jsonPath("$.lines[0].quantity").value(3.0))
                    .andExpect(jsonPath("$.lines[0].lotBalanceQuantity").value(3.0))
                    .andExpect(jsonPath("$.lines[1].lot.supplier.name").value("Beta Trade"))
                    .andExpect(jsonPath("$.lines[2].direction").value("ISSUE"))
                    .andExpect(jsonPath("$.lines[2].documentType").value("SalesInvoice"))
                    .andExpect(jsonPath("$.lines[2].documentId").value(saleInvoice))
                    .andExpect(jsonPath("$.lines[2].documentLabel")
                            .value("Sales invoice SI-2026-00001, " + customer.getName()))
                    .andExpect(jsonPath("$.lines[2].storno").value(false))
                    .andExpect(jsonPath("$.lines[2].quantity").value(-2.0))
                    .andExpect(jsonPath("$.lines[2].cost").value(-2066.67))
                    .andExpect(jsonPath("$.lines[2].unitCost").value(1033.335))
                    .andExpect(jsonPath("$.lines[2].lotBalanceQuantity").value(1.0))
                    .andExpect(jsonPath("$.lines[2].lotBalanceCost").value(1033.33))
                    .andExpect(jsonPath("$.openingCost").value(0))
                    .andExpect(jsonPath("$.receiptCost").value(4300.0))
                    .andExpect(jsonPath("$.issueCost").value(2066.67))
                    .andExpect(jsonPath("$.closingCost").value(2233.33));
        }

        @Test
        void movements_FromTheMiddle_ShouldStartFromTheLotBalances() throws Exception {
            asUser(get(REPORTS + "/movements").param("from", SALE_DAY.toString()).param("to", SALE_DAY.toString())
                    .param("itemId", laptop.getId().toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].lotBalanceQuantity").value(1.0))
                    .andExpect(jsonPath("$.openingCost").value(4300.0))
                    .andExpect(jsonPath("$.closingCost").value(2233.33));
        }

        @Test
        void movements_AfterUnposting_ShouldShowTheStornoUnderTheSameDocument() throws Exception {
            asUser(post(SALES + "/" + saleInvoice + "/unpost")).andExpect(status().isOk());

            asUser(get(REPORTS + "/movements").param("from", SALE_DAY.toString()).param("to", SALE_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[1].storno").value(true))
                    .andExpect(jsonPath("$.lines[1].direction").value("ISSUE"))
                    .andExpect(jsonPath("$.lines[1].quantity").value(2.0))
                    .andExpect(jsonPath("$.lines[1].documentLabel").value(containsString("SI-2026-00001")))
                    .andExpect(jsonPath("$.lines[1].lotBalanceQuantity").value(3.0))
                    .andExpect(jsonPath("$.issueCost").value(0));
        }

        @Test
        void movements_WithStartAfterEnd_ShouldReturn400() throws Exception {
            asUser(get(REPORTS + "/movements").param("from", SALE_DAY.toString()).param("to", FIRST_DAY.toString()))
                    .andExpect(status().isBadRequest());
        }
    }

    @Nested
    @DisplayName("CSV export")
    class Export {

        @Test
        void balancesCsv_ShouldBeAnAttachmentWithOneRowPerLineAndATotal() throws Exception {
            String csv = csv(asUser(get(REPORTS + "/balances.csv").param("date", SECOND_DAY.toString()))
                    .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                            containsString("stock-balances-" + SECOND_DAY + ".csv"))));

            assertThat(csv).startsWith("﻿Warehouse code,Warehouse,Item code,Item,Unit,Lot,Lot date,Supplier,"
                    + "Quantity,Unit cost,Cost\r\n");
            assertThat(csv.split("\r\n")).hasSize(5);
            assertThat(csv).contains("MAIN,MAIN warehouse,LAPTOP,LAPTOP,C62,\"Purchase invoice A-1, Alpha Supply\"");
            assertThat(csv).endsWith("Total,,,,,,,,,,4330.00\r\n");
        }

        @Test
        void turnoversCsv_ShouldExportTheTurnovers() throws Exception {
            String csv = csv(asUser(get(REPORTS + "/turnovers.csv").param("from", FIRST_DAY.toString())
                    .param("to", SALE_DAY.toString()).param("groupBy", "ITEM")));

            assertThat(csv).contains(",,LAPTOP,LAPTOP,C62,,,,0,0,4.0000,4300.00,2.0000,2066.67,2.0000,1116.6650,2233.33\r\n");
            assertThat(csv).endsWith("Total,,,,,,,,,0,,4330.00,,2066.67,,,2263.33\r\n");
        }

        @Test
        void movementsCsv_ShouldListTheDocumentsAndTheTotals() throws Exception {
            String csv = csv(asUser(get(REPORTS + "/movements.csv").param("from", SALE_DAY.toString())
                    .param("to", SALE_DAY.toString())));

            assertThat(csv).contains("\"Sales invoice SI-2026-00001, " + customer.getName() + "\",ISSUE,false");
            assertThat(csv).endsWith("Closing cost,2263.33\r\n");
        }

        private String csv(ResultActions result) throws Exception {
            byte[] body = result.andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8"))
                    .andReturn().getResponse().getContentAsByteArray();
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private long purchase(Counterparty supplier, String number, LocalDate issueDate, String... lines)
            throws Exception {
        Contract contract = factoryCore.createSupplierContract(organization, supplier);
        String body = """
                {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"%s","issueDate":"%s",
                 "currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(supplier.getId(), contract.getId(), number, issueDate, uah.getId(), warehouse.getId(),
                String.join(",", lines));
        long id = created(asUser(post(PURCHASES).contentType(MediaType.APPLICATION_JSON).content(body)));
        asUser(post(PURCHASES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private long sale(LocalDate issueDate, String... lines) throws Exception {
        String body = """
                {"customerId":%d,"contractId":%d,"issueDate":"%s","currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(customer.getId(), customerContract.getId(), issueDate, uah.getId(), warehouse.getId(),
                String.join(",", lines));
        long id = created(asUser(post(SALES).contentType(MediaType.APPLICATION_JSON).content(body)));
        asUser(post(SALES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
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
        user.setId(UserRole.USER.ordinal() + 960_000L);
        user.setEmail("user@stock-report.test");
        user.setRole(UserRole.USER);
        user.setOrganization(organization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
