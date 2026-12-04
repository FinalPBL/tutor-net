package com.tutornet.socialgraph.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.socialgraph.application.port.in.FollowServicePort;
import com.tutornet.socialgraph.application.port.in.SocialGraphQueryPort;
import com.tutornet.socialgraph.application.port.out.SocialGraphRepository;
import com.tutornet.socialgraph.application.usecase.SocialGraphQueryUseCase;
import com.tutornet.socialgraph.platform.security.CurrentActor;
import com.tutornet.socialgraph.platform.security.CurrentActorProvider;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

@ExtendWith(MockitoExtension.class)
class SocialGraphControllerTest {
    private static final UUID ACTOR_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID TARGET_ID = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Mock
    private FollowServicePort follows;

    @Mock
    private SocialGraphQueryPort queries;

    @Mock
    private CurrentActorProvider actors;

    @Mock
    private SocialGraphRepository repository;

    @Test
    void followUsesAuthenticatedActorAndReturnsStateChange() {
        when(actors.current()).thenReturn(new CurrentActor(ACTOR_ID.toString(), Set.of("ROLE_USER"), true));
        when(follows.follow(ACTOR_ID, TARGET_ID)).thenReturn(new FollowServicePort.FollowResult(true, false));
        var controller = new SocialGraphController(follows, queries, actors);

        var response = controller.follow(TARGET_ID);

        assertThat(response).isEqualTo(new SocialGraphController.FollowResponse(true, false));
        verify(follows).follow(ACTOR_ID, TARGET_ID);
    }

    @Test
    void rejectsNonUuidActorIdentity() {
        when(actors.current()).thenReturn(new CurrentActor("messaging-service", Set.of(), true));
        var controller = new SocialGraphController(follows, queries, actors);

        assertThatThrownBy(() -> controller.follow(TARGET_ID)).isInstanceOf(BadCredentialsException.class);
    }

    @Test
    void followingQueryUsesAuthenticatedActorAndPagination() {
        when(actors.current()).thenReturn(new CurrentActor(ACTOR_ID.toString(), Set.of("ROLE_USER"), true));
        when(queries.following(ACTOR_ID, 1, 10))
                .thenReturn(new SocialGraphQueryPort.UserPage(Set.of(TARGET_ID).stream().toList(), 1, 10, false));
        var controller = new SocialGraphController(follows, queries, actors);

        assertThat(controller.following(1, 10).items()).containsExactly(TARGET_ID);
    }

    @Test
    void invalidPaginationIsHttp400ProblemAtTheBoundary() throws Exception {
        when(actors.current()).thenReturn(new CurrentActor(ACTOR_ID.toString(), Set.of("ROLE_USER"), true));
        var controller = new SocialGraphController(follows, new SocialGraphQueryUseCase(repository), actors);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new SocialGraphExceptionHandler(
                        new com.tutornet.socialgraph.platform.web.error.ApiProblemFactory()))
                .build();

        for (String query : new String[] {"page=-1", "size=0", "size=101"}) {
            mvc.perform(get("/api/v1/me/following")
                            .queryParam(
                                    query.substring(0, query.indexOf('=')), query.substring(query.indexOf('=') + 1)))
                    .andExpect(status().isBadRequest())
                    .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                    .andExpect(jsonPath("$.code").value("INVALID_REQUEST_VALUE"));
        }
    }

    @Test
    void relationshipQueryAndWriteUrisMatchThePublishedContract() throws Exception {
        when(actors.current()).thenReturn(new CurrentActor(ACTOR_ID.toString(), Set.of("ROLE_USER"), true));
        var page = new SocialGraphQueryPort.UserPage(java.util.List.of(TARGET_ID), 0, 20, false);
        when(queries.followers(ACTOR_ID, 0, 20)).thenReturn(page);
        when(queries.following(ACTOR_ID, 0, 20)).thenReturn(page);
        when(queries.connections(ACTOR_ID, 0, 20)).thenReturn(page);
        when(follows.follow(ACTOR_ID, TARGET_ID))
                .thenReturn(new FollowServicePort.FollowResult(true, false));
        when(follows.unfollow(ACTOR_ID, TARGET_ID))
                .thenReturn(new FollowServicePort.FollowResult(true, false));
        var controller = new SocialGraphController(follows, queries, actors);
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller).build();

        for (String path : new String[] {"/api/v1/me/followers", "/api/v1/me/following", "/api/v1/me/connections"}) {
            mvc.perform(get(path))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0]").value(TARGET_ID.toString()));
        }
        mvc.perform(put("/api/v1/me/following/{userId}", TARGET_ID))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/me/following/{userId}", TARGET_ID))
                .andExpect(status().isOk());
    }
}
