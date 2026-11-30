package com.sangyunpark99.tradeserver.quote.controller;

import com.sangyunpark99.tradeserver.quote.tracking.QuoteLagTracker;
import com.sangyunpark99.tradeserver.quote.dto.QuoteAckRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.stereotype.Controller;

@Slf4j
@Controller
@RequiredArgsConstructor
public class QuoteAckController {

    private final QuoteLagTracker quoteLagTracker;

    @MessageMapping("/quotes/ack")
    public void ack(QuoteAckRequest request, @Header("simpSessionId") String sessionId) {
        long epoch = request.epoch() == null ? 0 : request.epoch();
        quoteLagTracker.acked(sessionId, epoch, request.sequence());
        log.info("시세 수신 보고 세션={}, 번호={}, 지연={}ms", sessionId, request.sequence(), quoteLagTracker.lagMillis(sessionId));
    }
}
