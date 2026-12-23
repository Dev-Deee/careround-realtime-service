package com.dayo.careround.realtimeservice.services;

import com.dayo.careround.realtimeservice.dto.AlertMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessagingTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Admins who were told about a level-2 alert are also told when it is acknowledged or resolved. */
class AdminFeedRoutingTest {

    private static final String ADMIN = "/topic/admin/alerts";
    private final UUID ward = UUID.randomUUID(), user = UUID.randomUUID();

    private AlertMessage message(String kind, UUID target, Integer level) {
        return new AlertMessage(1, kind, UUID.randomUUID(), "e", "TASK_OVERDUE", ward, UUID.randomUUID(), null, null, target,
                "HIGH", true, null, level);
    }

    @Test
    void aClosedLevelTwoAlertGoesToItsOwnTopicAndToTheAdmins() {
        for (String kind : new String[]{"ALERT_ACKNOWLEDGED", "ALERT_RESOLVED"}) {
            assertThat(AlertBroadcastService.destinationsFor(message(kind, null, 2))).containsExactly("/topic/wards/" + ward, ADMIN);
            assertThat(AlertBroadcastService.destinationsFor(message(kind, user, 2))).containsExactly("/topic/users/" + user, ADMIN);
        }
    }

    @Test
    void nothingElseReachesTheAdminsThatDidNotBefore() {
        for (Integer level : new Integer[]{null, 0, 1}) {
            assertThat(AlertBroadcastService.destinationsFor(message("ALERT_ACKNOWLEDGED", null, level))).containsExactly("/topic/wards/" + ward);
            assertThat(AlertBroadcastService.destinationsFor(message("ALERT_RESOLVED", user, level))).containsExactly("/topic/users/" + user);
        }
        assertThat(AlertBroadcastService.destinationsFor(message("ALERT_RAISED", null, 2))).containsExactly("/topic/wards/" + ward);
        assertThat(AlertBroadcastService.destinationsFor(message("ALERT_ESCALATED", null, 2))).containsExactly(ADMIN);
    }

    @Test
    void eachDestinationGetsTheMessageOnce() throws Exception {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        AlertMessage alert = message("ALERT_RESOLVED", null, 2);
        new AlertBroadcastService(template, new ObjectMapper()).broadcast(alert);
        verify(template).send(eq("/topic/wards/" + ward), any(Message.class));
        verify(template).send(eq(ADMIN), any(Message.class));
        verifyNoMoreInteractions(template);
    }
}
