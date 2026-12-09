package com.tarasantoniuk.finance.inventory.common;

import com.tarasantoniuk.finance.core.accountingpolicy.entity.AccountingPolicy;
import com.tarasantoniuk.finance.core.accountingpolicy.repository.AccountingPolicyRepository;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import com.tarasantoniuk.finance.core.item.enums.VatCategory;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Persisted warehouses, goods and accounting policies for inventory integration tests.
 * {@code TestDataCleanerCore.cleanAll()} removes them.
 */
@Component
public class TestDataFactoryInventory {

    private static final String STANDARD_VAT_RATE = "20.00";
    private static final String PIECE = "C62";

    private final WarehouseRepository warehouseRepository;
    private final ItemRepository itemRepository;
    private final AccountingPolicyRepository accountingPolicyRepository;

    public TestDataFactoryInventory(WarehouseRepository warehouseRepository,
                                    ItemRepository itemRepository,
                                    AccountingPolicyRepository accountingPolicyRepository) {
        this.warehouseRepository = warehouseRepository;
        this.itemRepository = itemRepository;
        this.accountingPolicyRepository = accountingPolicyRepository;
    }

    public Warehouse createWarehouse(Organization organization, String code) {
        Warehouse warehouse = new Warehouse();
        warehouse.setOrganization(organization);
        warehouse.setCode(code);
        warehouse.setName(code + " warehouse");
        warehouse.setIsActive(true);
        return warehouseRepository.save(warehouse);
    }

    /**
     * A GOODS item counted in pieces, standard VAT.
     */
    public Item createGoods(String code) {
        return createItem(code, ItemType.GOODS, PIECE);
    }

    public Item createGoods(String code, String unitCode) {
        return createItem(code, ItemType.GOODS, unitCode);
    }

    public Item createService(String code) {
        return createItem(code, ItemType.SERVICE, PIECE);
    }

    /**
     * Accounting policy with an empty valuation method, which means FIFO.
     */
    public AccountingPolicy createAccountingPolicy(Organization organization, int year, Currency currency) {
        AccountingPolicy policy = new AccountingPolicy();
        policy.setOrganization(organization);
        policy.setYear(year);
        policy.setCurrency(currency);
        policy.setIsActive(true);
        return accountingPolicyRepository.save(policy);
    }

    private Item createItem(String code, ItemType type, String unitCode) {
        Item item = new Item();
        item.setCode(code);
        item.setName(code);
        item.setType(type);
        item.setUnitCode(unitCode);
        item.setVatCategory(VatCategory.S);
        item.setVatRate(new BigDecimal(STANDARD_VAT_RATE));
        return itemRepository.save(item);
    }
}
