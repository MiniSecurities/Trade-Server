package com.sangyunpark99.tradeserver.holding.entity;

import com.sangyunpark99.tradeserver.common.exception.ErrorCode;
import com.sangyunpark99.tradeserver.common.exception.TradeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HoldingTest {

    private static Holding holding(long quantity) {
        Holding holding = new Holding(1L, "035720");
        if (quantity > 0) {
            holding.increase(quantity);
        }
        return holding;
    }

    private static void assertError(Executable executable, ErrorCode errorCode) {
        assertThatThrownBy(executable::execute)
                .isInstanceOfSatisfying(TradeException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(errorCode));
    }

    @Test
    @DisplayName("새 보유는 0주로 시작하고, 늘리면 수량이 늘어난다")
    void increase() {
        Holding holding = holding(0);
        holding.increase(10);

        assertThat(holding.getQuantity()).isEqualTo(10);
        assertThat(holding.getAvailableQuantity()).isEqualTo(10);
    }

    @Test
    @DisplayName("묶으면 매도 가능 수량이 줄고, 가능 수량보다 많이 묶으면 INSUFFICIENT_HOLDING")
    void reserve() {
        Holding holding = holding(10);
        holding.reserve(7);

        assertThat(holding.getReservedQuantity()).isEqualTo(7);
        assertThat(holding.getAvailableQuantity()).isEqualTo(3);
        assertError(() -> holding.reserve(4), ErrorCode.INSUFFICIENT_HOLDING);
    }

    @Test
    @DisplayName("풀면 묶인 수량이 줄고, 묶인 것보다 많이 풀면 EXCEED_RESERVED_HOLDING")
    void release() {
        Holding holding = holding(10);
        holding.reserve(7);
        holding.release(2);

        assertThat(holding.getReservedQuantity()).isEqualTo(5);
        assertError(() -> holding.release(6), ErrorCode.EXCEED_RESERVED_HOLDING);
    }

    @Test
    @DisplayName("매도 체결이 되면 보유 수량과 묶인 수량이 함께 준다")
    void applySellFill() {
        Holding holding = holding(10);
        holding.reserve(7);
        holding.applySellFill(4);

        assertThat(holding.getQuantity()).isEqualTo(6);
        assertThat(holding.getReservedQuantity()).isEqualTo(3);
        assertThat(holding.getAvailableQuantity()).isEqualTo(3);
        assertError(() -> holding.applySellFill(4), ErrorCode.EXCEED_RESERVED_HOLDING);
    }

    @Test
    @DisplayName("0 이하 수량은 INVALID_QUANTITY")
    void rejectsNonPositive() {
        Holding holding = holding(10);

        assertError(() -> holding.increase(0), ErrorCode.INVALID_QUANTITY);
        assertError(() -> holding.reserve(-1), ErrorCode.INVALID_QUANTITY);
    }
}
