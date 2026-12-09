package com.tarasantoniuk.finance.inventory;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLot;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryMovement;
import com.tarasantoniuk.finance.inventory.stock.enums.MovementDirection;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryMovementRepository;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Purchase invoices with goods lines bring lots into a warehouse; the stock reports read them back.
 * Full stack against PostgreSQL.
 */
@AutoConfigureMockMvc
@DisplayName("Goods received by purchase invoices")
class PurchaseReceiptStockIntegrationTest extends BaseIntegrationTest {

    private static final String INVOICES = "/api/purchase-invoices";
    private static final String BALANCES = "/api/inventory/reports/balances";
    private static final String TURNOVERS = "/api/inventory/reports/turnovers";
    private static final LocalDate FIRST_DAY = LocalDate.of(2026, 3, 2);
    private static final LocalDate SECOND_DAY = LocalDate.of(2026, 3, 10);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;
    @Autowired private InventoryLotRepository lotRepository;
    @Autowired private InventoryMovementRepository movementRepository;

    private Organization organization;
    private Organization otherOrganization;
    private Counterparty supplier;
    private Contract contract;
    private Currency uah;
    private Currency usd;
    private Warehouse mainWarehouse;
    private Warehouse shopWarehouse;
    private Item laptop;
    private Item mouse;
    private Item delivery;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        uah = factoryCore.createUAH();
        usd = factoryCore.createUSD();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        otherOrganization = factoryCore.createOrganization("Other LLC", "UA200", country);
        supplier = factoryCore.createSupplierCounterparty();
        contract = factoryCore.createSupplierContract(organization, supplier);
        factoryInventory.createAccountingPolicy(organization, FIRST_DAY.getYear(), uah);
        mainWarehouse = factoryInventory.createWarehouse(organization, "MAIN");
        shopWarehouse = factoryInventory.createWarehouse(organization, "SHOP");
        laptop = factoryInventory.createGoods("LAPTOP");
        mouse = factoryInventory.createGoods("MOUSE");
        delivery = factoryInventory.createService("DELIVERY");
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Nested
    @DisplayName("Drafts with goods")
    class Drafts {

        @Test
        void create_WithGoodsAndNoWarehouse_ShouldReturn400() throws Exception {
            asUser(post(INVOICES).contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson("INV-1", FIRST_DAY, uah, null, line(laptop, "1", "1000.00"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("warehouse is required")));
        }

        @Test
        void create_WithServicesOnlyAndNoWarehouse_ShouldSucceed() throws Exception {
            asUser(post(INVOICES).contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson("INV-1", FIRST_DAY, uah, null, line(delivery, "1", "50.00"))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.warehouseId").doesNotExist());
        }

        @Test
        void create_WithWarehouseOfOtherOrganization_ShouldReturn400() throws Exception {
            Warehouse foreign = factoryInventory.createWarehouse(otherOrganization, "FOREIGN");

            asUser(post(INVOICES).contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson("INV-1", FIRST_DAY, uah, foreign, line(laptop, "1", "1000.00"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another organization")));
        }

        @Test
        void create_WithGoodsInOtherUnit_ShouldReturn400() throws Exception {
            String goodsInBoxes = "{\"itemId\":%d,\"quantity\":1,\"unitCode\":\"XBX\",\"unitPriceNet\":10}"
                    .formatted(mouse.getId());

            asUser(post(INVOICES).contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson("INV-1", FIRST_DAY, uah, mainWarehouse, goodsInBoxes)))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("unit conversion")));
        }

        @Test
        void create_WithWarehouse_ShouldReturnIt() throws Exception {
            asUser(post(INVOICES).contentType(MediaType.APPLICATION_JSON)
                    .content(invoiceJson("INV-1", FIRST_DAY, uah, mainWarehouse, line(laptop, "1", "1000.00"))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.warehouseId").value(mainWarehouse.getId()))
                    .andExpect(jsonPath("$.warehouseName").value("MAIN warehouse"));
        }
    }

    @Nested
    @DisplayName("Posting and unposting")
    class Posting {

        @Test
        void post_ShouldReceiveOneLotPerItemAtNetCost() throws Exception {
            long id = createDraft("INV-1", FIRST_DAY, mainWarehouse,
                    line(laptop, "2", "1000.00"), line(laptop, "1", "1100.00"),
                    line(mouse, "5", "20.00"), line(delivery, "1", "50.00"));

            asUser(post(INVOICES + "/" + id + "/post")).andExpect(status().isOk());

            asUser(get(BALANCES).param("date", FIRST_DAY.toString()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[0].warehouse.code").value("MAIN"))
                    .andExpect(jsonPath("$.lines[0].item.code").value("LAPTOP"))
                    .andExpect(jsonPath("$.lines[0].lot.label").value("Purchase invoice INV-1, " + supplier.getName()))
                    .andExpect(jsonPath("$.lines[0].quantity").value(3.0))
                    .andExpect(jsonPath("$.lines[0].cost").value(3100.0))
                    .andExpect(jsonPath("$.lines[1].item.code").value("MOUSE"))
                    .andExpect(jsonPath("$.lines[1].cost").value(100.0))
                    .andExpect(jsonPath("$.totalCost").value(3200.0));
        }

        @Test
        void post_WithoutAccountingPolicyForTheYear_ShouldReturn422AndStayDraft() throws Exception {
            long id = createDraft("INV-1", FIRST_DAY.plusYears(1), mainWarehouse, line(laptop, "1", "1000.00"));

            asUser(post(INVOICES + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.message").value(containsString("no accounting policy")));
            asUser(get(INVOICES + "/" + id)).andExpect(jsonPath("$.status").value("DRAFT"));
            asUser(get("/api/settlements/payables")).andExpect(jsonPath("$.length()").value(0));
        }

        @Test
        void post_InForeignCurrency_ShouldReturn422() throws Exception {
            long id = createDraft("INV-1", FIRST_DAY, usd, mainWarehouse, line(laptop, "1", "1000.00"));

            asUser(post(INVOICES + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.message").value(containsString("valued in UAH")));
        }

        @Test
        void post_ServicesOnly_ShouldNotNeedAccountingPolicy() throws Exception {
            long id = createDraft("INV-1", FIRST_DAY.plusYears(1), null, line(delivery, "1", "50.00"));

            asUser(post(INVOICES + "/" + id + "/post")).andExpect(status().isOk());
            asUser(get(BALANCES)).andExpect(jsonPath("$.lines.length()").value(0));
        }

        @Test
        void unpost_ShouldReverseTheReceipt_AndRepostShouldReuseTheLot() throws Exception {
            long id = postedInvoice("INV-1", FIRST_DAY, mainWarehouse, line(laptop, "2", "1000.00"));
            Long lotId = lot(id, laptop).getId();

            asUser(post(INVOICES + "/" + id + "/unpost")).andExpect(status().isOk());
            asUser(get(BALANCES).param("date", FIRST_DAY.toString())).andExpect(jsonPath("$.lines.length()").value(0));
            asUser(get(TURNOVERS).param("from", FIRST_DAY.toString()).param("to", FIRST_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(0));

            asUser(post(INVOICES + "/" + id + "/post")).andExpect(status().isOk());
            asUser(get(BALANCES).param("date", FIRST_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].lot.id").value(lotId))
                    .andExpect(jsonPath("$.lines[0].quantity").value(2.0));
        }

        @Test
        void unpost_WhenGoodsOfTheLotWereTaken_ShouldReturn409() throws Exception {
            long id = postedInvoice("INV-1", FIRST_DAY, mainWarehouse, line(laptop, "2", "1000.00"));
            recordIssueFromOtherDocument(lot(id, laptop));

            asUser(post(INVOICES + "/" + id + "/unpost"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("already taken by other documents")));
            asUser(get(INVOICES + "/" + id)).andExpect(jsonPath("$.status").value("POSTED"));
        }

        @Test
        void deleteWarehouse_WithStock_ShouldReturn409() throws Exception {
            postedInvoice("INV-1", FIRST_DAY, mainWarehouse, line(laptop, "1", "1000.00"));

            perform(delete("/api/warehouses/" + mainWarehouse.getId()), UserRole.ADMIN, null)
                    .andExpect(status().isConflict());
        }
    }

    @Nested
    @DisplayName("Stock reports")
    class Reports {

        @BeforeEach
        void receiveGoods() throws Exception {
            postedInvoice("INV-1", FIRST_DAY, mainWarehouse, line(laptop, "2", "1000.00"), line(mouse, "10", "20.00"));
            postedInvoice("INV-2", SECOND_DAY, mainWarehouse, line(laptop, "1", "1200.00"));
            postedInvoice("INV-3", SECOND_DAY, shopWarehouse, line(mouse, "4", "25.00"));
        }

        @Test
        void balances_BeforeTheSecondDelivery_ShouldShowTheFirstOnly() throws Exception {
            asUser(get(BALANCES).param("date", SECOND_DAY.minusDays(1).toString()))
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.totalCost").value(2200.0));
        }

        @Test
        void balances_ByLot_ShouldListLotsOldestFirst() throws Exception {
            asUser(get(BALANCES).param("date", SECOND_DAY.toString()).param("itemId", laptop.getId().toString()))
                    .andExpect(jsonPath("$.groupBy.length()").value(3))
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[0].lot.label").value(containsString("INV-1")))
                    .andExpect(jsonPath("$.lines[1].lot.label").value(containsString("INV-2")))
                    .andExpect(jsonPath("$.lines[1].cost").value(1200.0));
        }

        @Test
        void balances_ByItem_ShouldSumWarehousesAndLots() throws Exception {
            asUser(get(BALANCES).param("date", SECOND_DAY.toString()).param("groupBy", "ITEM"))
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[0].warehouse").doesNotExist())
                    .andExpect(jsonPath("$.lines[0].lot").doesNotExist())
                    .andExpect(jsonPath("$.lines[0].item.code").value("LAPTOP"))
                    .andExpect(jsonPath("$.lines[0].quantity").value(3.0))
                    .andExpect(jsonPath("$.lines[0].cost").value(3200.0))
                    .andExpect(jsonPath("$.lines[1].quantity").value(14.0))
                    .andExpect(jsonPath("$.lines[1].cost").value(300.0))
                    .andExpect(jsonPath("$.totalCost").value(3500.0));
        }

        @Test
        void balances_ByWarehouse_ForOneWarehouse() throws Exception {
            asUser(get(BALANCES).param("date", SECOND_DAY.toString()).param("groupBy", "WAREHOUSE")
                    .param("warehouseId", shopWarehouse.getId().toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].warehouse.code").value("SHOP"))
                    .andExpect(jsonPath("$.lines[0].item").doesNotExist())
                    .andExpect(jsonPath("$.lines[0].cost").value(100.0));
        }

        @Test
        void balances_ByLotOnly_ShouldKeepTheItem() throws Exception {
            asUser(get(BALANCES).param("date", SECOND_DAY.toString()).param("groupBy", "LOT"))
                    .andExpect(jsonPath("$.groupBy.length()").value(2))
                    .andExpect(jsonPath("$.lines.length()").value(4))
                    .andExpect(jsonPath("$.lines[0].item.code").exists());
        }

        @Test
        void turnovers_ShouldSplitOpeningReceiptsAndClosing() throws Exception {
            asUser(get(TURNOVERS).param("from", FIRST_DAY.plusDays(1).toString()).param("to", SECOND_DAY.toString())
                    .param("groupBy", "ITEM"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[0].item.code").value("LAPTOP"))
                    .andExpect(jsonPath("$.lines[0].openingQuantity").value(2.0))
                    .andExpect(jsonPath("$.lines[0].openingCost").value(2000.0))
                    .andExpect(jsonPath("$.lines[0].receiptQuantity").value(1.0))
                    .andExpect(jsonPath("$.lines[0].receiptCost").value(1200.0))
                    .andExpect(jsonPath("$.lines[0].issueQuantity").value(0))
                    .andExpect(jsonPath("$.lines[0].closingQuantity").value(3.0))
                    .andExpect(jsonPath("$.lines[0].closingCost").value(3200.0))
                    .andExpect(jsonPath("$.openingCost").value(2200.0))
                    .andExpect(jsonPath("$.receiptCost").value(1300.0))
                    .andExpect(jsonPath("$.closingCost").value(3500.0));
        }

        @Test
        void turnovers_WithStartAfterEnd_ShouldReturn400() throws Exception {
            asUser(get(TURNOVERS).param("from", SECOND_DAY.toString()).param("to", FIRST_DAY.toString()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void reports_ShouldBeScopedToTheCallersOrganization() throws Exception {
            perform(get(BALANCES).param("date", SECOND_DAY.toString()), UserRole.USER, otherOrganization)
                    .andExpect(jsonPath("$.lines.length()").value(0));
            perform(get(BALANCES).param("organizationId", organization.getId().toString()),
                    UserRole.USER, otherOrganization)
                    .andExpect(status().isForbidden());
        }

        @Test
        void reports_AsAdmin_ShouldNeedAnOrganization() throws Exception {
            perform(get(BALANCES), UserRole.ADMIN, null).andExpect(status().isForbidden());
            perform(get(BALANCES).param("date", SECOND_DAY.toString())
                    .param("organizationId", organization.getId().toString()), UserRole.ADMIN, null)
                    .andExpect(jsonPath("$.lines.length()").value(4));
        }
    }

    private InventoryLot lot(long invoiceId, Item item) {
        return lotRepository.findByDocumentTypeAndDocumentIdAndItemId(PurchaseInvoice.DOCUMENT_TYPE, invoiceId,
                item.getId()).orElseThrow();
    }

    /**
     * Stands in for a sales invoice until sales issue goods.
     */
    private void recordIssueFromOtherDocument(InventoryLot lot) {
        InventoryMovement issue = new InventoryMovement();
        issue.setOrganization(organization);
        issue.setWarehouse(mainWarehouse);
        issue.setItem(lot.getItem());
        issue.setLot(lot);
        issue.setMovementDateTime(SECOND_DAY.atStartOfDay());
        issue.setDirection(MovementDirection.ISSUE);
        issue.setQuantity(BigDecimal.ONE.negate());
        issue.setCost(new BigDecimal("-1000.00"));
        issue.setSourceDocumentType("SalesInvoice");
        issue.setSourceDocumentId(1L);
        issue.setDocumentLabel("Sales invoice SI-2026-00001");
        movementRepository.save(issue);
        assertThat(movementRepository.sumQuantityMovedByOtherDocuments(PurchaseInvoice.DOCUMENT_TYPE,
                lot.getDocumentId())).isEqualByComparingTo("-1");
    }

    private long postedInvoice(String number, LocalDate issueDate, Warehouse warehouse, String... lines)
            throws Exception {
        long id = createDraft(number, issueDate, warehouse, lines);
        asUser(post(INVOICES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private long createDraft(String number, LocalDate issueDate, Warehouse warehouse, String... lines)
            throws Exception {
        return createDraft(number, issueDate, uah, warehouse, lines);
    }

    private long createDraft(String number, LocalDate issueDate, Currency currency, Warehouse warehouse,
                             String... lines) throws Exception {
        String response = asUser(post(INVOICES).contentType(MediaType.APPLICATION_JSON)
                .content(invoiceJson(number, issueDate, currency, warehouse, lines)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(response.replaceFirst("^\\{\"id\":(\\d+).*", "$1").replaceAll("(?s)[^0-9].*", ""));
    }

    private String invoiceJson(String number, LocalDate issueDate, Currency currency, Warehouse warehouse,
                               String... lines) {
        String warehouseId = warehouse != null ? warehouse.getId().toString() : "null";
        return """
                {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"%s","issueDate":"%s",
                 "currencyId":%d,"warehouseId":%s,"lines":[%s]}
                """.formatted(supplier.getId(), contract.getId(), number, issueDate, currency.getId(), warehouseId,
                String.join(",", List.of(lines)));
    }

    private static String line(Item item, String quantity, String price) {
        return "{\"itemId\":%d,\"quantity\":%s,\"unitPriceNet\":%s}".formatted(item.getId(), quantity, price);
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request, UserRole.USER, organization);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, UserRole role, Organization userOrganization)
            throws Exception {
        User user = new User();
        user.setId(role.ordinal() + 940_000L);
        user.setEmail(role.name().toLowerCase() + "@stock.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
