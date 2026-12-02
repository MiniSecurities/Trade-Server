package com.sangyunpark99.tradeserver.broker;

import com.sangyunpark99.tradeserver.order.entity.OrderSide;

import java.math.BigDecimal;

public record BrokerOrderRequest(Long orderId, String symbol, Long quantity, BigDecimal limitPrice, OrderSide side) {
}
