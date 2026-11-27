package com.tutornet.socialgraph.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import com.tutornet.socialgraph.platform.security.CurrentActor;
import com.tutornet.socialgraph.platform.security.CurrentActorProvider;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;

@ExtendWith(MockitoExtension.class)
class SocialGraphControllerTest {
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID TARGET_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Mock
    private FollowServicePort follows;

    @Mock
    private CurrentActorProvider actors;

    @Test
    void followUsesAuthenticatedActorAndReturnsStateChange() {
        when(actors.current()).thenReturn(new CurrentActor(ACTOR_ID.toString(), Set.of("ROLE_USER"), true));
        when(follows.follow(ACTOR_ID, TARGET_ID)).thenReturn(new FollowServicePort.FollowResult(true, false));
        var controller = new SocialGraphController(follows, actors);

        var response = controller.follow(TARGET_ID);

        assertThat(response).isEqualTo(new SocialGraphController.FollowResponse(true, false));
        verify(follows).follow(ACTOR_ID, TARGET_ID);
    }

    @Test
    void rejectsNonUuidActorIdentity() {
        when(actors.current()).thenReturn(new CurrentActor("messaging-service", Set.of(), true));
        var controller = new SocialGraphController(follows, actors);

        assertThatThrownBy(() -> controller.follow(TARGET_ID)).isInstanceOf(BadCredentialsException.class);
    }
}
