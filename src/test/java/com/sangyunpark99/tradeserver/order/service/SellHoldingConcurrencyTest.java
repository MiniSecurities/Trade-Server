package com.sangyunpark99.tradeserver.order.service;

import com.sangyunpark99.tradeserver.account.entity.Account;
import com.sangyunpark99.tradeserver.account.repository.AccountRepository;
import com.sangyunpark99.tradeserver.common.exception.ErrorCode;
import com.sangyunpark99.tradeserver.common.exception.TradeException;
import com.sangyunpark99.tradeserver.fill.repository.FillRepository;
import com.sangyunpark99.tradeserver.holding.entity.Holding;
import com.sangyunpark99.tradeserver.holding.repository.HoldingRepository;
import com.sangyunpark99.tradeserver.order.entity.OrderSide;
import com.sangyunpark99.tradeserver.order.facade.OrderFacade;
import com.sangyunpark99.tradeserver.order.repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
class SellHoldingConcurrencyTest {

    private static final int ROUND_COUNT = 20;
    private static final int THREADS = 10;
    private static final String SYMBOL = "035720";
    private static final long HOLDING_QUANTITY = 10;

    @Autowired
    private OrderFacade orderFacade;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private FillRepository fillRepository;

    @Autowired
    private HoldingRepository holdingRepository;

    @AfterEach
    void tearDown() {
        fillRepository.deleteAll();
        holdingRepository.deleteAll();
        orderRepository.deleteAll();
        accountRepository.deleteAll();
    }

    private enum Result { SUCCESS, INSUFFICIENT, LOCK_CONFLICT }

    private record RoundResult(int success, int insufficient, int lockConflict, long reserved) {
    }

    private RoundResult sellConcurrently(ExecutorService pool, long userId, long quantityPerOrder) throws Exception {
        Long accountId = accountRepository.save(new Account(userId, BigDecimal.ZERO)).getId();
        Holding holding = new Holding(accountId, SYMBOL);
        holding.increase(HOLDING_QUANTITY);
        holdingRepository.save(holding);

        CountDownLatch ready = new CountDownLatch(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Result>> futures = new ArrayList<>();
        for (int i = 0; i < THREADS; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await();
                try {
                    orderFacade.placeOrder(userId, accountId, SYMBOL, quantityPerOrder, new BigDecimal("100000"), OrderSide.SELL);
                    return Result.SUCCESS;
                } catch (TradeException e) {
                    if (e.getErrorCode() == ErrorCode.INSUFFICIENT_HOLDING) {
                        return Result.INSUFFICIENT;
                    }
                    throw e;
                } catch (OptimisticLockingFailureException e) {
                    return Result.LOCK_CONFLICT;
                }
            }));
        }
        ready.await();
        start.countDown();

        int success = 0;
        int insufficient = 0;
        int lockConflict = 0;
        for (Future<Result> future : futures) {
            switch (future.get()) {
                case SUCCESS -> success++;
                case INSUFFICIENT -> insufficient++;
                case LOCK_CONFLICT -> lockConflict++;
            }
        }
        long reserved = holdingRepository.findByAccountIdAndSymbol(accountId, SYMBOL).orElseThrow().getReservedQuantity();
        return new RoundResult(success, insufficient, lockConflict, reserved);
    }

    @Test
    @DisplayName("10주로 10주 매도를 동시에 10번 넣어도 하나만 성공하고 묶인 수량은 10주를 넘지 않는다")
    void onlyOneSellSucceeds() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        int oversold = 0;
        int totalSuccess = 0;
        int totalInsufficient = 0;
        int totalLockConflict = 0;
        try {
            for (int round = 0; round < ROUND_COUNT; round++) {
                RoundResult result = sellConcurrently(pool, 1_000L + round, HOLDING_QUANTITY);
                totalSuccess += result.success();
                totalInsufficient += result.insufficient();
                totalLockConflict += result.lockConflict();
                if (result.success() > 1 || result.reserved() != result.success() * HOLDING_QUANTITY) {
                    oversold++;
                }
            }
        } finally {
            pool.shutdownNow();
        }

        System.out.printf("10주 전량 매도 동시 %d건 × %d회: 성공 %d, 보유 부족 거절 %d, 락 충돌로 실패 %d, 초과 매도 %d회%n",
                THREADS, ROUND_COUNT, totalSuccess, totalInsufficient, totalLockConflict, oversold);
        assertThat(oversold).isZero();
    }

    @Test
    @DisplayName("10주로 1주 매도를 동시에 10번 넣어도 묶인 수량은 성공한 주문 수와 같다")
    void noLostUpdateOnReserve() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        int lostUpdate = 0;
        int totalSuccess = 0;
        int totalLockConflict = 0;
        try {
            for (int round = 0; round < ROUND_COUNT; round++) {
                RoundResult result = sellConcurrently(pool, 2_000L + round, 1);
                totalSuccess += result.success();
                totalLockConflict += result.lockConflict();
                if (result.reserved() != result.success()) {
                    lostUpdate++;
                }
            }
        } finally {
            pool.shutdownNow();
        }

        System.out.printf("1주 매도 동시 %d건 × %d회: 성공 %d / %d, 락 충돌로 실패 %d, 갱신 손실 %d회%n",
                THREADS, ROUND_COUNT, totalSuccess, THREADS * ROUND_COUNT, totalLockConflict, lostUpdate);
        assertThat(lostUpdate).isZero();
    }
}
