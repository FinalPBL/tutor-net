package com.tutornet.aimatching.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.tutornet.aimatching.infrastructure.MatchingProperties;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class SocialGraphFollowingAdapterTest {
    private static final String BASE = "http://graph.test";
    private static final String TOKEN = "Bearer synthetic-test-token";
    private static final String ID = "10000000-0000-0000-0000-000000000001";
    private MockRestServiceServer server;
    private RestClient client;
    private SocialGraphFollowingAdapter adapter;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        client = builder.build();
        adapter = new SocialGraphFollowingAdapter(client, new MatchingProperties("", "", true, BASE));
    }

    @Test
    void readsCompleteActorOwnedPagesWithOnlyRelayedBearer() {
        expectPage(0, page(0, ids(1, 100), true));
        expectPage(1, page(1, ids(101, 1), false));

        var result = adapter.findFollowing(TOKEN);

        assertThat(result).isPresent();
        assertThat(result.orElseThrow()).hasSize(101).contains(new UUID(0, 1), new UUID(0, 101));
        server.verify();
    }

    @Test
    void acceptsAnExplicitCompleteEmptySet() {
        expectPage(0, page(0, List.of(), false));
        assertThat(adapter.findFollowing(TOKEN)).hasValue(java.util.Set.of());
        server.verify();
    }

    @Test
    void disabledByDefaultMakesNoRequest() {
        adapter = new SocialGraphFollowingAdapter(client, new MatchingProperties("", ""));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "",
                "http://graph.test/path",
                "http://user:secret@graph.test",
                "http://graph.test?token=secret",
                "http://graph.test#fragment",
                "file:///tmp/graph",
                "invalid"
            })
    void invalidConfigurationMakesNoRequest(String base) {
        adapter = new SocialGraphFollowingAdapter(client, new MatchingProperties("", "", true, base));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "null",
                "[]",
                "{}",
                "not-json",
                "{\"items\":[],\"page\":0,\"size\":100}",
                "{\"items\":[],\"page\":0,\"size\":100,\"hasNext\":false,\"extra\":true}",
                "{\"items\":{},\"page\":0,\"size\":100,\"hasNext\":false}",
                "{\"items\":[],\"page\":\"0\",\"size\":100,\"hasNext\":false}",
                "{\"items\":[],\"page\":1,\"size\":100,\"hasNext\":false}",
                "{\"items\":[],\"page\":0,\"size\":20,\"hasNext\":false}",
                "{\"items\":[],\"page\":0,\"size\":100,\"hasNext\":\"false\"}",
                "{\"items\":[],\"page\":0,\"size\":100,\"hasNext\":false,\"hasNext\":true}",
                "{\"items\":[null],\"page\":0,\"size\":100,\"hasNext\":false}",
                "{\"items\":[1],\"page\":0,\"size\":100,\"hasNext\":false}",
                "{\"items\":[\"invalid-id\"],\"page\":0,\"size\":100,\"hasNext\":false}",
                "{\"items\":[\"1-1-1-1-1\"],\"page\":0,\"size\":100,\"hasNext\":false}",
                "{\"items\":[],\"page\":0,\"size\":100,\"hasNext\":true}"
            })
    void rejectsMalformedOrIncompletePages(String body) {
        expectPage(0, body);
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void rejectsTrailingJsonRatherThanAcceptingFirstDocument() {
        expectPage(0, page(0, List.of(ID), false) + " {}");
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void rejectsDuplicatesWithinAPage() {
        expectPage(0, page(0, List.of(ID, ID), false));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void discardsEarlierPagesOnDuplicateAcrossPages() {
        expectPage(0, page(0, ids(1, 100), true));
        expectPage(1, page(1, ids(1, 1), false));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void rejectsOversizedItemCount() {
        expectPage(0, page(0, ids(1, 101), false));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void rejectsOversizedBody() {
        expectPage(0, " ".repeat(16_385) + page(0, List.of(ID), false));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void rejectsPartialPageClaimingMoreResults() {
        expectPage(0, page(0, List.of(ID), true));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void dropsAllDataAtPageBoundWithoutMakingAnotherRequest() {
        for (int pageIndex = 0; pageIndex < 10; pageIndex++) {
            expectPage(pageIndex, page(pageIndex, ids(pageIndex * 100 + 1, 100), true));
        }
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @ParameterizedTest
    @ValueSource(ints = {204, 302, 401, 403, 429, 500})
    void nonSuccessOrRedirectReturnsNoSignal(int status) {
        server.expect(requestTo(BASE + "/api/v1/me/following?page=0&size=100"))
                .andRespond(
                        withStatus(HttpStatus.valueOf(status)).header("Location", "http://external.invalid/secret"));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    @Test
    void laterFailureDiscardsPartialSignal() {
        expectPage(0, page(0, ids(1, 100), true));
        server.expect(requestTo(BASE + "/api/v1/me/following?page=1&size=100"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(adapter.findFollowing(TOKEN)).isEmpty();
        server.verify();
    }

    private void expectPage(int page, String body) {
        server.expect(requestTo(BASE + "/api/v1/me/following?page=" + page + "&size=100"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("Authorization", TOKEN))
                .andRespond(withSuccess(body, MediaType.APPLICATION_JSON));
    }

    private static List<String> ids(int first, int count) {
        return IntStream.range(first, first + count)
                .mapToObj(value -> new UUID(0, value).toString())
                .toList();
    }

    private static String page(int page, List<String> ids, boolean hasNext) {
        return "{\"items\":["
                + ids.stream().map(id -> "\"" + id + "\"").collect(java.util.stream.Collectors.joining(","))
                + "],\"page\":" + page + ",\"size\":100,\"hasNext\":" + hasNext + "}";
    }
}
