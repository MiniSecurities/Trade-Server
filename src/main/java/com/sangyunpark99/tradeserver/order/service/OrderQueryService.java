package com.sangyunpark99.tradeserver.order.service;

import com.sangyunpark99.tradeserver.account.entity.Account;
import com.sangyunpark99.tradeserver.account.repository.AccountRepository;
import com.sangyunpark99.tradeserver.common.exception.ErrorCode;
import com.sangyunpark99.tradeserver.common.exception.TradeException;
import com.sangyunpark99.tradeserver.fill.entity.Fill;
import com.sangyunpark99.tradeserver.fill.repository.FillRepository;
import com.sangyunpark99.tradeserver.order.entity.Order;
import com.sangyunpark99.tradeserver.order.repository.OrderRepository;
import com.sangyunpark99.tradeserver.order.service.dto.OrderDetail;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class OrderQueryService {

    private final OrderRepository orderRepository;
    private final AccountRepository accountRepository;
    private final FillRepository fillRepository;

    @Transactional(readOnly = true)
    public OrderDetail getOrder(long userId, long orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow(() -> new TradeException(ErrorCode.NOT_FOUND_ORDER));
        Account account = accountRepository.findById(order.getAccountId()).orElseThrow(() -> new TradeException(ErrorCode.NOT_FOUND_ORDER));

        if(!account.isOwnedBy(userId)) {
            throw new TradeException(ErrorCode.NOT_FOUND_ORDER);
        }

        List<Fill> fills = fillRepository.findByOrderIdOrderByIdAsc(orderId);
        return OrderDetail.of(order, fills);
    }
}
