package com.tutornet.aimatching.application.port.in;

import java.util.List;

public interface AssistantTutorRecommendations {
    AssistantTutorResult recommend(AssistantTutorRequest request);

    List<AssistantOpportunityChoice> listSelectableOpportunities();
}
