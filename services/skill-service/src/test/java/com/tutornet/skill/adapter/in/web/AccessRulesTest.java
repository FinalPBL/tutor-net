package com.tutornet.skill.adapter.in.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.tutornet.skill.application.port.in.SubjectServicePort;
import com.tutornet.skill.application.port.in.TutorCapabilityServicePort;
import com.tutornet.skill.domain.Subject;
import com.tutornet.skill.domain.TutorCapability;
import com.tutornet.skill.platform.configuration.SecurityProperties;
import com.tutornet.skill.platform.security.RestAccessDeniedHandler;
import com.tutornet.skill.platform.security.RestAuthenticationEntryPoint;
import com.tutornet.skill.platform.security.RestSecurityErrorWriter;
import com.tutornet.skill.platform.security.SecurityConfiguration;
import com.tutornet.skill.platform.web.error.ApiProblemFactory;
import com.tutornet.skill.platform.web.error.GlobalExceptionHandler;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

/** Runs in JWT mode with real tokens decoded by a mocked JwtDecoder, so the roles-claim mapping is exercised. */
@SpringBootTest(
        classes = {
            SecurityConfiguration.class,
            RestAuthenticationEntryPoint.class,
            RestAccessDeniedHandler.class,
            RestSecurityErrorWriter.class,
            ApiProblemFactory.class,
            GlobalExceptionHandler.class,
            SubjectController.class,
            TutorCapabilityController.class,
            AccessRulesTest.TestConfig.class
        },
        properties = {"platform.security.mode=JWT", "platform.security.jwt-issuer-uri=http://localhost/issuer"})
class AccessRulesTest {

    private static final String CREATE_SUBJECT = "{\"code\":\"MATH\",\"name\":\"Mathematics\"}";
    private static final String DECLARE_SKILLS = "{\"skillIds\":[]}";

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @MockitoBean
    private SubjectServicePort subjectService;

    @MockitoBean
    private TutorCapabilityServicePort capabilityService;

    @TestConfiguration
    @EnableWebMvc
    @EnableWebSecurity
    @EnableConfigurationProperties(SecurityProperties.class)
    static class TestConfig {
        @Bean
        @SuppressWarnings("removal")
        public ObjectMapper objectMapper() {
            return org.springframework.http.converter.json.Jackson2ObjectMapperBuilder.json()
                    .build();
        }
    }

    @Autowired
    private WebApplicationContext context;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(springSecurity())
                .build();
    }

    private String token(UUID userId, String... roles) {
        String value = "token-" + userId;
        when(jwtDecoder.decode(value))
                .thenReturn(Jwt.withTokenValue(value)
                        .header("alg", "none")
                        .subject(userId.toString())
                        .claim("roles", List.of(roles))
                        .build());
        return "Bearer " + value;
    }

    @Test
    void adminCanCreateSubject() throws Exception {
        when(subjectService.createSubject(anyString(), anyString(), any()))
                .thenReturn(Subject.create(UUID.randomUUID(), "MATH", "Mathematics", null, Instant.now()));

        mockMvc.perform(post("/api/v1/subjects")
                        .header(HttpHeaders.AUTHORIZATION, token(UUID.randomUUID(), "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_SUBJECT))
                .andExpect(status().isCreated());
    }

    @Test
    void nonAdminCannotCreateSubject() throws Exception {
        mockMvc.perform(post("/api/v1/subjects")
                        .header(HttpHeaders.AUTHORIZATION, token(UUID.randomUUID(), "LEARNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_SUBJECT))
                .andExpect(status().isForbidden());
        verify(subjectService, never()).createSubject(anyString(), anyString(), any());
    }

    @Test
    void tutorCanDeclareOwnSkills() throws Exception {
        UUID tutorId = UUID.randomUUID();
        when(capabilityService.declareSkills(any(), any()))
                .thenReturn(TutorCapability.createEmpty(tutorId, Instant.now()));

        mockMvc.perform(put("/api/v1/tutors/" + tutorId + "/skills")
                        .header(HttpHeaders.AUTHORIZATION, token(tutorId, "TUTOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DECLARE_SKILLS))
                .andExpect(status().isOk());
    }

    @Test
    void learnerCannotDeclareOwnSkills() throws Exception {
        UUID learnerId = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/tutors/" + learnerId + "/skills")
                        .header(HttpHeaders.AUTHORIZATION, token(learnerId, "LEARNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DECLARE_SKILLS))
                .andExpect(status().isForbidden());
        verify(capabilityService, never()).declareSkills(any(), any());
    }

    @Test
    void adminCanDeclareTutorSkillsWithoutOwnership() throws Exception {
        UUID tutorId = UUID.randomUUID();
        when(capabilityService.declareSkills(any(), any()))
                .thenReturn(TutorCapability.createEmpty(tutorId, Instant.now()));

        mockMvc.perform(put("/api/v1/tutors/" + tutorId + "/skills")
                        .header(HttpHeaders.AUTHORIZATION, token(tutorId, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DECLARE_SKILLS))
                .andExpect(status().isOk());
    }

    @Test
    void unauthenticatedUserCannotDeclareSkills() throws Exception {
        UUID tutorId = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/tutors/" + tutorId + "/skills")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DECLARE_SKILLS))
                .andExpect(status().isUnauthorized());
        verify(capabilityService, never()).declareSkills(any(), any());
    }

    @Test
    void invalidTokenCannotDeclareSkills() throws Exception {
        String value = "invalid-token";
        when(jwtDecoder.decode(value))
                .thenThrow(new org.springframework.security.oauth2.jwt.JwtValidationException(
                        "invalid", List.of(new org.springframework.security.oauth2.core.OAuth2Error("invalid_token"))));
        UUID tutorId = UUID.randomUUID();

        mockMvc.perform(put("/api/v1/tutors/" + tutorId + "/skills")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + value)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DECLARE_SKILLS))
                .andExpect(status().isUnauthorized());
        verify(capabilityService, never()).declareSkills(any(), any());
    }

    @Test
    void userCannotDeclareAnotherTutorsSkills() throws Exception {
        UUID owner = UUID.randomUUID();
        mockMvc.perform(put("/api/v1/tutors/" + UUID.randomUUID() + "/skills")
                        .header(HttpHeaders.AUTHORIZATION, token(owner, "TUTOR"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DECLARE_SKILLS))
                .andExpect(status().isForbidden());
        verify(capabilityService, never()).declareSkills(any(), any());
    }

    @Test
    void userCannotDeclareAnotherTutorsTeachingPairs() throws Exception {
        mockMvc.perform(put("/api/v1/tutors/" + UUID.randomUUID() + "/teaching-pairs")
                        .header(HttpHeaders.AUTHORIZATION, token(UUID.randomUUID(), "LEARNER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"teachingPairs\":[]}"))
                .andExpect(status().isForbidden());
        verify(capabilityService, never()).declareTeachingPairs(any(), any());
    }

    @Test
    void anyoneSignedInCanReadATutorsCapability() throws Exception {
        UUID tutorId = UUID.randomUUID();
        when(capabilityService.getCapabilityByTutor(tutorId))
                .thenReturn(TutorCapability.createEmpty(tutorId, Instant.now()));

        mockMvc.perform(get("/api/v1/tutors/" + tutorId + "/capability")
                        .header(HttpHeaders.AUTHORIZATION, token(UUID.randomUUID(), "LEARNER")))
                .andExpect(status().isOk());
    }

    @Test
    void anySignedInUserCanReadSubjects() throws Exception {
        when(subjectService.getSubjects(false, 0, 20)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/subjects").header(HttpHeaders.AUTHORIZATION, token(UUID.randomUUID(), "LEARNER")))
                .andExpect(status().isOk());
    }
}
