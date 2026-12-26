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
    private final UUID ward = UUID.randomUUID(), user = UUID.randomUUID(), lead = UUID.randomUUID();

    private AlertMessage message(String kind, UUID target, UUID escalated) {
        return new AlertMessage(1, kind, UUID.randomUUID(), "e", "TASK_OVERDUE", ward, UUID.randomUUID(), null, null, target,
                "HIGH", true, null, 2, escalated);
    }

    @Test
    void aClosedLevelTwoAlertGoesToItsOwnTopicAndToTheAdmins() {
        for (String kind : new String[]{"ALERT_ACKNOWLEDGED", "ALERT_RESOLVED", "ALERT_ADMIN_ANSWERED"}) {
            assertThat(AlertBroadcastService.destinationsFor(message(kind, null, lead))).containsExactly("/topic/wards/" + ward, ADMIN);
            assertThat(AlertBroadcastService.destinationsFor(message(kind, user, lead))).containsExactly("/topic/users/" + user, ADMIN);
        }
    }

    @Test
    void nothingElseReachesTheAdminsThatDidNotBefore() {
        {
            assertThat(AlertBroadcastService.destinationsFor(message("ALERT_ACKNOWLEDGED", null, null))).containsExactly("/topic/wards/" + ward);
            assertThat(AlertBroadcastService.destinationsFor(message("ALERT_RESOLVED", user, null))).containsExactly("/topic/users/" + user);
        }
        assertThat(AlertBroadcastService.destinationsFor(message("ALERT_RAISED", null, lead))).containsExactly("/topic/wards/" + ward);
        assertThat(AlertBroadcastService.destinationsFor(message("ALERT_ESCALATED", null, lead))).containsExactly(ADMIN);
    }

    @Test
    void eachDestinationGetsTheMessageOnce() throws Exception {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        AlertMessage alert = message("ALERT_RESOLVED", null, lead);
        new AlertBroadcastService(template, new ObjectMapper()).broadcast(alert);
        verify(template).send(eq("/topic/wards/" + ward), any(Message.class));
        verify(template).send(eq(ADMIN), any(Message.class));
        verifyNoMoreInteractions(template);
    }
}
