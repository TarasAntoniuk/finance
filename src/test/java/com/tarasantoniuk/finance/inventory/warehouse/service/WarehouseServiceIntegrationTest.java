package com.tarasantoniuk.finance.inventory.warehouse.service;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.inventory.common.TestDataFactoryInventory;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.inventory.warehouse.exception.WarehouseNotFoundException;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The warehouse a document may use, and the row lock every stock write takes first.
 */
class WarehouseServiceIntegrationTest extends BaseIntegrationTest {

    private static final long UNKNOWN_ID = 999_999L;

    @Autowired private WarehouseService warehouseService;
    @Autowired private WarehouseRepository warehouseRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryInventory factoryInventory;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Warehouse warehouse;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        organization = factoryCore.createDefaultOrganization(factoryCore.createUkraine());
        warehouse = factoryInventory.createWarehouse(organization, "MAIN");
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @Test
    void requireUsable_ActiveWarehouseOfTheOrganization_ShouldReturnIt() {
        assertThat(warehouseService.requireUsable(warehouse.getId(), organization.getId()).getCode()).isEqualTo("MAIN");
    }

    @Test
    void requireUsable_UnknownWarehouse_ShouldThrowNotFound() {
        assertThatThrownBy(() -> warehouseService.requireUsable(UNKNOWN_ID, organization.getId()))
                .isInstanceOf(WarehouseNotFoundException.class);
    }

    @Test
    void requireUsable_InactiveWarehouse_ShouldThrow() {
        warehouse.setIsActive(false);
        warehouseRepository.save(warehouse);

        assertThatThrownBy(() -> warehouseService.requireUsable(warehouse.getId(), organization.getId()))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Warehouse MAIN is inactive");
    }

    @Test
    void lockForStockWrite_UnknownWarehouse_ShouldThrowNotFound() {
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(
                status -> warehouseRepository.lockForStockWrite(UNKNOWN_ID)))
                .isInstanceOf(WarehouseNotFoundException.class);
    }
}
