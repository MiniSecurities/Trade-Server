package com.sangyunpark99.tradeserver.order.service.dto;

import com.sangyunpark99.tradeserver.fill.entity.Fill;
import com.sangyunpark99.tradeserver.order.entity.Order;
import com.sangyunpark99.tradeserver.order.entity.OrderStatus;

import java.math.BigDecimal;
import java.util.List;

public record OrderDetail(
        Long orderId,
        String symbol,
        long quantity,
        BigDecimal limitPrice,
        OrderStatus status,
        long filledQuantity,
        BigDecimal filledAmount,
        BigDecimal averagePrice,
        List<FillDetail> fills
) {

    public static OrderDetail of(Order order, List<Fill> fills) {
        return new OrderDetail(
                order.getId(),
                order.getSymbol(),
                order.getQuantity(),
                order.getLimitPrice(),
                order.getOrderStatus(),
                order.getFilledQuantity(),
                order.getFilledAmount(),
                order.getAveragePrice(),
                fills.stream().map(FillDetail::from).toList()
        );
    }
}
