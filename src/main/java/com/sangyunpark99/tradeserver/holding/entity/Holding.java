package com.sangyunpark99.tradeserver.holding.entity;

import com.sangyunpark99.tradeserver.common.exception.ErrorCode;
import com.sangyunpark99.tradeserver.common.exception.TradeException;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(name = "holding", uniqueConstraints = @UniqueConstraint(columnNames = {"account_id", "symbol"}))
public class Holding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "account_id", nullable = false)
    private long accountId;

    @Column(nullable = false)
    private String symbol;

    private long quantity;

    private long reservedQuantity;

    @Version
    private int version;

    public Holding(long accountId, String symbol) {
        this.accountId = accountId;
        this.symbol = symbol;
    }

    public void increase(long amount) {
        checkPositive(amount);
        this.quantity += amount;
    }

    public void reserve(long amount) {
        checkPositive(amount);
        if (amount > getAvailableQuantity()) {
            throw new TradeException(ErrorCode.INSUFFICIENT_HOLDING);
        }
        this.reservedQuantity += amount;
    }

    public void release(long amount) {
        checkPositive(amount);
        checkWithinReserved(amount);
        this.reservedQuantity -= amount;
    }

    public void applySellFill(long amount) {
        checkPositive(amount);
        checkWithinReserved(amount);
        this.quantity -= amount;
        this.reservedQuantity -= amount;
    }

    public long getAvailableQuantity() {
        return this.quantity - this.reservedQuantity;
    }

    private void checkPositive(long amount) {
        if (amount <= 0) {
            throw new TradeException(ErrorCode.INVALID_QUANTITY);
        }
    }

    private void checkWithinReserved(long amount) {
        if (amount > this.reservedQuantity) {
            throw new TradeException(ErrorCode.EXCEED_RESERVED_HOLDING);
        }
    }
}
