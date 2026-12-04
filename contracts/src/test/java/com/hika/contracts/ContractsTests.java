package com.hika.contracts;

import static org.junit.jupiter.api.Assertions.*;

import com.hika.platform.core.HttpErrors;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import io.swagger.v3.core.util.Json31;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.parser.OpenAPIV3Parser;
import io.swagger.v3.parser.core.models.ParseOptions;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ContractsTests {
  private static final Path ROOT = Path.of("").toAbsolutePath();
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private SchemaRegistry registry() {
    return SchemaRegistry.withDefaultDialect(
        SpecificationVersion.DRAFT_2020_12,
        builder ->
            builder
                .schemaIdResolvers(resolvers ->
                    resolvers.mapPrefix("https://hika.example/contracts/", ROOT.toUri().toString()))
                .resourceLoaders(loaders ->
                    loaders.add(iri -> {
                      if (!"file".equals(iri.getScheme())) {
                        return null;
                      }
                      Path path = Path.of(URI.create(iri.toString())).normalize();
                      if (!path.startsWith(ROOT)) {
                        throw new IllegalArgumentException(
                            "Schema must stay inside contracts root");
                      }
                      return () -> Files.newInputStream(path);
                    })));
  }

  private OpenAPI openapi(Path path) {
    ParseOptions options = new ParseOptions();
    options.setResolve(true);
    var result = new OpenAPIV3Parser().readLocation(path.toUri().toString(), null, options);
    assertNotNull(result.getOpenAPI(), () -> path + ": " + result.getMessages());
    assertTrue(
        result.getMessages() == null || result.getMessages().isEmpty(),
        () -> path + ": " + result.getMessages());
    return result.getOpenAPI();
  }

  @Test
  void allOpenapiFilesParseAndKeepPublicAndInternalPathsSeparate() throws Exception {
    try (var paths = Files.list(ROOT.resolve("openapi"))) {
      for (Path path : paths.filter(file -> file.toString().endsWith(".yaml")).toList()) {
        OpenAPI api = openapi(path);
        if (path.getFileName().toString().equals("common.yaml")) {
          continue;
        }
        String gateway = api.getExtensions().get("x-gateway").toString();
        assertEquals("planned", api.getExtensions().get("x-implementation-status"));
        for (String route : api.getPaths().keySet()) {
          assertTrue(route.startsWith(gateway.equals("public") ? "/api/v1/" : "/internal/v1/"));
        }
      }
    }
  }

  @Test
  void everyJsonSchemaConformsToTheBundled202012MetaSchema() throws Exception {
    var schemas = registry();
    Schema meta =
        schemas.getSchema(SchemaLocation.of("https://json-schema.org/draft/2020-12/schema"));
    try (var paths = Files.walk(ROOT)) {
      for (Path path :
          paths
              .filter(file ->
                  file.toString().endsWith(".schema.json")
                      && !file.startsWith(ROOT.resolve("target")))
              .toList()) {
        var failures = meta.validate(Files.readString(path), InputFormat.JSON);
        assertTrue(failures.isEmpty(), () -> path + ": " + failures);
      }
    }
  }

  @Test
  void requestAndEventFixturesEnforceRequiredFieldsFormatsAndVersions() throws Exception {
    var cases = JSON.readTree(Files.readString(ROOT.resolve("fixtures/manifest.json")));
    Path generated = ROOT.resolve("target/contract-schemas");
    Files.createDirectories(generated);
    int accepted = 0;
    int rejected = 0;
    for (var item : cases) {
      Path schemaPath;
      if (item.has("schema")) {
        schemaPath = ROOT.resolve(item.path("schema").asText());
      } else {
        var api = openapi(ROOT.resolve(item.path("openapi").asText()));
        String component = item.path("component").asText();
        var componentSchema = api.getComponents().getSchemas().get(component);
        assertNotNull(componentSchema);
        schemaPath = generated.resolve(component + ".schema.json");
        Files.writeString(schemaPath, Json31.mapper().writeValueAsString(componentSchema));
      }
      Schema schema = registry().getSchema(SchemaLocation.of(schemaPath.toUri().toString()));
      Path fixtureRoot = ROOT.resolve(item.path("fixtures").asText());
      for (String group : List.of("valid", "invalid")) {
        try (var fixtures = Files.list(fixtureRoot.resolve(group))) {
          for (Path fixture : fixtures.filter(path -> path.toString().endsWith(".json")).toList()) {
            var failures =
                schema.validate(
                    Files.readString(fixture),
                    InputFormat.JSON,
                    context ->
                        context.executionConfig(config -> config.formatAssertionsEnabled(true)));
            if (group.equals("valid")) {
              assertTrue(failures.isEmpty(), () -> fixture + ": " + failures);
              accepted++;
            } else {
              assertFalse(failures.isEmpty(), () -> fixture + " unexpectedly accepted");
              rejected++;
            }
          }
        }
      }
    }
    assertTrue(accepted >= 5 && rejected >= 10);
  }

  @Test
  void runtimeErrorDtoMatchesThePublishedSchema() {
    Schema schema =
        registry()
            .getSchema(
                SchemaLocation.of(
                    ROOT.resolve("schemas/error-response.v1.schema.json").toUri().toString()));
    for (int status : List.of(400, 401, 403, 404, 409, 422, 429, 500, 503, 504)) {
      String body =
          JSON.writeValueAsString(HttpErrors.response(status, UUID.randomUUID().toString()));
      assertTrue(
          schema
              .validate(
                  body,
                  InputFormat.JSON,
                  context ->
                      context.executionConfig(config -> config.formatAssertionsEnabled(true)))
              .isEmpty());
    }
  }

  @Test
  void optionalEnvelopeAndPayloadFieldsRemainForwardCompatible() throws Exception {
    var node =
        JSON.readTree(
            Files.readString(ROOT.resolve("fixtures/account-suspended/valid/basic.json")));
    var extended = JSON.createObjectNode();
    extended.setAll((tools.jackson.databind.node.ObjectNode) node);
    extended.put("future_optional_metadata", "synthetic");
    ((tools.jackson.databind.node.ObjectNode) extended.path("payload"))
        .put("future_optional_flag", true);
    Schema schema =
        registry()
            .getSchema(
                SchemaLocation.of(
                    ROOT.resolve("events/identity/account.suspended.v1.schema.json")
                        .toUri()
                        .toString()));
    assertTrue(schema.validate(JSON.writeValueAsString(extended), InputFormat.JSON).isEmpty());
  }
}
