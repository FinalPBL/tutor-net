package com.tutornet.aimatching.application.port.out;

import com.tutornet.aimatching.domain.MatchingCriteria;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

public interface QuestionConstraintParser {
    ParsedQuestionConstraints parse(
            String question, MatchingCriteria opportunityCriteria, boolean externalProviderConsent);

    enum Status {
        PARSER_DISABLED,
        CONSENT_REQUIRED,
        EGRESS_NOT_APPROVED,
        UNSUPPORTED,
        PARSED
    }

    record ParsedQuestionConstraints(
            Status status,
            Optional<String> requestedSubjectId,
            Optional<String> requestedGradeId,
            Optional<String> requestedDeliveryMode,
            List<String> unsupportedConstraintCodes,
            boolean requiresExternalProvider) {
        public ParsedQuestionConstraints {
            Objects.requireNonNull(status, "status must not be null");
            requestedSubjectId = requestedSubjectId == null ? Optional.empty() : requestedSubjectId;
            requestedGradeId = requestedGradeId == null ? Optional.empty() : requestedGradeId;
            requestedDeliveryMode = requestedDeliveryMode == null ? Optional.empty() : requestedDeliveryMode;
            unsupportedConstraintCodes =
                    unsupportedConstraintCodes == null ? List.of() : List.copyOf(unsupportedConstraintCodes);
        }

        public static ParsedQuestionConstraints disabled(List<String> extraCodes) {
            return new ParsedQuestionConstraints(
                    Status.PARSER_DISABLED, Optional.empty(), Optional.empty(), Optional.empty(), extraCodes, false);
        }

        public static ParsedQuestionConstraints consentRequired() {
            return new ParsedQuestionConstraints(
                    Status.CONSENT_REQUIRED,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    List.of("EXTERNAL_PROVIDER_CONSENT_REQUIRED"),
                    true);
        }

        public static ParsedQuestionConstraints egressNotApproved() {
            return new ParsedQuestionConstraints(
                    Status.EGRESS_NOT_APPROVED,
                    Optional.empty(),
                    Optional.empty(),
                    Optional.empty(),
                    List.of("EXTERNAL_PARSER_EGRESS_UNAPPROVED"),
                    true);
        }

        public static ParsedQuestionConstraints unsupported(List<String> codes) {
            return new ParsedQuestionConstraints(
                    Status.UNSUPPORTED, Optional.empty(), Optional.empty(), Optional.empty(), codes, false);
        }

        public static ParsedQuestionConstraints parsed(
                Optional<String> requestedSubjectId,
                Optional<String> requestedGradeId,
                Optional<String> requestedDeliveryMode,
                List<String> unsupportedConstraintCodes,
                boolean requiresExternalProvider) {
            return new ParsedQuestionConstraints(
                    Status.PARSED,
                    requestedSubjectId,
                    requestedGradeId,
                    requestedDeliveryMode,
                    unsupportedConstraintCodes,
                    requiresExternalProvider);
        }
    }
}
