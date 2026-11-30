package com.sangyunpark99.tradeserver.quote.tracking;

import com.sangyunpark99.tradeserver.quote.dto.Quote;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentSkipListMap;

@Slf4j
@Component
public class QuoteLagTracker {

    private final Map<String, Long> latestSequences = new ConcurrentHashMap<>();
    private final Map<String, Subscriber> subscribers = new ConcurrentHashMap<>();
    private final Map<String, NavigableMap<Long, Long>> publishedAt = new ConcurrentHashMap<>();
    private long currentEpoch = 0;

    public synchronized boolean published(Quote quote) {

        long epoch = quote.epoch() == null ? 0 : quote.epoch();

        if(epoch < currentEpoch) {
            return false;
        }

        if(epoch > currentEpoch) {
            startNewEpoch(epoch);
        }

        latestSequences.merge(quote.symbol(), quote.sequence(), Math::max);
        publishedAt.computeIfAbsent(quote.symbol(), k -> new ConcurrentSkipListMap<>())
                .put(quote.sequence(), System.currentTimeMillis());

        return true;
    }

    private void startNewEpoch(long epoch) {
        log.info("시세 회차 변경 {} → {}, 지연 기록 초기화", currentEpoch, epoch);
        currentEpoch = epoch;
        latestSequences.clear();
        publishedAt.clear();
        subscribers.replaceAll((id, s) -> new Subscriber(s.symbol, 0));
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

    public synchronized void subscribed(String sessionId, String symbol) {
        long start = latestSequences.getOrDefault(symbol, 0L);
        subscribers.put(sessionId, new Subscriber(symbol, start));
    }

    public synchronized void acked(String sessionId, long epoch, long sequence) {
        if(epoch != currentEpoch) {
            return;
        }
        subscribers.computeIfPresent(sessionId, (id, s) -> new Subscriber(s.symbol, Math.max(s.ackedSequence, sequence)));
    }

    public void removed(String sessionId) {
        subscribers.remove(sessionId);
    }

    private record Subscriber(String symbol, long ackedSequence) {

    }
}
