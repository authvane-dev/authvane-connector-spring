package com.authvane.spring.connector.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class ServiceApiContractTest {

    private static JsonNode schemasNode;

    @BeforeAll
    static void loadOpenApi() throws IOException {
        Path path = Path.of("../../contracts/openapi.json");
        assertThat(Files.exists(path))
                .withFailMessage("OpenAPI spec file does not exist at: %s", path.toAbsolutePath())
                .isTrue();

        ObjectMapper mapper = new ObjectMapper();
        JsonNode root = mapper.readTree(Files.readAllBytes(path));
        schemasNode = root.path("components").path("schemas");
        assertThat(schemasNode.isMissingNode()).isFalse();
    }

    static Stream<Arguments> contractRecords() {
        return Stream.of(
                Arguments.of(PermissionSyncRequest.class, "PermissionSyncRequest"),
                Arguments.of(PermissionSyncItem.class, "PermissionSyncItem"),
                Arguments.of(PermissionSyncEndpoint.class, "EndpointDefinition"),
                Arguments.of(PermissionSyncResponse.class, "PermissionSyncResponse")
        );
    }

    @ParameterizedTest
    @MethodSource("contractRecords")
    void recordMatchesOpenApiSchema(Class<?> recordClass, String schemaName) {
        JsonNode schema = schemasNode.path(schemaName);
        assertThat(schema.isMissingNode())
                .withFailMessage("Schema %s not found in OpenAPI components.schemas", schemaName)
                .isFalse();

        // Resolve $ref if any
        if (schema.has("$ref")) {
            String ref = schema.get("$ref").asText();
            String targetName = ref.substring(ref.lastIndexOf('/') + 1);
            schema = schemasNode.path(targetName);
        }

        JsonNode properties = schema.path("properties");
        assertThat(properties.isObject())
                .withFailMessage("Schema %s does not have an object 'properties'", schemaName)
                .isTrue();

        Set<String> schemaPropertyNames = new HashSet<>(properties.propertyNames());

        Set<String> recordComponentNames = Arrays.stream(recordClass.getRecordComponents())
                .map(RecordComponent::getName)
                .collect(Collectors.toSet());

        Set<String> missingInRecord = new HashSet<>(schemaPropertyNames);
        missingInRecord.removeAll(recordComponentNames);

        Set<String> extraInRecord = new HashSet<>(recordComponentNames);
        extraInRecord.removeAll(schemaPropertyNames);

        assertThat(recordComponentNames)
                .withFailMessage("Mismatch for schema %s and record %s. Missing in record: %s, Extra in record: %s",
                        schemaName, recordClass.getSimpleName(), missingInRecord, extraInRecord)
                .isEqualTo(schemaPropertyNames);
    }
}
