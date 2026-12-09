package com.tarasantoniuk.finance.inventory.stock.service;

import com.tarasantoniuk.finance.core.accountingpolicy.entity.AccountingPolicy;
import com.tarasantoniuk.finance.core.accountingpolicy.enums.InventoryValuationMethod;
import com.tarasantoniuk.finance.core.accountingpolicy.repository.AccountingPolicyRepository;
import com.tarasantoniuk.finance.inventory.stock.exception.InventoryValuationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryValuationPolicyTest {

    private static final long ORGANIZATION_ID = 1L;
    private static final LocalDate DATE = LocalDate.of(2026, 11, 20);

    @Mock
    private AccountingPolicyRepository accountingPolicyRepository;

    @InjectMocks
    private InventoryValuationPolicy policy;

    @Test
    void requireFifo_WithFifoOrNoMethod_ShouldPass() {
        givenMethod(InventoryValuationMethod.FIFO);
        assertThatCode(() -> policy.requireFifo(ORGANIZATION_ID, DATE)).doesNotThrowAnyException();

        givenMethod(null);
        assertThatCode(() -> policy.requireFifo(ORGANIZATION_ID, DATE)).doesNotThrowAnyException();
    }

    @Test
    void requireFifo_WithAnotherMethod_ShouldThrow() {
        givenMethod(InventoryValuationMethod.LIFO);

        assertThatThrownBy(() -> policy.requireFifo(ORGANIZATION_ID, DATE))
                .isInstanceOf(InventoryValuationException.class)
                .hasMessageContaining("values goods by LIFO");
    }

    private void givenMethod(InventoryValuationMethod method) {
        AccountingPolicy accountingPolicy = new AccountingPolicy();
        accountingPolicy.setInventoryValuationMethod(method);
        when(accountingPolicyRepository.findByOrganizationIdAndYearWithRelations(ORGANIZATION_ID, DATE.getYear()))
                .thenReturn(Optional.of(accountingPolicy));
    }
}
