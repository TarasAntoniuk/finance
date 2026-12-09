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

import java.time.LocalDate;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Draft sales invoices reserve goods; other documents can reserve or issue only the free rest.
 * Full stack against PostgreSQL.
 */
@AutoConfigureMockMvc
@DisplayName("Reservations on sales invoice drafts")
class SalesReservationIntegrationTest extends BaseIntegrationTest {

    private static final String PURCHASES = "/api/purchase-invoices";
    private static final String SALES = "/api/sales-invoices";
    private static final String STOCK = "/api/inventory/stock";
    private static final LocalDate DELIVERY_DAY = LocalDate.of(2026, 5, 4);
    private static final LocalDate SALE_DAY = LocalDate.of(2026, 5, 12);

    @Autowired private MockMvc mockMvc;
    @Autowired private JwtService jwtService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Organization otherOrganization;
    private Counterparty supplier;
    private Counterparty customer;
    private Contract supplierContract;
    private Contract customerContract;
    private Currency uah;
    private Warehouse warehouse;
    private Item laptop;
    private Item installation;
    private long delivery;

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
        factoryInventory.createAccountingPolicy(organization, SALE_DAY.getYear(), uah);
        warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        laptop = factoryInventory.createGoods("LAPTOP");
        installation = factoryInventory.createService("INSTALL");
        delivery = purchase(line(laptop, "5", "1000.00"));
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Test
    void reserve_ShouldHoldTheGoodsAndLeaveTheRestFree() throws Exception {
        long id = sale(line(laptop, "1", "1500.00"), line(laptop, "2", "1500.00"), line(installation, "1", "50.00"));

        asUser(post(SALES + "/" + id + "/reserve"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reserved").value(true));

        asUser(get(STOCK))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].warehouse.code").value("MAIN"))
                .andExpect(jsonPath("$[0].item.code").value("LAPTOP"))
                .andExpect(jsonPath("$[0].onHand").value(5.0))
                .andExpect(jsonPath("$[0].reserved").value(3.0))
                .andExpect(jsonPath("$[0].free").value(2.0));
    }

    @Test
    void reserve_MoreThanFree_ShouldReturn422() throws Exception {
        reserved(sale(line(laptop, "3", "1500.00")));
        long other = sale(line(laptop, "3", "1500.00"));

        asUser(post(SALES + "/" + other + "/reserve"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(containsString("only 2 is free")));
        asUser(get(SALES + "/" + other)).andExpect(jsonPath("$.reserved").value(false));
    }

    @Test
    void reserveAgain_ShouldReplaceTheReservation() throws Exception {
        long id = reserved(sale(line(laptop, "3", "1500.00")));

        asUser(post(SALES + "/" + id + "/reserve")).andExpect(status().isOk());

        asUser(get(STOCK)).andExpect(jsonPath("$[0].reserved").value(3.0));
    }

    @Test
    void post_OfAnotherDocument_ShouldNotTakeReservedGoods() throws Exception {
        reserved(sale(line(laptop, "3", "1500.00")));
        long other = sale(line(laptop, "3", "1500.00"));

        asUser(post(SALES + "/" + other + "/post"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(containsString("3 is reserved by other documents")));

        long fitting = sale(line(laptop, "2", "1500.00"));
        asUser(post(SALES + "/" + fitting + "/post")).andExpect(status().isOk());
    }

    @Test
    void post_OfTheReservingDocument_ShouldUseUpItsReservation() throws Exception {
        long id = reserved(sale(line(laptop, "3", "1500.00")));

        asUser(post(SALES + "/" + id + "/post"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reserved").value(false))
                .andExpect(jsonPath("$.costOfGoods").value(3000.0));

        asUser(get(STOCK))
                .andExpect(jsonPath("$[0].onHand").value(2.0))
                .andExpect(jsonPath("$[0].reserved").value(0))
                .andExpect(jsonPath("$[0].free").value(2.0));
    }

    @Test
    void list_ShouldMarkTheReservingDrafts() throws Exception {
        long reservedDraft = reserved(sale(line(laptop, "1", "1500.00")));
        long plainDraft = sale(line(laptop, "1", "1500.00"));

        asUser(get(SALES))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[?(@.id == %d)].reserved".formatted(reservedDraft)).value(true))
                .andExpect(jsonPath("$.content[?(@.id == %d)].reserved".formatted(plainDraft)).value(false))
                .andExpect(jsonPath("$.content[?(@.id == %d)].warehouseId".formatted(plainDraft))
                        .value(warehouse.getId().intValue()));
    }

    @Test
    void release_ShouldFreeTheGoods() throws Exception {
        long id = reserved(sale(line(laptop, "3", "1500.00")));

        asUser(post(SALES + "/" + id + "/release"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reserved").value(false));
        asUser(get(STOCK)).andExpect(jsonPath("$[0].free").value(5.0));
    }

    @Test
    void update_ShouldReleaseTheReservation() throws Exception {
        long id = reserved(sale(line(laptop, "3", "1500.00")));

        asUser(put(SALES + "/" + id).contentType(MediaType.APPLICATION_JSON).content(saleJson(line(laptop, "4", "1500.00"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reserved").value(false));
        asUser(get(STOCK)).andExpect(jsonPath("$[0].reserved").value(0));
    }

    @Test
    void delete_ShouldReleaseTheReservation() throws Exception {
        long id = reserved(sale(line(laptop, "3", "1500.00")));

        perform(delete(SALES + "/" + id), UserRole.ADMIN, null).andExpect(status().isNoContent());

        asUser(get(STOCK)).andExpect(jsonPath("$[0].reserved").value(0));
    }

    @Test
    void reserve_WithoutGoodsLines_ShouldReturn400() throws Exception {
        long id = sale(line(installation, "1", "50.00"));

        asUser(post(SALES + "/" + id + "/reserve"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("no goods lines")));
    }

    @Test
    void reserve_OfPostedInvoice_ShouldReturn409() throws Exception {
        long id = sale(line(laptop, "1", "1500.00"));
        asUser(post(SALES + "/" + id + "/post")).andExpect(status().isOk());

        asUser(post(SALES + "/" + id + "/reserve")).andExpect(status().isConflict());
        asUser(post(SALES + "/" + id + "/release")).andExpect(status().isConflict());
    }

    @Test
    void unpostPurchase_BelowTheReservations_ShouldReturn409() throws Exception {
        reserved(sale(line(laptop, "3", "1500.00")));

        asUser(post(PURCHASES + "/" + delivery + "/unpost"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(containsString("reserved by draft documents")));
    }

    @Test
    void stock_ShouldBeScopedToTheCallersOrganization() throws Exception {
        perform(get(STOCK), UserRole.USER, otherOrganization).andExpect(jsonPath("$.length()").value(0));
        perform(get(STOCK), UserRole.ADMIN, null).andExpect(status().isForbidden());
        perform(get(STOCK).param("organizationId", organization.getId().toString())
                .param("warehouseId", warehouse.getId().toString())
                .param("itemId", laptop.getId().toString()), UserRole.ADMIN, null)
                .andExpect(jsonPath("$.length()").value(1));
    }

    private long reserved(long id) throws Exception {
        asUser(post(SALES + "/" + id + "/reserve")).andExpect(status().isOk());
        return id;
    }

    private long purchase(String... lines) throws Exception {
        String body = """
                {"supplierId":%d,"contractId":%d,"supplierInvoiceNumber":"INV-1","issueDate":"%s",
                 "currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(supplier.getId(), supplierContract.getId(), DELIVERY_DAY, uah.getId(),
                warehouse.getId(), String.join(",", lines));
        long id = created(asUser(post(PURCHASES).contentType(MediaType.APPLICATION_JSON).content(body)));
        asUser(post(PURCHASES + "/" + id + "/post")).andExpect(status().isOk());
        return id;
    }

    private long sale(String... lines) throws Exception {
        return created(asUser(post(SALES).contentType(MediaType.APPLICATION_JSON).content(saleJson(lines))));
    }

    private String saleJson(String... lines) {
        return """
                {"customerId":%d,"contractId":%d,"issueDate":"%s","currencyId":%d,"warehouseId":%d,"lines":[%s]}
                """.formatted(customer.getId(), customerContract.getId(), SALE_DAY, uah.getId(), warehouse.getId(),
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
        return perform(request, UserRole.USER, organization);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, UserRole role, Organization userOrganization)
            throws Exception {
        User user = new User();
        user.setId(role.ordinal() + 960_000L);
        user.setEmail(role.name().toLowerCase() + "@reservations.test");
        user.setRole(role);
        user.setOrganization(userOrganization);
        return mockMvc.perform(request.header("Authorization", "Bearer " + jwtService.generateAccessToken(user)));
    }
}
