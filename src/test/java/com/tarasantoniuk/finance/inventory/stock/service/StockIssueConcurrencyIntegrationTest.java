package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.common.ConcurrentCalls;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.stock.exception.InsufficientStockException;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssue;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssueLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceipt;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceiptLine;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotBalanceRepository;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryMovementRepository;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Two documents take the last unit at the same moment, each in its own transaction: the warehouse lock
 * lets only one of them have it.
 */
@DisplayName("Concurrent issue of the last unit")
class StockIssueConcurrencyIntegrationTest extends BaseIntegrationTest {

    private static final int REPETITIONS = 5;
    private static final LocalDateTime RECEIVED_AT = LocalDateTime.of(2026, 6, 1, 9, 0);

    @Autowired private StockService stockService;
    @Autowired private InventoryLotBalanceRepository lotBalanceRepository;
    @Autowired private InventoryMovementRepository movementRepository;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Warehouse warehouse;
    private Item goods;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Currency uah = factoryCore.createUAH();
        organization = factoryCore.createDefaultOrganization(factoryCore.createUkraine());
        factoryInventory.createAccountingPolicy(organization, RECEIVED_AT.getYear(), uah);
        warehouse = factoryInventory.createWarehouse(organization, "MAIN");
        goods = factoryInventory.createGoods("LAMP");
        stockService.receive(new StockReceipt(organization.getId(), warehouse.getId(),
                new StockDocumentRef("TestReceipt", 1L), RECEIVED_AT, uah.getId(), "Test receipt", null,
                List.of(new StockReceiptLine(goods.getId(), BigDecimal.ONE, new BigDecimal("40.00")))));
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @RepeatedTest(REPETITIONS)
    void onlyOneDocumentShouldGetTheLastUnit() throws Exception {
        List<Throwable> failures = ConcurrentCalls.runTogether(() -> issue(1L), () -> issue(2L));

        assertThat(failures).singleElement().isInstanceOf(InsufficientStockException.class);
        assertThat(lotBalanceRepository.findAll()).isEmpty();
        assertThat(movementRepository.findAll()).hasSize(2);
    }

    private void issue(long documentId) {
        stockService.issue(new StockIssue(organization.getId(), warehouse.getId(),
                new StockDocumentRef("TestIssue", documentId), RECEIVED_AT.plusDays(1), "Test issue",
                List.of(new StockIssueLine(goods.getId(), BigDecimal.ONE))));
    }
}
