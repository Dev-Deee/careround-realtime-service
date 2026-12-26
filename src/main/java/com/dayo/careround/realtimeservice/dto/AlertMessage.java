package com.dayo.careround.realtimeservice.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Message on the Redis alerts channel, published by notification-service (schemaVersion 1, additive only).
 * Ids only: no names, no clinical detail. This record is also what is pushed to STOMP clients, so a field
 * added upstream is not forwarded until it is added here.
 *
 * @param kind     ALERT_RAISED | ALERT_RESOLVED | ALERT_ACKNOWLEDGED | ALERT_ESCALATED | ALERT_ADMIN_ANSWERED | ALERT_REASSIGNED (kept as a string so a new kind is routed, not dropped)
 * @param alertId  Alert.publicId; null for the ward-wide ALERT_RESOLVED of an emergency
 * @param eventId  Kafka record key of the source event (Alert.sourceEventId)
 * @param wardId   ward publicId; null when the ward could not be resolved (routed to the admin topic)
 * @param targetUserId  the one staff member (user id = JWT sub) a targeted alert is for; null for ward alerts.
 *                      Targeted alerts go only to /topic/users/{targetUserId}.
 * @param severity      CRITICAL | HIGH | INFO (string, so a new value is forwarded, not dropped); null on older messages
 * @param requiresAck   whether the alert must be acknowledged; null on older messages
 * @param taskPublicId  the care task the alert is about; null otherwise
 * @param escalationLevel 0 original, 1 charge-nurse copy, 2 admins; null on older messages
 * @param escalatedAlertId on the one message that acknowledges or resolves an event the admins were told about: the
 *                      alertId of their ALERT_ESCALATED. Such a message goes to the admin topic as well. null otherwise
 */
public record AlertMessage(
        Integer schemaVersion,
        String kind,
        UUID alertId,
        String eventId,
        String type,
        UUID wardId,
        UUID patientId,
        Instant occurredAt,
        UUID acknowledgedBy,
        UUID targetUserId,
        String severity,
        Boolean requiresAck,
        UUID taskPublicId,
        Integer escalationLevel,
        UUID escalatedAlertId
) {}
