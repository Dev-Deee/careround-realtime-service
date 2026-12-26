package com.dayo.careround.realtimeservice.services;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/** An account that is switched off loses its open connection within seconds, and nobody else does. */
@SuppressWarnings("unchecked")
class EndedSessionsTest {

    private final StringRedisTemplate redis = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = mock(ValueOperations.class);
    private final SessionExpiryService sessions = mock(SessionExpiryService.class);
    private final EndedSessions ended = new EndedSessions(redis, sessions);
    private final UUID leaver = UUID.randomUUID(), other = UUID.randomUUID();
    private final Instant issued = Instant.ofEpochSecond(1_000);

    @BeforeEach
    void setUp() {
        when(redis.opsForValue()).thenReturn(values);
        ended.register("leaver", leaver, issued);
        ended.register("other", other, issued);
    }

    @Test
    void onlyTheSwitchedOffPersonIsDisconnectedAndOnlyOnce() {
        when(values.multiGet(anyCollection())).thenAnswer(i -> i.<Collection<String>>getArgument(0).stream()
                .map(k -> k.endsWith(leaver.toString()) ? "off" : null).toList());
        ended.closeEnded();
        ended.closeEnded();
        verify(sessions, times(1)).close("leaver", EndedSessions.REASON);
        verify(sessions, never()).close(eq("other"), any());
    }

    @Test
    void aNewPasswordEndsOnlyOlderTokens() {
        assertThat(EndedSessions.ends("1001", issued)).isTrue();
        assertThat(EndedSessions.ends("1000", issued)).isFalse();
        assertThat(EndedSessions.ends(null, issued)).isFalse();
        assertThat(EndedSessions.ends("nonsense", issued)).isFalse();
    }

    @Test
    void withoutRedisNobodyIsCutOff() {
        when(values.multiGet(anyCollection())).thenThrow(new QueryTimeoutException("down"));
        when(values.get(anyString())).thenThrow(new QueryTimeoutException("down"));
        ended.closeEnded();
        assertThat(ended.isEnded(leaver, issued)).isFalse();
        verifyNoInteractions(sessions);
    }

    private static <T> T eq(T value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}
