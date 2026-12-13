package com.tutornet.socialgraph.adapter.in.messaging;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.socialgraph.application.port.in.ApplySocialGraphProjectionPort;
import com.tutornet.socialgraph.platform.persistence.inbox.InboxService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class SocialGraphProjectionConsumerTest {
    private static final UUID EVENT_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID FOLLOWER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID FOLLOWED = UUID.fromString("00000000-0000-0000-0000-000000000003");

    @Mock
    private InboxService inbox;

    @Mock
    private ApplySocialGraphProjectionPort projection;

    @Test
    void completesProjectionBeforeRecordingInboxCompletion() throws Exception {
        doAnswer(invocation -> {
                    Runnable action = invocation.getArgument(2);
                    action.run();
                    return true;
                })
                .when(inbox)
                .executeOnce(eq("social-graph-neo4j-projection-v1"), eq(EVENT_ID), any(Runnable.class));
        var consumer = new SocialGraphProjectionConsumer(new ObjectMapper(), inbox, projection);
        String event = """
                {"eventId":"%s","eventType":"social-graph.follow.created.v1","eventVersion":1,"payload":{"followerUserId":"%s","followedUserId":"%s"}}
                """.formatted(EVENT_ID, FOLLOWER, FOLLOWED);

        consumer.consume(event);

        var calls = inOrder(projection, inbox);
        calls.verify(projection).apply(EVENT_ID, "social-graph.follow.created.v1", FOLLOWER, FOLLOWED);
        calls.verify(inbox).executeOnce(eq("social-graph-neo4j-projection-v1"), eq(EVENT_ID), any(Runnable.class));
    }

    @Test
    void doesNotRecordInboxCompletionWhenProjectionFails() {
        doThrow(new IllegalStateException("Neo4j unavailable"))
                .when(projection)
                .apply(EVENT_ID, "social-graph.follow.created.v1", FOLLOWER, FOLLOWED);
        var consumer = new SocialGraphProjectionConsumer(new ObjectMapper(), inbox, projection);
        String event = """
                {"eventId":"%s","eventType":"social-graph.follow.created.v1","eventVersion":1,"payload":{"followerUserId":"%s","followedUserId":"%s"}}
                """
                .formatted(EVENT_ID, FOLLOWER, FOLLOWED);

        assertThatThrownBy(() -> consumer.consume(event)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(inbox);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{",
                "{\"eventId\":\"00000000-0000-0000-0000-000000000001\",\"eventType\":\"social-graph.follow.created.v1\",\"eventVersion\":2}",
                "{\"eventId\":\"00000000-0000-0000-0000-000000000001\",\"eventType\":\"unknown\",\"eventVersion\":1}"
            })
    void rejectsMalformedOrUnsupportedEventsBeforeInbox(String event) {
        var consumer = new SocialGraphProjectionConsumer(new ObjectMapper(), inbox, projection);

        assertThatThrownBy(() -> consumer.consume(event)).isInstanceOf(Exception.class);
        verifyNoInteractions(inbox, projection);
    }
}
