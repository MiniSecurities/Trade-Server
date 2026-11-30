package com.sangyunpark99.tradeserver.order.service;

import com.sangyunpark99.tradeserver.fill.repository.FillRepository;
import com.sangyunpark99.tradeserver.account.entity.Account;
import com.sangyunpark99.tradeserver.account.repository.AccountRepository;
import com.sangyunpark99.tradeserver.common.exception.ErrorCode;
import com.sangyunpark99.tradeserver.common.exception.TradeException;
import com.sangyunpark99.tradeserver.order.service.dto.OrderDetail;
import com.sangyunpark99.tradeserver.order.entity.Order;
import com.sangyunpark99.tradeserver.order.entity.OrderStatus;
import com.sangyunpark99.tradeserver.order.repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
class OrderQueryServiceTest {

    @Autowired
    private OrderService orderService;

    @Autowired
    private OrderQueryService orderQueryService;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private FillRepository fillRepository;

    @AfterEach
    void tearDown() {
        fillRepository.deleteAll();
        orderRepository.deleteAll();
        accountRepository.deleteAll();
    }

    private Long createAccount(String balance) {
        return accountRepository.save(new Account(1L, new BigDecimal(balance))).getId();
    }

    private void assertTradeException(Runnable action, ErrorCode errorCode) {
        assertThatThrownBy(action::run)
                .isInstanceOfSatisfying(TradeException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }

    @Nested
    @DisplayName("주문 상세 조회")
    class GetOrder {

        @Test
        @DisplayName("주문 정보와 평균 체결가, 체결 내역을 체결 순서대로 돌려준다")
        void returnsOrderWithFills() {
            Long accountId = createAccount("10000");
            Long orderId = orderService.placeOrder(1L, accountId, "AAPL", 10, new BigDecimal("200"));
            orderService.applyFill("fill-1", orderId, 3, new BigDecimal("198"));
            orderService.applyFill("fill-2", orderId, 2, new BigDecimal("200"));

            OrderDetail response = orderQueryService.getOrder(1L, orderId);

            assertThat(response.orderId()).isEqualTo(orderId);
            assertThat(response.status()).isEqualTo(OrderStatus.PARTIALLY_FILLED);
            assertThat(response.filledQuantity()).isEqualTo(5);
            assertThat(response.filledAmount()).isEqualByComparingTo("994");
            assertThat(response.averagePrice()).isEqualByComparingTo("198.8");
            assertThat(response.fills()).extracting("fillId").containsExactly("fill-1", "fill-2");
        }

        @Test
        @DisplayName("다른 주문의 체결 내역은 섞이지 않는다")
        void onlyOwnFills() {
            Long accountId = createAccount("10000");
            Long orderA = orderService.placeOrder(1L, accountId, "AAPL", 10, new BigDecimal("200"));
            Long orderB = orderService.placeOrder(1L, accountId, "AAPL", 10, new BigDecimal("200"));
            orderService.applyFill("fill-a", orderA, 3, new BigDecimal("198"));
            orderService.applyFill("fill-b", orderB, 2, new BigDecimal("199"));

            assertThat(orderQueryService.getOrder(1L, orderA).fills()).extracting("fillId").containsExactly("fill-a");
            assertThat(orderQueryService.getOrder(1L, orderB).fills()).extracting("fillId").containsExactly("fill-b");
        }

        @Test
        @DisplayName("없는 주문이면 NOT_FOUND_ORDER")
        void notFound() {
            assertTradeException(() -> orderQueryService.getOrder(1L, 999_999L), ErrorCode.NOT_FOUND_ORDER);
        }

        @Test
        @DisplayName("다른 사용자의 주문이면 없는 주문과 같은 NOT_FOUND_ORDER")
        void othersOrderIsNotFound() {
            Long accountId = createAccount("10000");
            Long orderId = orderService.placeOrder(1L, accountId, "AAPL", 10, new BigDecimal("200"));

            assertTradeException(() -> orderQueryService.getOrder(2L, orderId), ErrorCode.NOT_FOUND_ORDER);
        }
    }
}
