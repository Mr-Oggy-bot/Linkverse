package com.linkverse.analytics;

import com.linkverse.caching.LinkCache;
import com.linkverse.exceptions.ApiException;

import jakarta.annotation.PreDestroy;

import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.*;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@Component
@EnableScheduling
public class TrafficHub {
    public record Traffic(
            UUID owner,
            UUID linkId,
            String code,
            String device,
            String browser,
            String country,
            boolean cacheHit,
            long latencyNanos,
            Instant timestamp,
            boolean synthetic,
            List<String> stages) {}

    public record Changed(String code) {}

    private final LinkCache cache;
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> subscribers =
            new ConcurrentHashMap<>();
    private final ConcurrentLinkedDeque<Traffic> traces = new ConcurrentLinkedDeque<>();
    private final ThreadPoolExecutor events =
            new ThreadPoolExecutor(
                    1,
                    1,
                    0,
                    TimeUnit.SECONDS,
                    new ArrayBlockingQueue<>(100),
                    r -> {
                        Thread t = new Thread(r, "traffic-delivery");
                        t.setDaemon(true);
                        return t;
                    },
                    new ThreadPoolExecutor.DiscardPolicy());

    public TrafficHub(LinkCache cache) {
        this.cache = cache;
    }

    public synchronized SseEmitter subscribe(UUID owner) {
        if (subscribers.values().stream().mapToInt(List::size).sum() >= 100)
            throw ApiException.bad("Live stream capacity reached");
        var list = subscribers.computeIfAbsent(owner, k -> new CopyOnWriteArrayList<>());
        if (list.size() >= 5) throw ApiException.bad("At most five live streams per user");
        SseEmitter emitter = new SseEmitter(1800000L);
        list.add(emitter);
        Runnable remove =
                () -> {
                    synchronized (this) {
                        list.remove(emitter);
                        if (list.isEmpty()) subscribers.remove(owner, list);
                    }
                };
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(e -> remove.run());
        try {
            emitter.send(
                    SseEmitter.event()
                            .name("connected")
                            .data(Map.of("timestamp", Instant.now(), "synthetic", false)));
        } catch (IOException e) {
            remove.run();
        }
        return emitter;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void changed(Changed event) {
        cache.invalidate(event.code());
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void click(Traffic traffic) {
        cache.incrementClicks(traffic.linkId());
        traces.addFirst(traffic);
        while (traces.size() > 1000) traces.pollLast();
        events.execute(() -> send(traffic.owner(), "click", traffic));
    }

    public List<Traffic> traces(UUID owner) {
        return traces.stream().filter(t -> t.owner().equals(owner)).limit(100).toList();
    }

    private void send(UUID owner, String event, Object data) {
        var list = subscribers.get(owner);
        if (list == null) return;
        for (SseEmitter emitter : list)
            try {
                emitter.send(SseEmitter.event().name(event).data(data));
            } catch (Exception e) {
                list.remove(emitter);
                emitter.complete();
            }
    }

    @Scheduled(fixedDelay = 20000)
    public void heartbeat() {
        events.execute(
                () ->
                        subscribers
                                .keySet()
                                .forEach(
                                        owner ->
                                                send(
                                                        owner,
                                                        "heartbeat",
                                                        Map.of("timestamp", Instant.now()))));
    }

    @EventListener(org.springframework.context.event.ContextClosedEvent.class)
    public void completeStreams() {
        subscribers.values().forEach(list -> list.forEach(SseEmitter::complete));
    }

    @PreDestroy
    public void close() {
        events.shutdownNow();
        completeStreams();
    }
}
