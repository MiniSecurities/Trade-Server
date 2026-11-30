package com.sangyunpark99.tradeserver.order.service.dto;

import com.sangyunpark99.tradeserver.fill.entity.Fill;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record FillDetail(String fillId, long quantity, BigDecimal price, LocalDateTime filledAt) {

    public static FillDetail from(Fill fill) {
        return new FillDetail(fill.getFillId(), fill.getQuantity(), fill.getPrice(), fill.getCreatedAt());
    }
}
