package com.sangyunpark99.tradeserver.order.controller.dto;

import com.sangyunpark99.tradeserver.order.service.dto.FillDetail;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FillResponse(String fillId, long quantity, BigDecimal price, LocalDateTime filledAt) {

    public static FillResponse from(FillDetail fill) {
        return new FillResponse(fill.fillId(), fill.quantity(), fill.price(), fill.filledAt());
    }
}
