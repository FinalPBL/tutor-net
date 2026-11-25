package com.tutornet.skill;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.networknt.schema.JsonSchema;
import com.networknt.schema.JsonSchemaFactory;
import com.networknt.schema.SpecVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class EventSchemaValidationTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final JsonSchemaFactory FACTORY = JsonSchemaFactory.getInstance(SpecVersion.VersionFlag.V202012);
    private static final Path SCHEMA_ROOT = Path.of("..", "..", "contracts", "events", "skill-service")
            .toAbsolutePath()
            .normalize();

    @Test
    void validatesAllSkillSchemasAgainstDraft202012AndTheirExamples() throws IOException {
        JsonSchema metaSchema = FACTORY.getSchema(getClass().getResourceAsStream("/draft/2020-12/schema"));
        List<Path> schemas = schemaFiles();
        assertThat(schemas).hasSize(9);
        for (Path path : schemas) {
            JsonNode schemaDocument = JSON.readTree(path.toFile());
            assertThat(metaSchema.validate(schemaDocument)).as(path.toString()).isEmpty();
            JsonSchema schema = FACTORY.getSchema(schemaDocument);
            JsonNode eventExample = exampleEvent(schemaDocument);
            assertThat(schema.validate(eventExample)).as(path.toString()).isEmpty();
            JsonSchema payloadSchema =
                    FACTORY.getSchema(schemaDocument.path("properties").path("payload"));
            assertThat(payloadSchema.validate(eventExample.path("payload")))
                    .as(path.toString())
                    .isEmpty();
        }
    }

    @Test
    void rejectsInvalidSchemaFixture() throws IOException {
        JsonNode invalidSchema = JSON.readTree(getClass().getResourceAsStream("/event-contract/invalid-schema.json"));
        JsonSchema metaSchema = FACTORY.getSchema(getClass().getResourceAsStream("/draft/2020-12/schema"));
        assertThat(metaSchema.validate(invalidSchema)).isNotEmpty();
    }

    @Test
    void rejectsInvalidPayloadFixture() throws IOException {
        JsonSchema schema = FACTORY.getSchema(
                JSON.readTree(SCHEMA_ROOT.resolve("skill.grade.created.v1.json").toFile()));
        JsonNode invalidPayload = JSON.readTree(getClass().getResourceAsStream("/event-contract/invalid-payload.json"));
        assertThat(schema.validate(invalidPayload)).isNotEmpty();
    }

    private static List<Path> schemaFiles() throws IOException {
        try (var files = Files.list(SCHEMA_ROOT)) {
            return files.filter(path -> path.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing(Path::toString))
                    .toList();
        }
    }

    private static JsonNode exampleEvent(JsonNode schema) {
        ObjectNode event = JSON.createObjectNode();
        event.put("eventId", UUID.randomUUID().toString());
        event.put(
                "eventType",
                schema.path("properties").path("eventType").path("const").asText());
        event.put(
                "eventVersion",
                schema.path("properties").path("eventVersion").path("const").asInt());
        event.put("occurredAt", OffsetDateTime.parse("2026-01-01T00:00:00Z").toString());
        event.put(
                "producer",
                schema.path("properties").path("producer").path("const").asText());
        ObjectNode payload = event.putObject("payload");
        schema.path("properties").path("payload").path("properties").fields().forEachRemaining(entry -> {
            JsonNode property = entry.getValue();
            if (property.has("enum")) {
                payload.put(entry.getKey(), property.path("enum").path(0).asText());
            } else if (property.path("type").isArray()
                    && property.path("type").toString().contains("string")) {
                payload.put(entry.getKey(), UUID.randomUUID().toString());
            } else {
                payload.put(entry.getKey(), "example");
            }
        });
        return event;
    }
}
