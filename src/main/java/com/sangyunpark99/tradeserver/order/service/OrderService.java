package com.sangyunpark99.tradeserver.order.service;

import com.sangyunpark99.tradeserver.account.entity.Account;
import com.sangyunpark99.tradeserver.account.repository.AccountRepository;
import com.sangyunpark99.tradeserver.common.exception.ErrorCode;
import com.sangyunpark99.tradeserver.common.exception.TradeException;
import com.sangyunpark99.tradeserver.order.event.OrderPlacedEvent;
import com.sangyunpark99.tradeserver.fill.entity.Fill;
import com.sangyunpark99.tradeserver.fill.repository.FillRepository;
import com.sangyunpark99.tradeserver.fill.event.FillAppliedEvent;
import com.sangyunpark99.tradeserver.holding.entity.Holding;
import com.sangyunpark99.tradeserver.holding.repository.HoldingRepository;
import com.sangyunpark99.tradeserver.order.entity.Order;
import com.sangyunpark99.tradeserver.order.entity.OrderSide;
import com.sangyunpark99.tradeserver.order.repository.OrderRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {

    private final AccountRepository accountRepository;
    private final OrderRepository orderRepository;
    private final FillRepository fillRepository;
    private final HoldingRepository holdingRepository;
    private final ApplicationEventPublisher applicationEventPublisher;

    @Transactional
    public Long placeOrder(long userId, long accountId, String symbol, long quantity, BigDecimal limitPrice) {
        return placeOrder(userId, accountId, symbol, quantity, limitPrice, OrderSide.BUY);
    }

    @Transactional
    public Long placeOrder(long userId, long accountId, String symbol, long quantity, BigDecimal limitPrice, OrderSide side) {

        Account account = accountRepository.findById(accountId).orElseThrow(() -> new TradeException(ErrorCode.NOT_FOUND_ACCOUNT));

        if(!account.isOwnedBy(userId)) {
            throw new TradeException(ErrorCode.NOT_FOUND_ACCOUNT);
        }

        Order order = new Order(accountId, symbol, quantity, limitPrice, side);

        if (order.isBuy()) {
            account.reserve(order.getOrderAmount());
        } else {
            Holding holding = holdingRepository.findByAccountIdAndSymbol(accountId, symbol)
                    .orElseThrow(() -> new TradeException(ErrorCode.INSUFFICIENT_HOLDING));
            holding.reserve(quantity);
        }

        Long orderId = orderRepository.save(order).getId();
        applicationEventPublisher.publishEvent(new OrderPlacedEvent(orderId));

        return orderId;
    }

    @Transactional
    public void applyFill(String fillId, long orderId, long fillQuantity, BigDecimal fillPrice) {

        Order order = orderRepository.findWithLockById(orderId).orElseThrow(() -> new TradeException(ErrorCode.FILL_ORDER_NOT_FOUND));

        if(fillRepository.existsByFillId(fillId)) {
            log.info("중복 체결 통보 fillId={} orderId={}", fillId, orderId);
            return;
        }

        Fill fill = new Fill(orderId, fillPrice, fillQuantity, fillId);
        fillRepository.save(fill);

        Account account = accountRepository.findById(order.getAccountId()).orElseThrow(() -> new TradeException(ErrorCode.FILL_ACCOUNT_NOT_FOUND));

        order.applyFill(fillQuantity, fillPrice);
        BigDecimal fillAmount = fillPrice.multiply(BigDecimal.valueOf(fillQuantity));

        if (order.isBuy()) {
            account.applyFill(fillAmount);
            findOrCreateHolding(order.getAccountId(), order.getSymbol()).increase(fillQuantity);

            if(order.isCompleted() && order.getRemainingAmount().compareTo(BigDecimal.ZERO) > 0) {
                account.release(order.getRemainingAmount());
            }
        } else {
            holdingRepository.findByAccountIdAndSymbol(order.getAccountId(), order.getSymbol())
                    .orElseThrow(() -> new TradeException(ErrorCode.FILL_HOLDING_NOT_FOUND))
                    .applySellFill(fillQuantity);
            account.deposit(fillAmount);
        }

        applicationEventPublisher.publishEvent(new FillAppliedEvent(account.getUserId(), fillId, orderId, order.getSymbol(), fillQuantity, fillPrice, fill.getCreatedAt()));
    }

    @Transactional
    public void reject(long orderId) {
        Order order = orderRepository.findWithLockById(orderId).orElseThrow(() -> new TradeException(ErrorCode.FILL_ORDER_NOT_FOUND));
        Account account = accountRepository.findById(order.getAccountId()).orElseThrow(() -> new TradeException(ErrorCode.FILL_ACCOUNT_NOT_FOUND));

        order.reject();

        if (order.isBuy()) {
            account.release(order.getRemainingAmount());
        } else {
            holdingRepository.findByAccountIdAndSymbol(order.getAccountId(), order.getSymbol())
                    .orElseThrow(() -> new TradeException(ErrorCode.FILL_HOLDING_NOT_FOUND))
                    .release(order.getQuantity() - order.getFilledQuantity());
        }
    }

    @Transactional
    public void markAccepted(long orderId) {
        Order order = orderRepository.findWithLockById(orderId).orElseThrow(() -> new TradeException(ErrorCode.FILL_ORDER_NOT_FOUND));
        order.accept();
    }

    @Transactional
    public void markUnknown(long orderId) {
        Order order = orderRepository.findWithLockById(orderId).orElseThrow(() -> new TradeException(ErrorCode.FILL_ORDER_NOT_FOUND));
        order.markUnknown();
    }

    @Transactional
    public boolean startSending(long orderId) {
        Order order = orderRepository.findWithLockById(orderId).orElseThrow(() -> new TradeException(ErrorCode.NOT_FOUND_ORDER));
        return order.startSending();
    }

    @Transactional
    public void returnToPending(Long orderId) {
        Order order = orderRepository.findWithLockById(orderId).orElseThrow(() -> new TradeException(ErrorCode.NOT_FOUND_ORDER));
        order.returnToPending();
    }

    private Holding findOrCreateHolding(long accountId, String symbol) {
        return holdingRepository.findByAccountIdAndSymbol(accountId, symbol)
                .orElseGet(() -> holdingRepository.save(new Holding(accountId, symbol)));
    }
}
