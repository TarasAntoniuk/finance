package com.tarasantoniuk.finance.inventory.transfer.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;

public record StockTransferLineRequest(
        @Schema(description = "A GOODS item", example = "4")
        @NotNull
        Long itemId,
        @Schema(description = "The lot to move, of this item; omit to move the oldest lots first", example = "12")
        Long lotId,
        @Schema(description = "In the item's unit", example = "5")
        @NotNull @Positive @Digits(integer = 15, fraction = 4)
        BigDecimal quantity
) {
}
