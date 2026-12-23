package com.dayo.careround.realtimeservice.services;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import com.dayo.careround.realtimeservice.dto.AlertMessage;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Service;
import org.springframework.util.MimeTypeUtils;

@Slf4j
@Service
@RequiredArgsConstructor
public class AlertBroadcastService {

    public static final String WARD_TOPIC_PREFIX = "/topic/wards/";
    public static final String ADMIN_ALERTS_TOPIC = "/topic/admin/alerts";
    public static final String USER_TOPIC_PREFIX = "/topic/users/";
    public static final String ALERT_ESCALATED = "ALERT_ESCALATED";

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    // Targeted alerts go only to their recipient's personal topic. Ward alerts go to that ward's topic; alerts whose
    // ward could not be resolved go to admins.
    // ALERT_ESCALATED is for the admins whatever ward or person the alert was for.
    public static String destinationFor(AlertMessage alert) {
        if (ALERT_ESCALATED.equals(alert.kind())) return ADMIN_ALERTS_TOPIC;
        if (alert.targetUserId() != null) return USER_TOPIC_PREFIX + alert.targetUserId();
        return alert.wardId() != null ? WARD_TOPIC_PREFIX + alert.wardId() : ADMIN_ALERTS_TOPIC;
    }

    // Where the alert was going before, plus the admins when one that had reached them (level 2) is acknowledged or
    // resolved: they were told it was open, so they are told it no longer is.
    public static Set<String> destinationsFor(AlertMessage alert) {
        Set<String> destinations = new LinkedHashSet<>(List.of(destinationFor(alert)));
        boolean closed = "ALERT_ACKNOWLEDGED".equals(alert.kind()) || "ALERT_RESOLVED".equals(alert.kind());
        if (closed && alert.escalationLevel() != null && alert.escalationLevel() == 2) destinations.add(ADMIN_ALERTS_TOPIC);
        return destinations;
    }

    public void broadcast(AlertMessage alert) throws JsonProcessingException {
        byte[] body = objectMapper.writeValueAsBytes(alert);
        for (String destination : destinationsFor(alert)) {
            SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create();
            headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
            headers.setLeaveMutable(true);
            messagingTemplate.send(destination, MessageBuilder.createMessage(body, headers.getMessageHeaders()));
            log.info("Pushed {} eventId={} to {}", alert.kind(), alert.eventId(), destination);
        }
    }
}
