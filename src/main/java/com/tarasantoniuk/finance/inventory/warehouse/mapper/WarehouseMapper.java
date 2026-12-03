package com.tarasantoniuk.finance.inventory.warehouse.mapper;

import com.tarasantoniuk.finance.inventory.warehouse.dto.WarehouseResponse;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import org.springframework.stereotype.Component;

@Component
public class WarehouseMapper {

    public WarehouseResponse toResponse(Warehouse warehouse) {
        return new WarehouseResponse(
                warehouse.getId(),
                warehouse.getOrganization().getId(),
                warehouse.getCode(),
                warehouse.getName(),
                warehouse.getAddress(),
                warehouse.getIsActive(),
                warehouse.getCreatedAt(),
                warehouse.getUpdatedAt());
    }
}
