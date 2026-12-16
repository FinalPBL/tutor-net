package com.tutornet.aimatching.adapter.out.http;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.tutornet.aimatching.application.MatchingDependencyUnavailableException;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

class SearchCandidatePageTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final SearchCandidatePage snapshot = new SearchCandidatePage();

    @Test
    void exposesCandidatesOnlyAfterExactTerminalCount() {
        assertThat(snapshot.append(page(101, "opaque+&=%", 0, 100))).isEqualTo("opaque+&=%");
        assertThatThrownBy(snapshot::items).isInstanceOf(MatchingDependencyUnavailableException.class);
        assertThat(snapshot.append(page(101, null, 100, 101))).isNull();
        assertThat(snapshot.items()).hasSize(101);
    }

    @Test
    void acceptsAnExactEmptySnapshot() {
        assertThat(snapshot.append(page(0, null, 0, 0))).isNull();
        assertThat(snapshot.items()).isEmpty();
    }

    @Test
    void continuationTransportFailureExposesNeitherPartialCandidatesNorCursor() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        URI firstPage = SearchCandidatePage.firstPageUri("http://search.test", "math", "1", "ONLINE");
        server.expect(requestTo(firstPage))
                .andRespond(withSuccess(page(101, "opaque+&=%", 0, 100).toString(), MediaType.APPLICATION_JSON));
        server.expect(requestTo(firstPage + "&cursor=opaque%2B%26%3D%25")).andRespond(request -> {
            throw new IOException("Transport failed for " + request.getURI());
        });

        assertThatThrownBy(() -> SearchCandidatePage.fetch(client, firstPage, "Bearer redacted-test-token"))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("search dependency is unavailable")
                .hasNoCause();
        server.verify();
    }

    @Test
    void rejectsContinuationOneByteOverAggregateBudgetWithoutExposingCandidatesOrRequestingAnotherPage() {
        int aggregateLimit = 4 * 1024 * 1024;
        byte[] firstBody = paddedPage(page(201, "second", 0, 100), aggregateLimit / 2);
        byte[] secondBody = paddedPage(page(201, "third", 100, 200), aggregateLimit / 2 + 1);
        assertThat(firstBody.length).isLessThan(aggregateLimit);
        assertThat(secondBody.length).isLessThan(aggregateLimit);
        assertThat(firstBody.length + secondBody.length).isEqualTo(aggregateLimit + 1);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        URI firstPage = SearchCandidatePage.firstPageUri("http://search.test", "math", "1", "ONLINE");
        server.expect(requestTo(firstPage)).andRespond(withSuccess(firstBody, MediaType.APPLICATION_JSON));
        server.expect(requestTo(firstPage + "&cursor=second"))
                .andRespond(withSuccess(secondBody, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> SearchCandidatePage.fetch(client, firstPage, "Bearer redacted-test-token"))
                .isInstanceOf(MatchingDependencyUnavailableException.class)
                .hasMessage("complete search candidate page dependency is unavailable")
                .hasNoCause();
        server.verify();
    }

    @Test
    void acceptsFourFullPagesAtTheCandidateLimit() {
        snapshot.append(page(400, "second", 0, 100));
        snapshot.append(page(400, "third", 100, 200));
        snapshot.append(page(400, "fourth", 200, 300));
        assertThat(snapshot.append(page(400, null, 300, 400))).isNull();
        assertThat(snapshot.items()).hasSize(400);
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "{\"items\":[],\"total\":0}",
                "{\"items\":[],\"total\":401,\"nextCursor\":null}",
                "{\"items\":[],\"total\":0.0,\"nextCursor\":null}",
                "{\"items\":[],\"total\":18446744073709551616,\"nextCursor\":null}",
                "{\"items\":[],\"total\":1,\"nextCursor\":null}",
                "{\"items\":[],\"total\":1,\"nextCursor\":\"stalled\"}"
            })
    void rejectsInvalidOrUnboundedSnapshots(String body) {
        assertThatThrownBy(() -> snapshot.append(json.readTree(body)))
                .isInstanceOf(MatchingDependencyUnavailableException.class);
    }

    @Test
    void rejectsChangedTotal() {
        snapshot.append(page(101, "next", 0, 100));
        assertThatThrownBy(() -> snapshot.append(page(102, null, 100, 102)))
                .isInstanceOf(MatchingDependencyUnavailableException.class);
    }

    @Test
    void rejectsRepeatedTutorAcrossPages() {
        snapshot.append(page(101, "next", 0, 100));
        assertThatThrownBy(() -> snapshot.append(page(101, null, 99, 100)))
                .isInstanceOf(MatchingDependencyUnavailableException.class);
    }

    @Test
    void rejectsOutOfOrderDistinctTutors() {
        ObjectNode page = (ObjectNode) page(1, null, 1, 2);
        page.put("total", 2);
        page.withArray("items").addObject().put("id", "10000000-0000-0000-0000-000000000000");
        assertThatThrownBy(() -> snapshot.append(page)).isInstanceOf(MatchingDependencyUnavailableException.class);
    }

    @Test
    void rejectsRepeatedCursor() {
        snapshot.append(page(201, "next", 0, 100));
        assertThatThrownBy(() -> snapshot.append(page(201, "next", 100, 200)))
                .isInstanceOf(MatchingDependencyUnavailableException.class);
    }

    private byte[] paddedPage(JsonNode page, int byteCount) {
        String body = page.toString();
        int padding = byteCount - body.getBytes(StandardCharsets.UTF_8).length;
        return (body + " ".repeat(padding)).getBytes(StandardCharsets.UTF_8);
    }

    private JsonNode page(int total, String cursor, int start, int end) {
        ObjectNode page = json.createObjectNode();
        page.put("total", total);
        if (cursor == null) {
            page.putNull("nextCursor");
        } else {
            page.put("nextCursor", cursor);
        }
        var items = page.putArray("items");
        IntStream.range(start, end)
                .forEach(index -> items.addObject().put("id", "10000000-0000-0000-0000-%012d".formatted(index)));
        return page;
    }
}
