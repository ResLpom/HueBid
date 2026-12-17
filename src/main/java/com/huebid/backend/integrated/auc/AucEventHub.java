package com.huebid.backend.integrated.auc;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Per-auction Server-Sent Events hub.
 *
 * Public auction viewers can subscribe without signing in. Events contain only
 * public auction changes; bidder identity is returned separately in masked form.
 */
@Component
public class AucEventHub {
    private final ConcurrentHashMap<Long, CopyOnWriteArrayList<SseEmitter>> subscribers =
            new ConcurrentHashMap<>();

    public SseEmitter subscribe(long sessionId) {
        // 0L disables the servlet async timeout; heartbeat keeps proxies/connections alive.
        SseEmitter emitter = new SseEmitter(0L);
        var list = subscribers.computeIfAbsent(sessionId, ignored -> new CopyOnWriteArrayList<>());
        list.add(emitter);

        Runnable remove = () -> {
            list.remove(emitter);
            if (list.isEmpty()) subscribers.remove(sessionId, list);
        };
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(error -> remove.run());

        try {
            emitter.send(SseEmitter.event().name("CONNECTED")
                    .data(Map.of("maPhien", sessionId)));
        } catch (IOException error) {
            remove.run();
            emitter.completeWithError(error);
        }
        return emitter;
    }

    public void afterCommit(long sessionId, String kind, Object payload) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    publish(sessionId, kind, payload);
                }
            });
        } else {
            publish(sessionId, kind, payload);
        }
    }

    private void publish(long sessionId, String kind, Object payload) {
        List<SseEmitter> targets = subscribers.get(sessionId);
        if (targets == null || targets.isEmpty()) return;

        for (SseEmitter target : targets) {
            try {
                target.send(SseEmitter.event().name(kind).data(payload));
            } catch (Exception error) {
                targets.remove(target);
                target.completeWithError(error);
            }
        }
        if (targets.isEmpty()) subscribers.remove(sessionId, targets);
    }

    /**
     * A comment frame does not trigger a business event in the browser, but
     * prevents idle intermediaries (including reverse proxies) from closing SSE.
     */
    @Scheduled(fixedRate = 15000, initialDelay = 15000)
    public void heartbeat() {
        for (Map.Entry<Long, CopyOnWriteArrayList<SseEmitter>> entry : subscribers.entrySet()) {
            CopyOnWriteArrayList<SseEmitter> targets = entry.getValue();
            for (SseEmitter target : targets) {
                try {
                    target.send(SseEmitter.event().comment("keep-alive"));
                } catch (Exception error) {
                    targets.remove(target);
                    target.completeWithError(error);
                }
            }
            if (targets.isEmpty()) subscribers.remove(entry.getKey(), targets);
        }
    }
}
