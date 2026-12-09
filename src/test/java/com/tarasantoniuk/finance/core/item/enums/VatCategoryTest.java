package com.tarasantoniuk.finance.core.item.enums;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class VatCategoryTest {

    @Test
    void isConsistentWith_StandardRateNeedsAPositiveRate() {
        assertThat(VatCategory.S.isConsistentWith(new BigDecimal("20.00"))).isTrue();
        assertThat(VatCategory.S.isConsistentWith(BigDecimal.ZERO)).isFalse();
    }

    @Test
    void isConsistentWith_OtherCategoriesNeedAZeroRate() {
        assertThat(VatCategory.E.isConsistentWith(BigDecimal.ZERO)).isTrue();
        assertThat(VatCategory.Z.isConsistentWith(new BigDecimal("7.00"))).isFalse();
    }

    @Test
    void isConsistentWith_NoRateFitsNoCategory() {
        assertThat(VatCategory.S.isConsistentWith(null)).isFalse();
        assertThat(VatCategory.O.isConsistentWith(null)).isFalse();
    }
}
