package com.dayo.careround.realtimeservice.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Closes the connections of someone whose account was switched off, or who chose a new password. auth-service writes
 * careround:session-end:{userId}: "off" refuses every token, a number those issued before that second. Without Redis nobody
 * is cut off: the token's own end still counts.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EndedSessions {

    public static final String REASON = "This session was ended: log in again";
    private static final String KEY = "careround:session-end:";

    private record Session(UUID userId, Instant issuedAt) {}

    private final Map<String, Session> open = new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final SessionExpiryService sessions;

    public void register(String sessionId, UUID userId, Instant issuedAt) {
        open.put(sessionId, new Session(userId, issuedAt));
    }

    public boolean isEnded(UUID userId, Instant issuedAt) {
        try {
            return ends(redis.opsForValue().get(KEY + userId), issuedAt);
        } catch (DataAccessException e) {
            log.warn("Could not check whether the session was ended: {}", e.toString());
            return false;
        }
    }

    static boolean ends(String value, Instant issuedAt) {
        if (value == null) return false;
        if (value.equals("off")) return true;
        try {
            return issuedAt == null || issuedAt.getEpochSecond() < Long.parseLong(value);
        } catch (NumberFormatException e) {
            return false;
        }
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        open.remove(event.getSessionId());
    }

    @Scheduled(fixedDelayString = "${app.realtime.ended-sweep-ms:5000}")
    public void closeEnded() {
        List<Map.Entry<String, Session>> now = List.copyOf(open.entrySet());
        if (now.isEmpty()) return;
        List<String> values;
        try {
            values = redis.opsForValue().multiGet(now.stream().map(e -> KEY + e.getValue().userId()).toList());
        } catch (DataAccessException e) {
            log.warn("Could not check for ended sessions: {}", e.toString());
            return;
        }
        for (int i = 0; values != null && i < now.size(); i++) {
            if (ends(values.get(i), now.get(i).getValue().issuedAt()) && open.remove(now.get(i).getKey(), now.get(i).getValue())) {
                sessions.close(now.get(i).getKey(), REASON);
            }
        }
    }
}
