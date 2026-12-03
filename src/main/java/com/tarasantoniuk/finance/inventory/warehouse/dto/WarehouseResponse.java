package com.tarasantoniuk.finance.inventory.warehouse.dto;

import java.time.LocalDateTime;

public record WarehouseResponse(
        Long id,
        Long organizationId,
        String code,
        String name,
        String address,
        Boolean isActive,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
}
