package com.tutornet.aimatching.application.port.in;

import java.util.Objects;
import java.util.UUID;

public sealed interface AssistantTutorRequest
        permits AssistantTutorRequest.QuestionRequest, AssistantTutorRequest.CriteriaRequest {
    int DEFAULT_LIMIT = 20;
    int MIN_LIMIT = 1;
    int MAX_LIMIT = 50;
    int MAX_QUESTION_LENGTH = 1000;

    AssistantMode mode();

    int limit();

    record QuestionRequest(
            UUID selectedOpportunityId,
            String question,
            boolean externalProviderConsent,
            boolean useSelectedCriteriaOnly,
            int limit)
            implements AssistantTutorRequest {
        public QuestionRequest {
            Objects.requireNonNull(selectedOpportunityId, "selectedOpportunityId must not be null");
            if (question != null && question.length() > MAX_QUESTION_LENGTH) {
                throw new IllegalArgumentException("question exceeds maximum length of " + MAX_QUESTION_LENGTH);
            }
            if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
                throw new IllegalArgumentException("limit must be between " + MIN_LIMIT + " and " + MAX_LIMIT);
            }
        }

        public QuestionRequest(UUID selectedOpportunityId, String question, boolean externalProviderConsent) {
            this(selectedOpportunityId, question, externalProviderConsent, false, DEFAULT_LIMIT);
        }

        public QuestionRequest(
                UUID selectedOpportunityId, String question, boolean externalProviderConsent, Integer limit) {
            this(
                    selectedOpportunityId,
                    question,
                    externalProviderConsent,
                    false,
                    limit == null ? DEFAULT_LIMIT : limit);
        }

        public static QuestionRequest usingSelectedCriteriaOnly(UUID selectedOpportunityId, Integer limit) {
            return new QuestionRequest(selectedOpportunityId, "", false, true, limit == null ? DEFAULT_LIMIT : limit);
        }

        @Override
        public AssistantMode mode() {
            return AssistantMode.QUESTION;
        }
    }

    record CriteriaRequest(AssistantCriteria criteria, int limit) implements AssistantTutorRequest {
        public CriteriaRequest {
            Objects.requireNonNull(criteria, "criteria must not be null");
            if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
                throw new IllegalArgumentException("limit must be between " + MIN_LIMIT + " and " + MAX_LIMIT);
            }
        }

        public CriteriaRequest(AssistantCriteria criteria) {
            this(criteria, DEFAULT_LIMIT);
        }

        public CriteriaRequest(AssistantCriteria criteria, Integer limit) {
            this(criteria, limit == null ? DEFAULT_LIMIT : limit);
        }

        @Override
        public AssistantMode mode() {
            return AssistantMode.CRITERIA;
        }
    }
}
