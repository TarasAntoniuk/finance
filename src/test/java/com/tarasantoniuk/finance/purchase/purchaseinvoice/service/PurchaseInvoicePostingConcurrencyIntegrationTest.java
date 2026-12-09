package com.tarasantoniuk.finance.purchase.purchaseinvoice.service;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.common.ConcurrentCalls;
import com.tarasantoniuk.finance.common.document.exception.InvalidDocumentStatusException;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import com.tarasantoniuk.finance.core.item.enums.VatCategory;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.dto.PurchaseInvoiceLineRequest;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.dto.PurchaseInvoiceRequest;
import com.tarasantoniuk.finance.settlement.repository.SettlementMovementRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A double-clicked "post": two requests for the same invoice at once, each in its own transaction.
 */
@DisplayName("Concurrent posting of one purchase invoice")
class PurchaseInvoicePostingConcurrencyIntegrationTest extends BaseIntegrationTest {

    private static final int REPETITIONS = 5;

    @Autowired private PurchaseInvoiceService invoiceService;
    @Autowired private SettlementMovementRepository movementRepository;
    @Autowired private ItemRepository itemRepository;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Long invoiceId;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Currency currency = factoryCore.createUAH();
        Organization organization = factoryCore.createDefaultOrganization(factoryCore.createUkraine());
        Counterparty supplier = factoryCore.createSupplierCounterparty();
        Item item = new Item();
        item.setCode("CONS-H");
        item.setName("Consulting");
        item.setType(ItemType.SERVICE);
        item.setUnitCode("HUR");
        item.setVatCategory(VatCategory.S);
        item.setVatRate(new BigDecimal("20.00"));
        itemRepository.save(item);

        Contract contract = factoryCore.createSupplierContract(organization, supplier);
        invoiceId = invoiceService.create(new PurchaseInvoiceRequest(organization.getId(), supplier.getId(),
                contract.getId(), "INV-1",
                LocalDate.now(), LocalDate.now().plusDays(30), null, currency.getId(), null, null, null,
                List.of(new PurchaseInvoiceLineRequest(item.getId(), null, BigDecimal.ONE, null,
                        new BigDecimal("100.00"), null, null, null)))).id();
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @RepeatedTest(REPETITIONS)
    void doublePostShouldOpenTheDebtOnce() throws Exception {
        List<Throwable> failures = ConcurrentCalls.runTogether(
                () -> invoiceService.post(invoiceId), () -> invoiceService.post(invoiceId));

        assertThat(failures).singleElement().isInstanceOf(InvalidDocumentStatusException.class);
        assertThat(movementRepository.findAll()).singleElement()
                .satisfies(movement -> assertThat(movement.getAmount()).isEqualByComparingTo("120.00"));
    }
}
