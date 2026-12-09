package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLotBalance;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssue;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssueLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockMove;
import com.tarasantoniuk.finance.inventory.stock.model.StockMoveLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceipt;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceiptLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockReservation;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotBalanceRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryMovementRepository;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("Stock service")
class StockServiceIntegrationTest extends BaseIntegrationTest {

    private static final LocalDateTime RECEIVED_AT = LocalDateTime.of(2026, 5, 4, 10, 0);
    private static final StockDocumentRef RECEIPT = new StockDocumentRef("TestReceipt", 1L);

    @Autowired private StockService stockService;
    @Autowired private StockReservationService reservationService;
    @Autowired private InventoryLotBalanceRepository lotBalanceRepository;
    @Autowired private InventoryMovementRepository movementRepository;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Currency uah;
    private Warehouse warehouse;
    private Item goods;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        uah = factoryCore.createUAH();
        organization = factoryCore.createOrganization("Own LLC", "UA100", country);
        factoryInventory.createAccountingPolicy(organization, RECEIVED_AT.getYear(), uah);
        warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        goods = factoryInventory.createGoods("CHAIR");
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Test
    void receive_WithoutLines_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.receive(receipt(List.of())))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void receive_WithZeroQuantity_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.receive(receipt(List.of(line("0", "10.00")))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("quantity must be positive");
    }

    @Test
    void receive_WithNegativeCost_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.receive(receipt(List.of(line("1", "-10.00")))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cost must not be negative");
    }

    @Test
    void receive_FreeGoods_ShouldKeepZeroCost() {
        stockService.receive(receipt(List.of(line("3", "0.00"))));

        List<InventoryLotBalance> balances = lotBalanceRepository.findAll();
        assertThat(balances).singleElement().satisfies(balance -> {
            assertThat(balance.getQuantity()).isEqualByComparingTo("3");
            assertThat(balance.getCost()).isEqualByComparingTo("0");
            assertThat(balance.getLotDateTime()).isEqualTo(RECEIVED_AT);
        });
    }

    @Test
    void reverse_Twice_ShouldWriteStornoOnce() {
        stockService.receive(receipt(List.of(line("2", "30.00"))));

        stockService.reverse(RECEIPT);
        stockService.reverse(RECEIPT);

        assertThat(lotBalanceRepository.findAll()).isEmpty();
        assertThat(movementRepository.findAll()).hasSize(2);
    }

    @Test
    void reverse_OfDocumentWithoutStock_ShouldDoNothing() {
        stockService.reverse(new StockDocumentRef("TestReceipt", 99L));

        assertThat(movementRepository.findAll()).isEmpty();
    }

    @Test
    void issue_WithoutLines_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.issue(issue(List.of())))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void issue_WithZeroQuantity_ShouldBeRefused() {
        stockService.receive(receipt(List.of(line("2", "30.00"))));

        assertThatThrownBy(() -> stockService.issue(issue(List.of(new StockIssueLine(goods.getId(), BigDecimal.ZERO)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("quantity must be positive");
    }

    @Test
    void reserve_WithoutLines_ShouldBeRefused() {
        assertThatThrownBy(() -> reservationService.reserve(reservation(List.of())))
                .isInstanceOf(ValidationException.class);
    }

    @Test
    void reserve_WithZeroQuantity_ShouldBeRefused() {
        assertThatThrownBy(() -> reservationService.reserve(
                reservation(List.of(new StockIssueLine(goods.getId(), BigDecimal.ZERO)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("quantity must be positive");
    }

    @Test
    void receive_WithoutQuantityOrCost_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.receive(receipt(List.of(
                new StockReceiptLine(goods.getId(), null, BigDecimal.TEN)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("quantity must be positive");
        assertThatThrownBy(() -> stockService.receive(receipt(List.of(
                new StockReceiptLine(goods.getId(), BigDecimal.ONE, null)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cost must not be negative");
    }

    @Test
    void reserve_WithoutQuantity_ShouldBeRefused() {
        assertThatThrownBy(() -> reservationService.reserve(
                reservation(List.of(new StockIssueLine(goods.getId(), null)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("quantity must be positive");
    }

    @Test
    void transfer_WithoutLines_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.transfer(move(warehouse, List.of())))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("at least one line");
    }

    @Test
    void transfer_WithinOneWarehouse_ShouldBeRefused() {
        assertThatThrownBy(() -> stockService.transfer(move(warehouse,
                List.of(new StockMoveLine(goods.getId(), null, BigDecimal.ONE)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("two different warehouses");
    }

    @Test
    void transfer_WithZeroQuantity_ShouldBeRefused() {
        Warehouse other = factoryInventory.createWarehouse(organization, "NORTH");

        assertThatThrownBy(() -> stockService.transfer(move(other,
                List.of(new StockMoveLine(goods.getId(), null, BigDecimal.ZERO)))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("quantity must be positive");
    }

        @Test
    void findReserved_WithoutDocuments_ShouldNotQuery() {
        assertThat(reservationService.findReserved("TestDraft", List.of())).isEmpty();
    }

    private StockReservation reservation(List<StockIssueLine> lines) {
        return new StockReservation(organization.getId(), warehouse.getId(), new StockDocumentRef("TestDraft", 1L), lines);
    }

    private StockMove move(Warehouse target, List<StockMoveLine> lines) {
        return new StockMove(organization.getId(), warehouse.getId(), target.getId(),
                new StockDocumentRef("TestTransfer", 1L), RECEIVED_AT.plusDays(1), "Test transfer", lines);
    }

    private StockIssue issue(List<StockIssueLine> lines) {
        return new StockIssue(organization.getId(), warehouse.getId(), new StockDocumentRef("TestIssue", 1L),
                RECEIVED_AT.plusDays(1), "Test issue", lines);
    }

    private StockReceipt receipt(List<StockReceiptLine> lines) {
        return new StockReceipt(organization.getId(), warehouse.getId(), RECEIPT, RECEIVED_AT, uah.getId(),
                "Test receipt", null, lines);
    }

    private StockReceiptLine line(String quantity, String cost) {
        return new StockReceiptLine(goods.getId(), new BigDecimal(quantity), new BigDecimal(cost));
    }
}
