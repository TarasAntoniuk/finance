package com.tarasantoniuk.finance.core.common;

import com.tarasantoniuk.finance.core.contract.repository.ContractRepository;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.country.repository.CountryRepository;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.repository.PurchaseInvoiceRepository;
import com.tarasantoniuk.finance.sales.salesinvoice.repository.SalesInvoiceRepository;
import com.tarasantoniuk.finance.settlement.repository.SettlementMovementRepository;
import com.tarasantoniuk.finance.settlement.repository.SettlementOpenItemRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Cleaner for core domain entities in integration tests.
 * Deletes data in correct order to avoid foreign key violations.
 */
@Component
public class TestDataCleanerCore {

    @Autowired
    private CounterpartyRepository counterpartyRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private CurrencyRepository currencyRepository;

    @Autowired
    private CountryRepository countryRepository;

    @Autowired
    private PurchaseInvoiceRepository purchaseInvoiceRepository;

    @Autowired
    private SalesInvoiceRepository salesInvoiceRepository;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private ItemRepository itemRepository;

    @Autowired
    private SettlementMovementRepository settlementMovementRepository;

    @Autowired
    private SettlementOpenItemRepository settlementOpenItemRepository;

    @Autowired
    private ContractRepository contractRepository;

    /**
     * Deletes all core domain test data in correct order
     * CRITICAL ORDER (most dependent first):
     * 1. Counterparties (independent)
     * 2. Organizations (→ Country)
     * 3. Currencies (independent)
     * 4. Countries (independent)
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void cleanAll() {
        jdbcClient.sql("DELETE FROM inventory_reservations").update();
        jdbcClient.sql("DELETE FROM inventory_movements").update();
        jdbcClient.sql("DELETE FROM inventory_lot_balances").update();
        jdbcClient.sql("DELETE FROM stock_transfer_lines").update();
        jdbcClient.sql("DELETE FROM stock_transfers").update();
        jdbcClient.sql("DELETE FROM inventory_lots").update();
        purchaseInvoiceRepository.deleteAll();
        purchaseInvoiceRepository.flush();
        jdbcClient.sql("DELETE FROM purchase_order_lines").update();
        jdbcClient.sql("DELETE FROM purchase_orders").update();
        salesInvoiceRepository.deleteAll();
        salesInvoiceRepository.flush();
        jdbcClient.sql("DELETE FROM sales_invoice_number_series").update();
        itemRepository.deleteAllInBatch();
        settlementMovementRepository.deleteAllInBatch();
        settlementOpenItemRepository.deleteAllInBatch();
        contractRepository.deleteAllInBatch();
        jdbcClient.sql("DELETE FROM warehouses").update();
        jdbcClient.sql("DELETE FROM accounting_policies").update();
        counterpartyRepository.deleteAllInBatch();
        organizationRepository.deleteAllInBatch();
        currencyRepository.deleteAllInBatch();
        countryRepository.deleteAllInBatch();
    }
}