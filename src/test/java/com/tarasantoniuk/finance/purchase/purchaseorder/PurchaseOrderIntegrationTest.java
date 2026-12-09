package com.tarasantoniuk.finance.purchase.purchaseorder;

import com.jayway.jsonpath.JsonPath;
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
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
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

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Orders to suppliers: confirmation fixes prices and dates, invoices that refer to order lines receive
 * them, and the rest is expected in warehouses. Full stack against PostgreSQL.
 */
@AutoConfigureMockMvc
@DisplayName("Purchase orders")
class PurchaseOrderIntegrationTest extends BaseIntegrationTest {

    private static final String ORDERS = "/api/purchase-orders";
    private static final String INCOMING = ORDERS + "/incoming";
    private static final String PURCHASES = "/api/purchase-invoices";
    private static final LocalDate ORDER_DAY = LocalDate.of(2026, 12, 1);
    private static final LocalDate DELIVERY_DAY = LocalDate.of(2026, 12, 20);
    private static final LocalDate LATE_DELIVERY_DAY = LocalDate.of(2026, 12, 28);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;
    @Autowired private WarehouseRepository warehouseRepository;

    private Organization organization;
    private Organization otherOrganization;
    private Counterparty supplier;
    private Counterparty otherSupplier;
    private Contract supplierContract;
    private Contract otherSupplierContract;
    private Currency uah;
    private Warehouse main;
    private Warehouse north;
    private Warehouse foreign;
    private Item laptop;
    private Item cable;
    private Item installation;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        uah = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        otherOrganization = factoryCore.createOrganization("Other LLC", "UA200", country);
        supplier = factoryCore.createSupplierCounterparty();
        otherSupplier = factoryCore.createCounterparty("Other Supplier", "SUP-2", CounterpartyType.SUPPLIER);
        supplierContract = factoryCore.createSupplierContract(organization, supplier);
        otherSupplierContract = factoryCore.createSupplierContract(organization, otherSupplier);
        factoryInventory.createAccountingPolicy(organization, ORDER_DAY.getYear(), uah);
        main = factoryInventory.createWarehouse(organization, "MAIN");
        north = factoryInventory.createWarehouse(organization, "NORTH");
        foreign = factoryInventory.createWarehouse(otherOrganization, "FOREIGN");
        laptop = factoryInventory.createGoods("LAPTOP");
        cable = factoryInventory.createGoods("CABLE");
        installation = factoryInventory.createService("INSTALL");
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Nested
    @DisplayName("Drafts")
    class Drafts {

        @Test
        void create_ShouldTakeTheHeaderDateAndWarehouse_UnlessALineNamesItsOwn() throws Exception {
            long id = created(asUser(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(orderJson(main,
                    line(laptop, "5", "1000.00"),
                    lineAt(cable, "10", "5.00", LATE_DELIVERY_DAY, north),
                    line(installation, "1", "300.00")))));

            asUser(get(ORDERS + "/" + id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.supplierName").value(supplier.getName()))
                    .andExpect(jsonPath("$.warehouseCode").value("MAIN"))
                    .andExpect(jsonPath("$.totalNet").value(5350.0))
                    .andExpect(jsonPath("$.lines[0].deliveryDate").doesNotExist())
                    .andExpect(jsonPath("$.lines[0].expectedOn").value(DELIVERY_DAY.toString()))
                    .andExpect(jsonPath("$.lines[0].expectedWarehouseCode").value("MAIN"))
                    .andExpect(jsonPath("$.lines[1].deliveryDate").value(LATE_DELIVERY_DAY.toString()))
                    .andExpect(jsonPath("$.lines[1].expectedWarehouseCode").value("NORTH"))
                    .andExpect(jsonPath("$.lines[1].remainingQuantity").value(10.0))
                    .andExpect(jsonPath("$.lines[2].goods").value(false));
        }

        @Test
        void update_ShouldReplaceTheLines_AndDeleteShouldRemoveTheDraft() throws Exception {
            long id = draft(main, line(laptop, "5", "1000.00"));

            asUser(put(ORDERS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                    .content(orderJson(null, lineAt(cable, "3", "5.00", null, north))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.warehouseId").doesNotExist())
                    .andExpect(jsonPath("$.lines", hasSize(1)))
                    .andExpect(jsonPath("$.lines[0].itemCode").value("CABLE"));
            perform(delete(ORDERS + "/" + id), UserRole.ADMIN, organization).andExpect(status().isNoContent());
            asUser(get(ORDERS + "/" + id)).andExpect(status().isNotFound());
        }

        @Test
        void create_WithADeliveryBeforeTheOrder_ShouldReturn400() throws Exception {
            String body = orderJson(main, line(laptop, "1", "1.00")).replace(DELIVERY_DAY.toString(), "2026-11-30");
            asUser(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("before the order date")));
        }

        @Test
        void create_WithALineDeliveryBeforeTheOrder_ShouldReturn400() throws Exception {
            asUser(post(ORDERS).contentType(MediaType.APPLICATION_JSON)
                    .content(orderJson(main, lineAt(laptop, "1", "1.00", LocalDate.of(2026, 11, 1), null))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("Line 1")));
        }

        @Test
        void create_WithAnotherOrganizationsWarehouse_ShouldReturn400() throws Exception {
            asUser(post(ORDERS).contentType(MediaType.APPLICATION_JSON)
                    .content(orderJson(main, lineAt(laptop, "1", "1.00", null, foreign))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another organization")));
        }

        @Test
        void create_WithAnUnknownCurrency_ShouldReturn404() throws Exception {
            String body = orderJson(main, line(laptop, "1", "1.00"))
                    .replace("\"currencyId\":" + uah.getId(), "\"currencyId\":999999");
            asUser(post(ORDERS).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isNotFound());
        }

        @Test
        void search_ShouldFilterBySupplierAndStatus_AndScopeByOrganization() throws Exception {
            long confirmed = confirmed(main, line(laptop, "1", "1.00"));
            draft(main, line(cable, "1", "1.00"));

            asUser(get(ORDERS).param("supplierId", supplier.getId().toString()).param("status", "CONFIRMED"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.content", hasSize(1)))
                    .andExpect(jsonPath("$.content[0].id").value(confirmed))
                    .andExpect(jsonPath("$.content[0].warehouseName").value(main.getName()));
            perform(get(ORDERS), UserRole.USER, otherOrganization)
                    .andExpect(jsonPath("$.content", hasSize(0)));
            perform(get(ORDERS + "/" + confirmed), UserRole.USER, otherOrganization)
                    .andExpect(status().isForbidden());
            perform(get(ORDERS), UserRole.ADMIN, organization)
                    .andExpect(jsonPath("$.content", hasSize(2)));
        }

        @Test
        void unknownOrder_ShouldReturn404() throws Exception {
            asUser(post(ORDERS + "/999999/confirm")).andExpect(status().isNotFound());
        }
    }

    @Nested
    @DisplayName("Confirmation")
    class Confirmation {

        @Test
        void confirm_ShouldFixTheOrder_AndRefuseChanges() throws Exception {
            long id = draft(main, line(laptop, "5", "1000.00"));

            asUser(post(ORDERS + "/" + id + "/confirm"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.confirmedAt").exists());
            asUser(put(ORDERS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                    .content(orderJson(main, line(laptop, "5", "900.00"))))
                    .andExpect(status().isConflict());
            perform(delete(ORDERS + "/" + id), UserRole.ADMIN, organization).andExpect(status().isConflict());
            asUser(post(ORDERS + "/" + id + "/confirm")).andExpect(status().isConflict());
        }

        @Test
        void confirm_WithGoodsAndNoWarehouse_ShouldReturn400() throws Exception {
            long id = draft(null, line(laptop, "5", "1000.00"));

            asUser(post(ORDERS + "/" + id + "/confirm"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("warehouse is required")));
        }

        @Test
        void confirm_OfServicesOnly_ShouldNeedNoWarehouse() throws Exception {
            long id = draft(null, line(installation, "1", "300.00"));

            asUser(post(ORDERS + "/" + id + "/confirm")).andExpect(status().isOk());
            asUser(get(ORDERS))
                    .andExpect(jsonPath("$.content[0].warehouseName").doesNotExist());
            asUser(get(INCOMING)).andExpect(jsonPath("$", hasSize(0)));
        }

        @Test
        void confirm_AfterTheWarehouseWasDeactivated_ShouldReturn400() throws Exception {
            long id = draft(main, line(laptop, "5", "1000.00"));
            main.setIsActive(false);
            warehouseRepository.save(main);

            asUser(post(ORDERS + "/" + id + "/confirm"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("inactive")));
        }

        @Test
        void unconfirm_ShouldReturnToDraft_UntilAnInvoiceRefersToTheOrder() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));

            asUser(post(ORDERS + "/" + id + "/unconfirm"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.confirmedAt").doesNotExist());
            asUser(post(ORDERS + "/" + id + "/confirm")).andExpect(status().isOk());
            invoice("INV-1", main, delivery(id, 0, laptop, "2", "1000.00"));

            asUser(post(ORDERS + "/" + id + "/unconfirm"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("refer to")));
        }

        @Test
        void close_ShouldStopExpecting_AndReopenShouldExpectAgain() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));

            asUser(post(ORDERS + "/" + id + "/close"))
                    .andExpect(jsonPath("$.status").value("CLOSED"));
            asUser(get(INCOMING)).andExpect(jsonPath("$", hasSize(0)));
            asUser(post(ORDERS + "/" + id + "/close")).andExpect(status().isConflict());

            asUser(post(ORDERS + "/" + id + "/reopen"))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"));
            asUser(get(INCOMING)).andExpect(jsonPath("$", hasSize(1)));
            asUser(post(ORDERS + "/" + id + "/reopen")).andExpect(status().isConflict());
        }

        @Test
        void posting_IntoAClosedOrder_ShouldReturn409() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));
            long invoiceId = invoice("INV-1", main, delivery(id, 0, laptop, "5", "1000.00"));
            asUser(post(ORDERS + "/" + id + "/close")).andExpect(status().isOk());

            asUser(post(PURCHASES + "/" + invoiceId + "/post"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("is CLOSED")));
        }
    }

    @Nested
    @DisplayName("Receiving by purchase invoices")
    class Receiving {

        @Test
        void postedInvoice_ShouldReceiveItsLines_AndTheRestStaysExpected() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"), line(cable, "10", "5.00"));

            long invoiceId = posted("INV-1", main, delivery(id, 0, laptop, "2", "1000.00"));

            asUser(get(PURCHASES + "/" + invoiceId))
                    .andExpect(jsonPath("$.lines[0].purchaseOrderId").value(id));
            asUser(get(ORDERS + "/" + id))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.lines[0].receivedQuantity").value(2.0))
                    .andExpect(jsonPath("$.lines[0].remainingQuantity").value(3.0));
            asUser(get(INCOMING).param("itemId", laptop.getId().toString()))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].remainingQuantity").value(3.0))
                    .andExpect(jsonPath("$[0].receivedQuantity").value(2.0));
        }

        @Test
        void receivingEverything_ShouldMarkTheOrderReceived_AndUnpostingShouldExpectItAgain() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"), line(installation, "1", "300.00"));

            long invoiceId = posted("INV-1", main,
                    delivery(id, 0, laptop, "5", "1000.00"), delivery(id, 1, installation, "1", "300.00"));

            asUser(get(ORDERS + "/" + id)).andExpect(jsonPath("$.status").value("RECEIVED"));
            asUser(get(INCOMING)).andExpect(jsonPath("$", hasSize(0)));
            asUser(post(ORDERS + "/" + id + "/close")).andExpect(status().isConflict());

            asUser(post(PURCHASES + "/" + invoiceId + "/unpost")).andExpect(status().isOk());

            asUser(get(ORDERS + "/" + id))
                    .andExpect(jsonPath("$.status").value("CONFIRMED"))
                    .andExpect(jsonPath("$.lines[0].receivedQuantity").value(0.0));
            asUser(get(INCOMING)).andExpect(jsonPath("$[0].remainingQuantity").value(5.0));
        }

        @Test
        void unposting_OfAClosedOrder_ShouldKeepItClosed() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));
            long invoiceId = posted("INV-1", main, delivery(id, 0, laptop, "2", "1000.00"));
            asUser(post(ORDERS + "/" + id + "/close")).andExpect(status().isOk());

            asUser(post(PURCHASES + "/" + invoiceId + "/unpost")).andExpect(status().isOk());

            asUser(get(ORDERS + "/" + id)).andExpect(jsonPath("$.status").value("CLOSED"));
        }

        @Test
        void receivingMoreThanOrdered_ShouldReturn422() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));
            posted("INV-1", main, delivery(id, 0, laptop, "4", "1000.00"));
            long second = invoice("INV-2", main, delivery(id, 0, laptop, "2", "1000.00"));

            asUser(post(PURCHASES + "/" + second + "/post"))
                    .andExpect(status().isUnprocessableContent())
                    .andExpect(jsonPath("$.message").value(containsString("ordered 5, already received 4")));
        }

        @Test
        void twoInvoiceLines_OfOneOrderLine_ShouldCountTogether() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));
            long invoiceId = invoice("INV-1", main,
                    delivery(id, 0, laptop, "3", "1000.00"), delivery(id, 0, laptop, "3", "1000.00"));

            asUser(post(PURCHASES + "/" + invoiceId + "/post")).andExpect(status().isUnprocessableContent());
        }

        @Test
        void invoiceLine_OfAnotherItem_ShouldReturn400() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));

            invoiceRequest("INV-1", main, supplier, supplierContract, delivery(id, 0, cable, "1", "5.00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("orders LAPTOP")));
        }

        @Test
        void invoice_OfAnotherSupplier_ShouldReturn400() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));

            invoiceRequest("INV-1", main, otherSupplier, otherSupplierContract,
                    delivery(id, 0, laptop, "1", "1000.00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another supplier or contract")));
        }

        @Test
        void invoice_UnderAnotherContractOfTheSameSupplier_ShouldReturn400() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));
            Contract secondContract = factoryCore.createSupplierContract(organization, supplier);

            invoiceRequest("INV-1", main, supplier, secondContract, delivery(id, 0, laptop, "1", "1000.00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another supplier or contract")));
        }

        @Test
        void invoice_OfADraftOrder_ShouldReturn400() throws Exception {
            long id = draft(main, line(laptop, "5", "1000.00"));

            invoiceRequest("INV-1", main, supplier, supplierContract, delivery(id, 0, laptop, "1", "1000.00"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("only confirmed orders")));
        }

        @Test
        void invoice_OfAnUnknownOrderLine_ShouldReturn404() throws Exception {
            String body = invoiceJson("INV-1", main, supplier, supplierContract,
                    "{\"itemId\":%d,\"quantity\":1,\"unitPriceNet\":1,\"purchaseOrderLineId\":999999}"
                            .formatted(laptop.getId()));
            asUser(post(PURCHASES).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isNotFound());
        }

        @Test
        void invoice_InAnotherOrganization_ShouldReturn400() throws Exception {
            long id = confirmed(main, line(laptop, "5", "1000.00"));
            Contract foreignContract = factoryCore.createSupplierContract(otherOrganization, supplier);
            String body = invoiceJson("INV-1", foreign, supplier, foreignContract,
                    delivery(id, 0, laptop, "1", "1000.00"));

            perform(post(PURCHASES).contentType(MediaType.APPLICATION_JSON).content(body), UserRole.USER,
                    otherOrganization)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another organization")));
        }
    }

    @Nested
    @DisplayName("Incoming goods")
    class Incoming {

        @Test
        void incoming_ShouldListConfirmedGoodsByWarehouse_SoonestFirst() throws Exception {
            long first = confirmed(main, lineAt(laptop, "2", "1100.00", LATE_DELIVERY_DAY, null),
                    lineAt(cable, "10", "5.00", null, north), line(installation, "1", "300.00"));
            long second = confirmed(main, line(laptop, "3", "1000.00"));
            draft(main, line(laptop, "100", "1.00"));

            asUser(get(INCOMING))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$", hasSize(3)))
                    .andExpect(jsonPath("$[0].orderId").value(first))
                    .andExpect(jsonPath("$[0].itemCode").value("CABLE"))
                    .andExpect(jsonPath("$[1].orderId").value(second))
                    .andExpect(jsonPath("$[2].deliveryDate").value(LATE_DELIVERY_DAY.toString()))
                    .andExpect(jsonPath("$[0].supplierName").value(supplier.getName()))
                    .andExpect(jsonPath("$[0].currencyCode").value("UAH"));
            asUser(get(INCOMING).param("warehouseId", main.getId().toString()))
                    .andExpect(jsonPath("$", hasSize(2)))
                    .andExpect(jsonPath("$[0].deliveryDate").value(DELIVERY_DAY.toString()))
                    .andExpect(jsonPath("$[1].deliveryDate").value(LATE_DELIVERY_DAY.toString()))
                    .andExpect(jsonPath("$[1].unitPriceNet").value(1100.0));
            asUser(get(INCOMING).param("warehouseId", north.getId().toString()))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].itemCode").value("CABLE"))
                    .andExpect(jsonPath("$[0].warehouseCode").value("NORTH"));
        }

        @Test
        void incoming_ShouldLeaveOutLinesReceivedInFull() throws Exception {
            long id = confirmed(main, line(laptop, "2", "1000.00"), line(cable, "10", "5.00"));
            posted("INV-1", main, delivery(id, 0, laptop, "2", "1000.00"));

            asUser(get(INCOMING))
                    .andExpect(jsonPath("$", hasSize(1)))
                    .andExpect(jsonPath("$[0].itemCode").value("CABLE"));
            asUser(get(ORDERS + "/" + id)).andExpect(jsonPath("$.status").value("CONFIRMED"));
        }

        @Test
        void incoming_ShouldBeScopedByOrganization() throws Exception {
            confirmed(main, line(laptop, "2", "1000.00"));

            perform(get(INCOMING), UserRole.USER, otherOrganization).andExpect(jsonPath("$", hasSize(0)));
            perform(get(INCOMING).param("organizationId", organization.getId().toString()), UserRole.USER,
                    otherOrganization).andExpect(status().isForbidden());
            perform(get(INCOMING), UserRole.ADMIN, otherOrganization).andExpect(jsonPath("$", hasSize(1)));
            perform(get(INCOMING).param("organizationId", otherOrganization.getId().toString()), UserRole.ADMIN,
                    organization).andExpect(jsonPath("$", hasSize(0)));
        }
    }

    private long draft(Warehouse warehouse, String... lines) throws Exception {
        return created(asUser(post(ORDERS).contentType(MediaType.APPLICATION_JSON)
                .content(orderJson(warehouse, lines))));
    }

    private long confirmed(Warehouse warehouse, String... lines) throws Exception {
        long id = draft(warehouse, lines);
        asUser(post(ORDERS + "/" + id + "/confirm")).andExpect(status().isOk());
        return id;
    }

    private String orderJson(Warehouse warehouse, String... lines) {
        return """
                {"supplierId":%d,"contractId":%d,"currencyId":%d,"orderDate":"%s","deliveryDate":"%s",
                 "warehouseId":%s,"note":"Q4 stock","lines":[%s]}
                """.formatted(supplier.getId(), supplierContract.getId(), uah.getId(), ORDER_DAY, DELIVERY_DAY,
                warehouse != null ? warehouse.getId() : "null", String.join(",", lines));
    }

    private static String line(Item item, String quantity, String price) {
        return lineAt(item, quantity, price, null, null);
    }

    private static String lineAt(Item item, String quantity, String price, LocalDate deliveryDate,
                                 Warehouse warehouse) {
        return "{\"itemId\":%d,\"quantity\":%s,\"unitPriceNet\":%s,\"deliveryDate\":%s,\"warehouseId\":%s}".formatted(
                item.getId(), quantity, price,
                deliveryDate != null ? "\"" + deliveryDate + "\"" : "null",
                warehouse != null ? warehouse.getId() : "null");
    }

    /** An invoice line delivering line {@code index} of order {@code orderId}. */
    private String delivery(long orderId, int index, Item item, String quantity, String price) throws Exception {
        String order = asUser(get(ORDERS + "/" + orderId)).andReturn().getResponse().getContentAsString();
        long orderLineId = ((Number) JsonPath.read(order, "$.lines[" + index + "].id")).longValue();
        return "{\"itemId\":%d,\"quantity\":%s,\"unitPriceNet\":%s,\"purchaseOrderLineId\":%d}".formatted(
                item.getId(), quantity, price, orderLineId);
    }

    private long invoice(String number, Warehouse warehouse, String... lines) throws Exception {
        return created(invoiceRequest(number, warehouse, supplier, supplierContract, lines));
    }

    private long posted(String number, Warehouse warehouse, String... lines) throws Exception {
        long id = invoice(number, warehouse, lines);
        asUser(post(PURCHASES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private ResultActions invoiceRequest(String number, Warehouse warehouse, Counterparty invoiceSupplier,
                                         Contract contract, String... lines) throws Exception {
        return asUser(post(PURCHASES).contentType(MediaType.APPLICATION_JSON)
                .content(invoiceJson(number, warehouse, invoiceSupplier, contract, lines)));
    }

    private String invoiceJson(String number, Warehouse warehouse, Counterparty invoiceSupplier, Contract contract,
                               String... lines) {
        return """
                {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"%s","issueDate":"%s",
                 "currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(invoiceSupplier.getId(), contract.getId(), number, DELIVERY_DAY, uah.getId(),
                warehouse.getId(), String.join(",", lines));
    }

    private static long created(ResultActions result) throws Exception {
        String response = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
    }

    private ResultActions asUser(MockHttpServletRequestBuilder request) throws Exception {
        return perform(request, UserRole.USER, organization);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, UserRole role, Organization userOrganization)
            throws Exception {
        User user = new User();
        user.setId(role.ordinal() + 980_000L + userOrganization.getId());
        user.setEmail(role.name().toLowerCase() + userOrganization.getId() + "@orders.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
