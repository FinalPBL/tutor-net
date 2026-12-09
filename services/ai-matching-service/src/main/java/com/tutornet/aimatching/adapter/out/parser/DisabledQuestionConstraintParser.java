package com.tutornet.aimatching.adapter.out.parser;

import com.tutornet.aimatching.application.port.out.QuestionConstraintParser;
import com.tutornet.aimatching.domain.MatchingCriteria;
import com.tutornet.aimatching.infrastructure.AssistantProperties;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class DisabledQuestionConstraintParser implements QuestionConstraintParser {
    private final AssistantProperties properties;

    public DisabledQuestionConstraintParser(AssistantProperties properties) {
        this.properties = Objects.requireNonNull(properties, "properties must not be null");
    }

    @Override
    public ParsedQuestionConstraints parse(
            String question, MatchingCriteria opportunityCriteria, boolean externalProviderConsent) {
        if (!properties.questionParserEnabled()) {
            List<String> extra = externalProviderConsent && !properties.externalParserEgressApproved()
                    ? List.of("EXTERNAL_PARSER_EGRESS_UNAPPROVED")
                    : List.of();
            return ParsedQuestionConstraints.disabled(extra);
        }
        if (!externalProviderConsent) {
            return ParsedQuestionConstraints.consentRequired();
        }
        if (!properties.externalParserEgressApproved()) {
            return ParsedQuestionConstraints.egressNotApproved();
        }
        return ParsedQuestionConstraints.unsupported(List.of("NO_PARSER_BACKEND_CONFIGURED"));
    }
}
