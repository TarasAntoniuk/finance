package com.tarasantoniuk.finance.inventory;

import com.jayway.jsonpath.JsonPath;
import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Transfers move lots between warehouses of one organization at the cost they carry.
 * Full stack against PostgreSQL.
 */
@AutoConfigureMockMvc
@DisplayName("Stock transfers between warehouses")
class StockTransferIntegrationTest extends BaseIntegrationTest {

    private static final String PURCHASES = "/api/purchase-invoices";
    private static final String SALES = "/api/sales-invoices";
    private static final String TRANSFERS = "/api/inventory/transfers";
    private static final String STOCK = "/api/inventory/stock";
    private static final String BALANCES = "/api/inventory/reports/balances";
    private static final LocalDate FIRST_DELIVERY = LocalDate.of(2026, 5, 4);
    private static final LocalDate SECOND_DELIVERY = LocalDate.of(2026, 5, 6);
    private static final LocalDate TRANSFER_DAY = LocalDate.of(2026, 5, 10);
    private static final LocalDate SALE_DAY = LocalDate.of(2026, 5, 12);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private ItemRepository itemRepository;

    private Organization organization;
    private Organization otherOrganization;
    private Counterparty supplier;
    private Counterparty customer;
    private Contract supplierContract;
    private Contract customerContract;
    private Currency uah;
    private Warehouse main;
    private Warehouse north;
    private Warehouse foreign;
    private Item laptop;
    private Item cable;
    private Item installation;
    private long firstDelivery;
    private long secondDelivery;

    @BeforeEach
    void setUp() throws Exception {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        uah = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        otherOrganization = factoryCore.createOrganization("Other LLC", "UA200", country);
        supplier = factoryCore.createSupplierCounterparty();
        customer = factoryCore.createCustomerCounterparty();
        supplierContract = factoryCore.createSupplierContract(organization, supplier);
        customerContract = factoryCore.createCustomerContract(organization, customer);
        factoryInventory.createAccountingPolicy(organization, TRANSFER_DAY.getYear(), uah);
        main = factoryInventory.createWarehouse(organization, "MAIN");
        north = factoryInventory.createWarehouse(organization, "NORTH");
        foreign = factoryInventory.createWarehouse(otherOrganization, "FOREIGN");
        laptop = factoryInventory.createGoods("LAPTOP");
        cable = factoryInventory.createGoods("CABLE");
        installation = factoryInventory.createService("INSTALL");
        firstDelivery = purchase("INV-1", FIRST_DELIVERY, line(laptop, "5", "1000.00"), line(cable, "10", "5.00"));
        secondDelivery = purchase("INV-2", SECOND_DELIVERY, line(laptop, "5", "1200.00"));
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Nested
    @DisplayName("Posting")
    class Posting {

        @Test
        void post_WithoutLot_ShouldMoveTheOldestLotsAtTheirCost() throws Exception {
            long firstLot = lotOf(firstDelivery);
            long id = draft(transferLine(laptop, null, "7"));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("POSTED"))
                    .andExpect(jsonPath("$.lines[0].cost").value(7400.00))
                    .andExpect(jsonPath("$.totalCost").value(7400.00));

            assertThat(onHand(main, laptop)).isEqualTo(3.0);
            assertThat(onHand(north, laptop)).isEqualTo(7.0);
            asUser(get(BALANCES).param("warehouseId", north.getId().toString()).param("date", SALE_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(2))
                    .andExpect(jsonPath("$.lines[0].lot.id").value(firstLot))
                    .andExpect(jsonPath("$.lines[0].cost").value(5000.00))
                    .andExpect(jsonPath("$.lines[1].quantity").value(2.0))
                    .andExpect(jsonPath("$.lines[1].cost").value(2400.00));
        }

        @Test
        void post_WithLot_ShouldMoveThatLot() throws Exception {
            long secondLot = lotOf(secondDelivery);
            long id = draft(transferLine(laptop, secondLot, "2"));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines[0].lotId").value(secondLot))
                    .andExpect(jsonPath("$.lines[0].lotLabel").value(containsString("INV-2")))
                    .andExpect(jsonPath("$.lines[0].cost").value(2400.00));

            asUser(get(BALANCES).param("warehouseId", north.getId().toString()).param("date", SALE_DAY.toString()))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].lot.id").value(secondLot));
        }

        @Test
        void post_ShouldServeLotLinesBeforeOldestFirstLines() throws Exception {
            long firstLot = lotOf(firstDelivery);
            long id = draft(transferLine(laptop, null, "5"), transferLine(laptop, firstLot, "5"));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.lines[0].cost").value(6000.00))
                    .andExpect(jsonPath("$.lines[1].cost").value(5000.00));
        }

        @Test
        void post_OfReservedGoods_ShouldReturn422() throws Exception {
            long sale = sale(main, SALE_DAY, line(laptop, "8", "1500.00"));
            asUser(post(SALES + "/" + sale + "/reserve")).andExpect(status().isOk());
            long id = draft(transferLine(laptop, null, "3"));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("reserved")));
            assertThat(onHand(north, laptop)).isZero();
        }

        @Test
        void post_MoreThanTheLotHolds_ShouldReturn422() throws Exception {
            long id = draft(transferLine(laptop, lotOf(firstDelivery), "6"));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("only 5")));
        }

        @Test
        void post_BeforeTheLotArrived_ShouldReturn422() throws Exception {
            long id = created(asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, FIRST_DELIVERY.plusDays(1), transferLine(laptop, lotOf(secondDelivery), "1")))));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("after the transfer date")));
        }

        @Test
        void post_MoreThanTheWarehouseHeldAtTheDate_ShouldReturn422() throws Exception {
            long id = created(asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, FIRST_DELIVERY.plusDays(1), transferLine(laptop, null, "6")))));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("only 5")));
        }

        @Test
        void sale_InTheTarget_BeforeTheTransfer_ShouldNotTakeTheMovedGoods() throws Exception {
            posted(transferLine(laptop, null, "2"));
            long sale = sale(north, TRANSFER_DAY.minusDays(1), line(laptop, "1", "1500.00"));

            asUser(post(SALES + "/" + sale + "/post")).andExpect(status().isUnprocessableEntity());
        }

        @Test
        void unpostedSale_InTheTarget_ShouldKeepTheArrivalDateOfTheReturnedGoods() throws Exception {
            posted(transferLine(laptop, null, "2"));
            long sale = sale(north, SALE_DAY, line(laptop, "2", "1500.00"));
            asUser(post(SALES + "/" + sale + "/post")).andExpect(status().isOk());
            asUser(post(SALES + "/" + sale + "/unpost")).andExpect(status().isOk());
            long early = sale(north, TRANSFER_DAY.minusDays(1), line(laptop, "1", "1500.00"));

            asUser(post(SALES + "/" + early + "/post")).andExpect(status().isUnprocessableEntity());
            assertThat(onHand(north, laptop)).isEqualTo(2.0);
        }

        @Test
        void sale_InTheTarget_ShouldTakeTheMovedLotsAtTheirCost() throws Exception {
            posted(transferLine(laptop, lotOf(secondDelivery), "2"));
            long sale = sale(north, SALE_DAY, line(laptop, "1", "1500.00"));

            asUser(post(SALES + "/" + sale + "/post"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.costOfGoods").value(1200.00));
        }

        @Test
        void post_WithALotNotInTheSourceWarehouse_ShouldReturn422() throws Exception {
            posted(transferLine(laptop, lotOf(secondDelivery), "2"));
            long id = created(asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(north, main, TRANSFER_DAY, transferLine(laptop, lotOf(firstDelivery), "1")))));

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.message").value(containsString("has nothing of it")));
        }

        @Test
        void earlierSecondTransfer_ShouldKeepTheLaterArrivalDate() throws Exception {
            posted(transferLine(laptop, null, "1"));
            long earlier = created(asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY.minusDays(2), transferLine(laptop, null, "1")))));
            asUser(post(TRANSFERS + "/" + earlier + "/post")).andExpect(status().isOk());
            long sale = sale(north, TRANSFER_DAY.minusDays(1), line(laptop, "1", "1500.00"));

            asUser(post(SALES + "/" + sale + "/post")).andExpect(status().isUnprocessableEntity());
            asUser(post(TRANSFERS + "/" + earlier + "/unpost")).andExpect(status().isOk());
            assertThat(onHand(north, laptop)).isEqualTo(1.0);
        }

        @Test
        void post_AfterAWarehouseWasDeactivated_ShouldReturn400() throws Exception {
            long id = draft(transferLine(cable, null, "1"));
            north.setIsActive(false);
            warehouseRepository.save(north);

            asUser(post(TRANSFERS + "/" + id + "/post"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("inactive")));
        }

        @Test
        void post_Twice_ShouldReturn409() throws Exception {
            long id = posted(transferLine(cable, null, "1"));

            asUser(post(TRANSFERS + "/" + id + "/post")).andExpect(status().isConflict());
        }
    }

    @Nested
    @DisplayName("Unposting")
    class Unposting {

        @Test
        void unpost_ShouldMoveTheGoodsBack() throws Exception {
            long id = posted(transferLine(laptop, null, "7"), transferLine(cable, null, "4"));

            asUser(post(TRANSFERS + "/" + id + "/unpost"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.lines[0].cost").doesNotExist())
                    .andExpect(jsonPath("$.totalCost").doesNotExist());

            assertThat(onHand(main, laptop)).isEqualTo(10.0);
            assertThat(onHand(north, laptop)).isZero();
            asUser(post(TRANSFERS + "/" + id + "/post")).andExpect(status().isOk());
            assertThat(onHand(north, cable)).isEqualTo(4.0);
        }

        @Test
        void unpost_AfterTheTargetSoldTheGoods_ShouldReturn409() throws Exception {
            long id = posted(transferLine(laptop, null, "2"));
            long sale = sale(north, SALE_DAY, line(laptop, "1", "1500.00"));
            asUser(post(SALES + "/" + sale + "/post")).andExpect(status().isOk());

            asUser(post(TRANSFERS + "/" + id + "/unpost"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("NORTH")));
            assertThat(onHand(north, laptop)).isEqualTo(1.0);
        }

        @Test
        void unpost_WhileTheTargetReservedTheGoods_ShouldReturn409() throws Exception {
            long id = posted(transferLine(laptop, null, "2"));
            long sale = sale(north, SALE_DAY, line(laptop, "2", "1500.00"));
            asUser(post(SALES + "/" + sale + "/reserve")).andExpect(status().isOk());

            asUser(post(TRANSFERS + "/" + id + "/unpost")).andExpect(status().isConflict());
        }

        @Test
        void unpostPurchase_AfterItsLotWasMoved_ShouldReturn409() throws Exception {
            posted(transferLine(laptop, lotOf(firstDelivery), "1"));

            asUser(post(PURCHASES + "/" + firstDelivery + "/unpost"))
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.message").value(containsString("MAIN")));
        }

        @Test
        void unpost_OfDraft_ShouldReturn409() throws Exception {
            long id = draft(transferLine(cable, null, "1"));

            asUser(post(TRANSFERS + "/" + id + "/unpost")).andExpect(status().isConflict());
        }
    }

    @Nested
    @DisplayName("Drafts")
    class Drafts {

        @Test
        void create_ShouldReturnTheDraftWithWarehousesAndLines() throws Exception {
            long lot = lotOf(firstDelivery);

            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(laptop, lot, "2"))))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.status").value("DRAFT"))
                    .andExpect(jsonPath("$.sourceWarehouseCode").value("MAIN"))
                    .andExpect(jsonPath("$.targetWarehouseCode").value("NORTH"))
                    .andExpect(jsonPath("$.postingDateTime").value(TRANSFER_DAY + "T00:00:00"))
                    .andExpect(jsonPath("$.lines[0].lineNumber").value(1))
                    .andExpect(jsonPath("$.lines[0].itemCode").value("LAPTOP"))
                    .andExpect(jsonPath("$.lines[0].lotId").value(lot))
                    .andExpect(jsonPath("$.lines[0].cost").doesNotExist());
        }

        @Test
        void update_ShouldReplaceTheLines_AndDeleteShouldRemoveTheDraft() throws Exception {
            long id = draft(transferLine(laptop, null, "1"));

            asUser(put(TRANSFERS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(north, main, TRANSFER_DAY, transferLine(cable, null, "3"))))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.sourceWarehouseCode").value("NORTH"))
                    .andExpect(jsonPath("$.lines.length()").value(1))
                    .andExpect(jsonPath("$.lines[0].itemCode").value("CABLE"));

            perform(delete(TRANSFERS + "/" + id), UserRole.ADMIN, organization).andExpect(status().isNoContent());
            asUser(get(TRANSFERS + "/" + id)).andExpect(status().isNotFound());
        }

        @Test
        void update_And_Delete_OfPosted_ShouldReturn409() throws Exception {
            long id = posted(transferLine(cable, null, "1"));

            asUser(put(TRANSFERS + "/" + id).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(cable, null, "2"))))
                    .andExpect(status().isConflict());
            perform(delete(TRANSFERS + "/" + id), UserRole.ADMIN, organization).andExpect(status().isConflict());
        }

        @Test
        void create_WithOneWarehouse_ShouldReturn400() throws Exception {
            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, main, TRANSFER_DAY, transferLine(cable, null, "1"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("must differ")));
        }

        @Test
        void create_WithAnotherOrganizationsWarehouse_ShouldReturn400() throws Exception {
            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, foreign, TRANSFER_DAY, transferLine(cable, null, "1"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another organization")));
        }

        @Test
        void create_WithAService_ShouldReturn400() throws Exception {
            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(installation, null, "1"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("service")));
        }

        @Test
        void create_WithALotOfAnotherItem_ShouldReturn400() throws Exception {
            long laptopLot = lotOf(firstDelivery);

            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(cable, laptopLot, "1"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("not a lot of item CABLE")));
        }

        @Test
        void create_WithAnUnknownLot_ShouldReturn400() throws Exception {
            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(cable, 999_999L, "1"))))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void create_WithPostingDateTime_ShouldUseIt() throws Exception {
            String body = transferJson(main, north, TRANSFER_DAY, transferLine(cable, null, "1"))
                    .replace("\"lines\"", "\"postingDateTime\":\"2026-05-10T15:30:00\",\"note\":\"Shelf A\",\"lines\"");

            long id = created(asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON).content(body)));

            asUser(get(TRANSFERS + "/" + id))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.postingDateTime").value("2026-05-10T15:30:00"))
                    .andExpect(jsonPath("$.note").value("Shelf A"))
                    .andExpect(jsonPath("$.lines[0].unitCode").exists());
        }

        @Test
        void create_WithAnUnknownItem_ShouldReturn404() throws Exception {
            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY,
                            "{\"itemId\":999999,\"quantity\":1}")))
                    .andExpect(status().isNotFound());
        }

        @Test
        void create_WithAnInactiveItem_ShouldReturn400() throws Exception {
            cable.setIsActive(false);
            itemRepository.save(cable);

            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(cable, null, "1"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("inactive")));
        }

        @Test
        void create_WithALotOfAnotherOrganization_ShouldReturn400() throws Exception {
            Contract otherContract = factoryCore.createSupplierContract(otherOrganization, supplier);
            factoryInventory.createAccountingPolicy(otherOrganization, TRANSFER_DAY.getYear(), uah);
            String purchase = """
                    {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"F-1","issueDate":"%s",
                     "currencyId":%d,"warehouseId":%d,"lines":[%s]}
                    """.formatted(supplier.getId(), otherContract.getId(), FIRST_DELIVERY, uah.getId(),
                    foreign.getId(), line(laptop, "1", "900.00"));
            long foreignPurchase = created(perform(post(PURCHASES).contentType(MediaType.APPLICATION_JSON)
                    .content(purchase), UserRole.USER, otherOrganization));
            perform(post(PURCHASES + "/" + foreignPurchase + "/post"), UserRole.USER, otherOrganization)
                    .andExpect(status().isOk());
            String balances = perform(get(BALANCES).param("date", SALE_DAY.toString()), UserRole.USER, otherOrganization)
                    .andReturn().getResponse().getContentAsString();
            long foreignLot = ((Number) JsonPath.read(balances, "$.lines[0].lot.id")).longValue();

            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY, transferLine(laptop, foreignLot, "1"))))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value(containsString("another organization")));
        }

        @Test
        void unknownTransfer_ShouldReturn404() throws Exception {
            asUser(get(TRANSFERS + "/999999")).andExpect(status().isNotFound());
            asUser(post(TRANSFERS + "/999999/post")).andExpect(status().isNotFound());
        }

        @Test
        void search_AsAdmin_ShouldSeeEveryOrganization() throws Exception {
            draft(transferLine(cable, null, "1"));

            perform(get(TRANSFERS), UserRole.ADMIN, otherOrganization)
                    .andExpect(jsonPath("$.content.length()").value(1));
        }

        @Test
        void create_WithoutLines_ShouldReturn400() throws Exception {
            asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                    .content(transferJson(main, north, TRANSFER_DAY)))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void search_ShouldFilterByWarehouseAndStatus_AndStayInTheOrganization() throws Exception {
            posted(transferLine(cable, null, "1"));
            draft(transferLine(cable, null, "1"));

            asUser(get(TRANSFERS).param("warehouseId", north.getId().toString()))
                    .andExpect(jsonPath("$.content.length()").value(2))
                    .andExpect(jsonPath("$.content[0].targetWarehouseName").exists());
            asUser(get(TRANSFERS).param("status", "POSTED"))
                    .andExpect(jsonPath("$.content.length()").value(1));
            perform(get(TRANSFERS), UserRole.USER, otherOrganization)
                    .andExpect(jsonPath("$.content.length()").value(0));
        }

        @Test
        void getById_OfAnotherOrganization_ShouldReturn403() throws Exception {
            long id = draft(transferLine(cable, null, "1"));

            perform(get(TRANSFERS + "/" + id), UserRole.USER, otherOrganization).andExpect(status().isForbidden());
        }
    }

    private long draft(String... lines) throws Exception {
        return created(asUser(post(TRANSFERS).contentType(MediaType.APPLICATION_JSON)
                .content(transferJson(main, north, TRANSFER_DAY, lines))));
    }

    private long posted(String... lines) throws Exception {
        long id = draft(lines);
        asUser(post(TRANSFERS + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private static String transferJson(Warehouse source, Warehouse target, LocalDate date, String... lines) {
        return """
                {"sourceWarehouseId":%d,"targetWarehouseId":%d,"transferDate":"%s","lines":[%s]}
                """.formatted(source.getId(), target.getId(), date, String.join(",", lines));
    }

    private static String transferLine(Item item, Long lotId, String quantity) {
        return lotId == null
                ? "{\"itemId\":%d,\"quantity\":%s}".formatted(item.getId(), quantity)
                : "{\"itemId\":%d,\"lotId\":%d,\"quantity\":%s}".formatted(item.getId(), lotId, quantity);
    }

    private double onHand(Warehouse warehouse, Item item) throws Exception {
        String body = asUser(get(STOCK).param("warehouseId", warehouse.getId().toString())
                .param("itemId", item.getId().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<Number> quantities = JsonPath.read(body, "$[*].onHand");
        return quantities.isEmpty() ? 0 : quantities.getFirst().doubleValue();
    }

    /** The laptop lot a delivery brought in. */
    private long lotOf(long purchaseId) throws Exception {
        String body = asUser(get(BALANCES).param("warehouseId", main.getId().toString())
                .param("itemId", laptop.getId().toString()).param("date", SALE_DAY.toString()))
                .andReturn().getResponse().getContentAsString();
        List<Number> lots = JsonPath.read(body, "$.lines[?(@.lot.documentId == " + purchaseId + ")].lot.id");
        return lots.getFirst().longValue();
    }

    private long purchase(String number, LocalDate date, String... lines) throws Exception {
        String body = """
                {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"%s","issueDate":"%s",
                 "currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(supplier.getId(), supplierContract.getId(), number, date, uah.getId(),
                main.getId(), String.join(",", lines));
        long id = created(asUser(post(PURCHASES).contentType(MediaType.APPLICATION_JSON).content(body)));
        asUser(post(PURCHASES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private long sale(Warehouse warehouse, LocalDate date, String... lines) throws Exception {
        String body = """
                {"customerId":%d,"contractId":%d,"issueDate":"%s","currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(customer.getId(), customerContract.getId(), date, uah.getId(), warehouse.getId(),
                String.join(",", lines));
        return created(asUser(post(SALES).contentType(MediaType.APPLICATION_JSON).content(body)));
    }

    private static long created(ResultActions result) throws Exception {
        String response = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(response, "$.id")).longValue();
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
        user.setId(role.ordinal() + 970_000L + userOrganization.getId());
        user.setEmail(role.name().toLowerCase() + userOrganization.getId() + "@transfers.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
