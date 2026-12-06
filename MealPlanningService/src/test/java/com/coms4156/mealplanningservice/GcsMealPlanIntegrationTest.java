package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.coms4156.mealplanningservice.service.GcsStorageService;
import com.coms4156.mealplanningservice.service.NutritionService;
import com.coms4156.mealplanningservice.service.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

/** Runs real HTTP through POST, the Google SDK and a local GCS stand-in. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
    properties = "server.address=127.0.0.1")
@ActiveProfiles("test")
@Import(GcsMealPlanIntegrationTest.CloudStorage.class)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class GcsMealPlanIntegrationTest {

  /** Private in-memory bucket, never a Google Cloud bucket. */
  private static final String BUCKET = "post-integration";

  /** Local JSON API server reached through the real Google Storage SDK. */
  private static final GcsJsonApiFixture FIXTURE = fixture();

  /** Request runs the real catalog and shared estimated nutrition. */
  private static final String REQUEST = """
      {"time_frame":"week","max_calories":1800,
       "diet_type":[],"allergens":[],"max_prep_time_mins":40}
      """;

  /** Parser for HTTP bodies and the SDK-written objects. */
  private final ObjectMapper mapper = new ObjectMapper();

  /** Random port of the real Spring HTTP server. */
  @LocalServerPort
  private int port;

  /** Registered client returned by the real HTTP registration endpoint. */
  private JsonNode client;

  @BeforeEach
  void setUp() throws Exception {
    FIXTURE.resumeRequests();
    FIXTURE.putObject(BUCKET, "clients.json", "[]");
    FIXTURE.putObject(BUCKET, "mealplans.json", "[]");
    FIXTURE.putObject(BUCKET, "libraries.json", "[]");
    try (InputStream input = getClass()
        .getResourceAsStream("/data/food_recipes.json")) {
      FIXTURE.putObject(BUCKET, "food_recipes.json",
          new String(input.readAllBytes(), StandardCharsets.UTF_8));
    }
    HttpResponse<String> registered = request("POST", "/v1/clients",
        "{\"name\":\"gcs-local-review\"}", null);
    assertEquals(201, registered.statusCode());
    client = mapper.readTree(registered.body());
  }

  @AfterAll
  static void closeFixture() {
    FIXTURE.close();
  }

  @Test
  void normalPostAndGetUseTheSameSdkWrittenPlan() throws Exception {
    HttpResponse<String> response = request("POST", planPath(), REQUEST,
        client.path("api_key").asText());
    assertEquals(201, response.statusCode(), response.body());
    JsonNode plan = mapper.readTree(response.body());
    assertEquals(7, plan.path("schedule").size());
    assertEquals(client.path("client_id"), plan.path("clientId"));
    JsonNode saved = mapper.readTree(FIXTURE.object(BUCKET, "mealplans.json"));
    assertEquals(plan, saved.get(0));
    HttpResponse<String> loaded = request("GET",
        planPath() + "/" + plan.path("id").asText(), null,
        client.path("api_key").asText());
    assertEquals(200, loaded.statusCode());
    assertEquals(plan, mapper.readTree(loaded.body()));
    JsonNode library = mapper.readTree(
        FIXTURE.object(BUCKET, "libraries.json")).get(0);
    assertEquals(client.path("client_id"), library.path("clientId"));
    assertTrue(library.path("catalogIds").size() >= 9);
    assertTrue(FIXTURE.writes(BUCKET, "mealplans.json") > 0);
  }

  @Test
  void sdkWriteFailureReturnsJson500WithoutSavingAPlan() throws Exception {
    String beforePlans = FIXTURE.object(BUCKET, "mealplans.json");
    String beforeLibrary = FIXTURE.object(BUCKET, "libraries.json");
    FIXTURE.failWrites(403);
    try {
      HttpResponse<String> response = request("POST", planPath(), REQUEST,
          client.path("api_key").asText());
      assertEquals(500, response.statusCode());
      assertEquals("meal plan storage unavailable",
          mapper.readTree(response.body()).path("error").asText());
      assertEquals(beforePlans, FIXTURE.object(BUCKET, "mealplans.json"));
      assertEquals(beforeLibrary, FIXTURE.object(BUCKET, "libraries.json"));
    } finally {
      FIXTURE.resumeRequests();
    }
  }

  @Test
  void finalPlanWriteFailureCanLeaveOnlyTheRecipeCache() throws Exception {
    String beforePlans = FIXTURE.object(BUCKET, "mealplans.json");
    FIXTURE.failWritesTo("mealplans.json", 403);
    try {
      HttpResponse<String> response = request("POST", planPath(), REQUEST,
          client.path("api_key").asText());
      assertEquals(500, response.statusCode());
      assertEquals("meal plan storage unavailable",
          mapper.readTree(response.body()).path("error").asText());
      assertEquals(beforePlans, FIXTURE.object(BUCKET, "mealplans.json"));
      JsonNode cache = mapper.readTree(
          FIXTURE.object(BUCKET, "libraries.json")).get(0);
      assertEquals(client.path("client_id"), cache.path("clientId"));
      assertTrue(cache.path("catalogIds").size() >= 9);
    } finally {
      FIXTURE.resumeRequests();
    }
  }

  /**
   * Returns the owning client's meal-plan creation path.
   *
   * @return the HTTP path
   */
  private String planPath() {
    return "/v1/clients/" + client.path("client_id").asText() + "/mealplan";
  }

  /**
   * Sends one request over the actual local web server's socket.
   *
   * @param method HTTP method
   * @param path HTTP path
   * @param body JSON body, or null
   * @param key synthetic registered key, or null
   * @return the received response
   * @throws IOException on transport failure
   * @throws InterruptedException if interrupted
   */
  private HttpResponse<String> request(final String method,
      final String path, final String body, final String key)
      throws IOException, InterruptedException {
    HttpRequest.Builder builder = HttpRequest.newBuilder()
        .uri(URI.create("http://127.0.0.1:" + port + path))
        .header("Content-Type", "application/json");
    if (key != null) {
      builder.header("X-API-Key", key);
    }
    builder.method(method, body == null
        ? HttpRequest.BodyPublishers.noBody()
        : HttpRequest.BodyPublishers.ofString(body));
    try (HttpClient http = HttpClient.newHttpClient()) {
      return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
  }

  /**
   * Starts the local SDK fixture for this test context.
   *
   * @return local GCS fixture
   */
  private static GcsJsonApiFixture fixture() {
    try {
      return new GcsJsonApiFixture();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Supplies real GCS storage and offline shared nutrition to Spring. */
  @TestConfiguration(proxyBeanMethods = false)
  static class CloudStorage {

    /**
     * Supplies the real adapter using a local SDK endpoint.
     *
     * @return the GCS implementation of the shared storage interface
     */
    @Bean
    StorageService storageService() {
      return new GcsStorageService(FIXTURE.client(), BUCKET);
    }

    /**
     * Keeps nutrition deterministic and prevents external USDA lookups.
     *
     * @return saved-table nutrition service
     */
    @Bean
    @Primary
    NutritionService offlineNutrition() {
      return NutritionService.withSavedTableOnly();
    }
  }
}
