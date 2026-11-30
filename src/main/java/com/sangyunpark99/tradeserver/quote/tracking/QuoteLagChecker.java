package com.sangyunpark99.tradeserver.quote.tracking;

import com.sangyunpark99.tradeserver.quote.session.QuoteSessionRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class QuoteLagChecker {

    private static final long LAG_LIMIT_MILLIS = 5_000;
    private static final long KEEP_MILLIS = 60_000;

    private final QuoteLagTracker quoteLagTracker;
    private final QuoteSessionRegistry quoteSessionRegistry;

    private ScheduledExecutorService executor;

    @PostConstruct
    public void start() {
        executor = Executors.newSingleThreadScheduledExecutor(r -> new Thread(r, "quote-lag"));
        executor.scheduleWithFixedDelay(this::check, 1, 1, TimeUnit.SECONDS);
    }

    @PreDestroy
    public void stop() {
        executor.shutdownNow();
    }


    private void check() {
        try {
            for(String sessionId: quoteLagTracker.laggingSessions(LAG_LIMIT_MILLIS)) {
                quoteSessionRegistry.find(sessionId).ifPresent(this::close);
            }
            quoteLagTracker.pruneOlderThan(KEEP_MILLIS);
        } catch (Exception e) {
            log.error("시세 지연 검사 실패", e);
        }
    }

    private void close(WebSocketSession session) {
        log.warn("시세를 읽지 않는 세션 종료 세션={} 지연={}ms", session.getId(), quoteLagTracker.lagMillis(session.getId()));
        try {
            session.close(CloseStatus.POLICY_VIOLATION);
        } catch (IOException e) {
            log.warn("세션 종료 실패 세션={}", session.getId());
        }
    }
}
