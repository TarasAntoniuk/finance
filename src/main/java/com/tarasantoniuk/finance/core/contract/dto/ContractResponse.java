package com.tarasantoniuk.finance.core.contract.dto;

import com.tarasantoniuk.finance.core.contract.enums.ContractType;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record ContractResponse(
        Long id,
        Long organizationId,
        Long counterpartyId,
        String counterpartyName,
        ContractType type,
        String number,
        LocalDate contractDate,
        Long currencyId,
        String currencyCode,
        String description,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
