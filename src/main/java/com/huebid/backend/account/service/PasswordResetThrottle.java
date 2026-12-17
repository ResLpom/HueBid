package com.huebid.backend.account.service;

import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Lightweight per-identifier throttling for a single-instance QA deployment.
 * For multi-instance production use a shared Redis/WAF quota as well. */
@Component
public class PasswordResetThrottle {
    private record Window(long startMs,int count) {}
    private final ConcurrentHashMap<String,Window> windows = new ConcurrentHashMap<>();
    public synchronized boolean accept(String identifier) {
        long now = Instant.now().toEpochMilli();
        if (windows.size()>10_000) windows.entrySet().removeIf(e->now-e.getValue().startMs()>900_000);
        Window old=windows.get(identifier);
        if(old==null||now-old.startMs()>=900_000){windows.put(identifier,new Window(now,1));return true;}
        if(old.count()>=5)return false;
        windows.put(identifier,new Window(old.startMs(),old.count()+1));
        return true;
    }
}
