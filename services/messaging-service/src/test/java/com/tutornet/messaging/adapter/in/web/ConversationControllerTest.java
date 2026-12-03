package com.tutornet.messaging.adapter.in.web;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.tutornet.messaging.application.port.in.ConversationServicePort;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.DomainException;
import com.tutornet.messaging.platform.web.error.ApiProblemFactory;
import com.tutornet.messaging.platform.web.error.GlobalExceptionHandler;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

class ConversationControllerTest {

    private static final UUID SENDER = UUID.fromString("6ca1e00d-5edb-47dc-9cc7-927cccf17e64");
    private static final UUID CONVERSATION = UUID.fromString("b8c913d6-44d1-4c10-b4a4-7d6d7984b33b");
    private static final UUID MESSAGE = UUID.fromString("b26db5dc-1133-4b7c-bcea-92d0e49e44b2");

    private final ConversationServicePort service = mock(ConversationServicePort.class);
    private final CurrentUser currentUser = mock(CurrentUser.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        when(currentUser.id()).thenReturn(SENDER);
        var validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mvc = MockMvcBuilders.standaloneSetup(new ConversationController(service, currentUser))
                .setControllerAdvice(
                        new MessagingExceptionHandler(new ApiProblemFactory()),
                        new GlobalExceptionHandler(new ApiProblemFactory()))
                .setValidator(validator)
                .build();
    }

    @Test
    void returnsCreatedForANewMessageWithoutEchoingText() throws Exception {
        when(service.send(SENDER, CONVERSATION, MESSAGE, "private body"))
                .thenReturn(new ConversationServicePort.Sent(message("private body"), true));

        mvc.perform(sendRequest("private body"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messageId").value(MESSAGE.toString()))
                .andExpect(jsonPath("$.conversationId").value(CONVERSATION.toString()))
                .andExpect(jsonPath("$.senderUserId").value(SENDER.toString()))
                .andExpect(jsonPath("$.sentAt").value("2026-12-04T00:00:00Z"))
                .andExpect(jsonPath("$.text").doesNotExist());

        verify(service).send(SENDER, CONVERSATION, MESSAGE, "private body");
    }

    @Test
    void returnsOkForAnIdenticalRetryWithoutEchoingText() throws Exception {
        when(service.send(SENDER, CONVERSATION, MESSAGE, "private body"))
                .thenReturn(new ConversationServicePort.Sent(message("private body"), false));

        mvc.perform(sendRequest("private body"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messageId").value(MESSAGE.toString()))
                .andExpect(jsonPath("$.text").doesNotExist());
    }

    @Test
    void rejectsBlankMessageText() throws Exception {
        mvc.perform(sendRequest("   "))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void returnsConflictWhenMessageIdIsReusedWithDifferentText() throws Exception {
        when(service.send(SENDER, CONVERSATION, MESSAGE, "private body"))
                .thenThrow(DomainException.conflict("messageId", "messageId is already used with different content"));

        mvc.perform(sendRequest("private body"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder sendRequest(String text) {
        return post("/api/v1/conversations/{conversationId}/messages", CONVERSATION)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"messageId":"%s","text":"%s"}
                        """.formatted(MESSAGE, text));
    }

    private static ChatMessage message(String text) {
        return new ChatMessage(MESSAGE, CONVERSATION, SENDER, text, Instant.parse("2026-12-04T00:00:00Z"));
    }
}
