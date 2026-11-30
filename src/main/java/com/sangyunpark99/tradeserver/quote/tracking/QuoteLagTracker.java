package com.sangyunpark99.tradeserver.quote.tracking;

import com.sangyunpark99.tradeserver.quote.dto.Quote;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;

@Component
public class QuoteLagTracker {

    private final Map<String, Long> latestSequences = new ConcurrentHashMap<>();
    private final Map<String, Subscriber> subscribers = new ConcurrentHashMap<>();
    private final Map<String, NavigableMap<Long, Long>> publishedAt = new ConcurrentHashMap<>();

    public void published(Quote quote) {
        latestSequences.merge(quote.symbol(), quote.sequence(), Math::max);
        publishedAt.computeIfAbsent(quote.symbol(), k -> new ConcurrentSkipListMap<>())
                .put(quote.sequence(), System.currentTimeMillis());
    }

    public long lagMillis(String sessionId) {
        Subscriber subscriber = subscribers.get(sessionId);
        if(subscriber == null) return 0;

        NavigableMap<Long, Long> times = publishedAt.get(subscriber.symbol());
        if(times == null) return 0;

        Map.Entry<Long, Long> oldestUnacked = times.higherEntry(subscriber.ackedSequence());
        return oldestUnacked == null ? 0 : System.currentTimeMillis() - oldestUnacked.getValue();
    }

    public List<String> laggingSessions(long limitMillis) {
        return subscribers.keySet().stream()
                .filter(id -> lagMillis(id) > limitMillis)
                .toList();
    }

    public void pruneOlderThan(long millis) {
        long cutoff = System.currentTimeMillis() - millis;
        publishedAt.values().forEach(times -> times.headMap(oldestKeyAfter(times, cutoff)).clear());
    }

    private long oldestKeyAfter(NavigableMap<Long, Long> times, long cutoff) {
        return times.entrySet().stream()
                .filter(e -> e.getValue() >= cutoff)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(Long.MAX_VALUE);
    }

    public void subscribed(String sessionId, String symbol) {
        long start = latestSequences.getOrDefault(symbol, 0L);
        subscribers.put(sessionId, new Subscriber(symbol, start));
    }

    public void acked(String sessionId, long sequence) {
        subscribers.computeIfPresent(sessionId, (id, s) -> new Subscriber(s.symbol, Math.max(s.ackedSequence, sequence)));
    }

    public void removed(String sessionId) {
        subscribers.remove(sessionId);
    }

    public long lag(String sessionId) {
        Subscriber s = subscribers.get(sessionId);
        if (s == null) return 0;
        return latestSequences.getOrDefault(s.symbol(), 0L) - s.ackedSequence();
    }

    private record Subscriber(String symbol, long ackedSequence) {

    }
}
