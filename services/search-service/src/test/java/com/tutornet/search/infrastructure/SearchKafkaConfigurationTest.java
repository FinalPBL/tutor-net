package com.tutornet.search.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SearchKafkaConfigurationTest {
    @Test
    void ownerTopicsDeadLetterToSearchOwnedTopicsNotSharedOnes() {
        assertThat(SearchKafkaConfiguration.deadLetterTopic("search.profile.v1"))
                .isEqualTo("search.profile.v1.DLT");
        assertThat(SearchKafkaConfiguration.deadLetterTopic("marketplace.events.v1"))
                .isEqualTo("search.marketplace.events.v1.DLT");
        assertThat(SearchKafkaConfiguration.deadLetterTopic("skill.events")).isEqualTo("search.skill.events.DLT");
    }

    @Test
    void declaresADeadLetterTopicForEveryConsumedTopic() {
        var defaults = properties(false);
        assertThat(SearchKafkaConfiguration.deadLetterTopics(defaults))
                .containsExactlyInAnyOrder(
                        "search.profile.v1.DLT",
                        "search.skills.v1.DLT",
                        "search.availability.v1.DLT",
                        "search.reputation.v1.DLT",
                        "search.opportunity.v1.DLT");
        assertThat(SearchKafkaConfiguration.deadLetterTopics(properties(true)))
                .contains(
                        "search.profile.events.v1.DLT",
                        "search.skill.events.DLT",
                        "search.review.events.v1.DLT",
                        "search.marketplace.events.v1.DLT")
                .hasSize(9);
    }

    private static SearchProperties properties(boolean owners) {
        return new SearchProperties(
                true,
                "http://localhost:9200",
                "",
                "",
                "",
                "tutornet-api",
                List.of(),
                Map.of(),
                owners,
                "",
                "",
                true,
                owners,
                "",
                "",
                owners,
                owners);
    }
}
