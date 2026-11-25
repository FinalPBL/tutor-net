package com.tutornet.profile.platform.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.profile.platform.configuration.IdempotencyProperties;
import com.tutornet.profile.platform.security.CurrentActor;
import com.tutornet.profile.platform.security.CurrentActorProvider;
import com.tutornet.profile.platform.web.error.ApiProblemFactory;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.JacksonJsonHttpMessageConverter;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.core.StreamWriteFeature;
import tools.jackson.databind.json.JsonMapper;

@SpringJUnitConfig(IdempotencyMvcIntegrationTest.MvcTestConfiguration.class)
@org.springframework.test.context.web.WebAppConfiguration
class IdempotencyMvcIntegrationTest {
    @Autowired
    private WebApplicationContext context;

    @Autowired
    private IdempotencyFilter filter;

    @Autowired
    private IdempotencyStore store;

    @Autowired
    private MutationController controller;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).addFilters(filter).build();
    }

    @Test
    void jacksonJsonFlushRemainsReplayableAndMutationExecutesOnce() throws Exception {
        AtomicReference<IdempotencyStore.Claim> completed = new AtomicReference<>();
        when(store.claim(any(), any(), any()))
                .thenAnswer(invocation -> completed.get() == null
                        ? new IdempotencyStore.Claim(IdempotencyStore.Status.ACQUIRED, null, null, null)
                        : completed.get());
        doAnswer(invocation -> {
                    completed.set(new IdempotencyStore.Claim(
                            IdempotencyStore.Status.REPLAY,
                            invocation.getArgument(2, Integer.class),
                            invocation.getArgument(3, String.class),
                            invocation.getArgument(4, String.class)));
                    return true;
                })
                .when(store)
                .complete(any(), any(), any(Integer.class), any(), any());

        mockMvc.perform(post("/test/idempotent-json")
                        .header("Idempotency-Key", "mvc-json-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.mutationCount").value(1));

        mockMvc.perform(post("/test/idempotent-json")
                        .header("Idempotency-Key", "mvc-json-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isCreated())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.mutationCount").value(1));

        assertThat(controller.mutationCount()).isEqualTo(1);
        assertThat(completed.get()).isNotNull();
        verify(store).complete(any(), any(), any(Integer.class), any(), any());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    static class MvcTestConfiguration implements WebMvcConfigurer {
        private final JsonMapper mapper = JsonMapper.builder()
                .enable(StreamWriteFeature.FLUSH_PASSED_TO_STREAM)
                .findAndAddModules()
                .build();

        @Override
        public void configureMessageConverters(List<HttpMessageConverter<?>> converters) {
            converters.add(new JacksonJsonHttpMessageConverter(mapper));
        }

        @Bean
        JsonMapper objectMapper() {
            return mapper;
        }

        @Bean
        IdempotencyStore idempotencyStore() {
            return mock(IdempotencyStore.class);
        }

        @Bean
        IdempotencyFilter idempotencyFilter(
                IdempotencyStore store, JsonMapper mapper, List<HandlerMapping> handlerMappings) {
            CurrentActorProvider actors = () -> new CurrentActor("actor-1", Set.of("ROLE_USER"), true);
            return new IdempotencyFilter(
                    store,
                    new IdempotencySupport(),
                    actors,
                    new IdempotencyProperties(true, Duration.ofHours(1), 1024, 1024),
                    new ApiProblemFactory(),
                    mapper,
                    handlerMappings);
        }

        @Bean
        MutationController mutationController() {
            return new MutationController();
        }
    }

    @RestController
    static class MutationController {
        private final AtomicInteger mutations = new AtomicInteger();

        @PostMapping(path = "/test/idempotent-json", produces = MediaType.APPLICATION_JSON_VALUE)
        @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
        @IdempotentOperation("test-json-mutation")
        MutationResult mutate() {
            return new MutationResult(mutations.incrementAndGet());
        }

        int mutationCount() {
            return mutations.get();
        }
    }

    record MutationResult(int mutationCount) {}
}
