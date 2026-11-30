package com.sangyunpark99.tradeserver.quote.session;

import com.sangyunpark99.tradeserver.quote.tracking.QuoteLagTracker;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

@Component
@RequiredArgsConstructor
public class QuoteSessionListener {

    private static final String QUOTE_TOPIC_PREFIX = "/topic/quotes/";

    private final QuoteLagTracker quoteLagTracker;

    @EventListener
    public void onSubscribe(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String destination = accessor.getDestination();

        if(destination != null && destination.startsWith(QUOTE_TOPIC_PREFIX)) {
            quoteLagTracker.subscribed(accessor.getSessionId(), destination.substring(QUOTE_TOPIC_PREFIX.length()));
        }
    }

    @EventListener
    public void onDisConnect(SessionDisconnectEvent event) {
        quoteLagTracker.removed(event.getSessionId());
    }
}
