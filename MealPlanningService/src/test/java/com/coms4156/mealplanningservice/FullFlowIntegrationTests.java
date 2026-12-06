package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.coms4156.mealplanningservice.service.LocalFileStorageService;
import com.coms4156.mealplanningservice.service.StorageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Runs full client flows over real HTTP against the real file storage.
 *
 * Nothing is mocked: the server runs on a random port and
 * LocalFileStorageService reads and writes JSON files in a temporary
 * directory. To cover another endpoint, add a test that calls register() and
 * send(), then check the saved file with stored().
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"local", "mealplan-demo"})
class FullFlowIntegrationTests {

  /** Valid request body for a seven-day meal plan. */
  private static final String WEEK_PLAN = """
      {"time_frame":"week","max_calories":1800,"max_prep_time_mins":30}
      """;

  /** Directory that the running service uses for storage. */
  @TempDir
  private static Path directory;

  /** Storage bean chosen by the application itself. */
  @Autowired
  private StorageService storage;

  /** Sends real HTTP requests. */
  private final HttpClient http = HttpClient.newHttpClient();

  /** Parses responses and stored files. */
  private final ObjectMapper mapper = new ObjectMapper();

  /** Port of the server that requests are sent to. */
  private int port;

  /**
   * A response from the service.
   *
   * @param status the HTTP status code
   * @param body   the parsed JSON body
   */
  private record Reply(int status, JsonNode body) { }

  /**
   * A registered client.
   *
   * @param id  the client ID
   * @param key the API key
   */
  private record Account(String id, String key) {

    private String path(final String rest) {
      return "/v1/clients/" + id + rest;
    }
  }

  @DynamicPropertySource
  static void useTemporaryStorage(final DynamicPropertyRegistry registry) {
    registry.add("storage.local-directory", () -> directory.toString());
  }

  @BeforeEach
  void startWithEmptyStorage(
      @Autowired final Environment environment)
      throws IOException {
    port = environment.getRequiredProperty(
        "local.server.port", Integer.class);
    for (String file : new String[] {
        "clients.json", "mealplans.json", "libraries.json"}) {
      Files.writeString(directory.resolve(file), "[]");
    }
    try (InputStream catalog =
        getClass().getResourceAsStream("/data/food_recipes.json")) {
      Files.copy(catalog, directory.resolve("food_recipes.json"),
          StandardCopyOption.REPLACE_EXISTING);
    }
  }

  @Test
  void usesTheRealStorageService() {
    assertInstanceOf(LocalFileStorageService.class, storage);
  }

  @Test
  void registersOnceAndSavesTheClient() throws Exception {
    Account client = register("Grocery App");

    JsonNode saved = stored("clients.json");
    assertEquals(1, saved.size());
    assertEquals(client.id(), saved.get(0).path("id").asText());
    assertEquals(client.key(), saved.get(0).path("apiKey").asText());

    assertEquals(409, send("POST", "/v1/clients", null,
        "{\"name\":\"grocery app\"}").status());
    assertEquals(400, send("POST", "/v1/clients", null,
        "{\"name\":\" \"}").status());
    assertEquals(saved, stored("clients.json"));
  }

  @Test
  void createsReadsUpdatesAndDeletesMealPlan() throws Exception {
    Account client = register("Grocery App");
    JsonNode plan = createPlan(client);
    String url = client.path("/mealplan/" + plan.path("id").asText());

    assertEquals(new Reply(200, plan), send("GET", url, client.key(), null));
    assertEquals(plan, stored("mealplans.json").get(0));

    String recipeId = findRecipe(client);
    Reply updated = send("PATCH", url, client.key(),
        "{\"day\":\"TUESDAY\",\"mealtype\":\"LUNCH\",\"recipeId\":\""
            + recipeId + "\"}");
    assertEquals(200, updated.status());
    assertNotEquals(plan, updated.body());
    JsonNode lunch = updated.body().at("/schedule/1/lunch");
    assertEquals(recipeId, lunch.path("sourceRecipeId").asText());
    assertTrue(lunch.path("name").isTextual());
    assertTrue(lunch.path("url").asText().startsWith("http"));
    assertTrue(lunch.path("ingredients").size() > 0);
    assertEquals(lunch.path("calories").decimalValue(),
        lunch.at("/nutrients/kcal").decimalValue());
    assertEquals(updated, send("GET", url, client.key(), null));

    assertEquals(204, send("DELETE", url, client.key(), null).status());
    assertEquals(404, send("GET", url, client.key(), null).status());
    assertEquals(404, send("DELETE", url, client.key(), null).status());
    assertTrue(stored("mealplans.json").isEmpty());
  }

  @Test
  void rejectsMissingUnknownAndOtherClientsKeys() throws Exception {
    Account owner = register("Owner");
    Account other = register("Other");
    String planId = createPlan(owner).path("id").asText();
    String url = owner.path("/mealplan/" + planId);
    JsonNode before = stored("mealplans.json");

    for (String method : new String[] {"GET", "DELETE"}) {
      assertEquals(401, send(method, url, null, null).status());
      assertEquals(401, send(method, url, "wrong-key", null).status());
      assertEquals(403, send(method, url, other.key(), null).status());
      assertEquals(404, send(method, other.path("/mealplan/" + planId),
          other.key(), null).status());
    }
    assertEquals(before, stored("mealplans.json"));
  }

  @Test
  void savesCatalogRecipeToLibraryOnlyOnce() throws Exception {
    Account client = register("Grocery App");
    String recipeId = findRecipe(client);
    String url = client.path("/recipes/" + recipeId);

    assertEquals(200, send("POST", url, client.key(), null).status());
    assertEquals(409, send("POST", url, client.key(), null).status());
    assertEquals(404, send("POST", client.path("/recipes/unknown"),
        client.key(), null).status());

    JsonNode library = stored("libraries.json").get(0);
    assertEquals(client.id(), library.path("clientId").asText());
    assertEquals(1, library.path("catalogIds").size());
    assertEquals(recipeId, library.path("catalogIds").get(0).asText());
  }

  @Test
  void keepsClientsAndPlansAfterRestart() throws Exception {
    Account client = register("Grocery App");
    JsonNode plan = createPlan(client);

    try (ConfigurableApplicationContext restarted =
        new SpringApplicationBuilder(MealPlanningApplication.class).run(
            "--server.port=0",
            "--spring.profiles.active=local",
            "--storage.local-directory=" + directory)) {
      port = restarted.getEnvironment().getRequiredProperty(
          "local.server.port", Integer.class);
      assertEquals(new Reply(200, plan), send("GET",
          client.path("/mealplan/" + plan.path("id").asText()),
          client.key(), null));
    }
  }

  private Account register(final String name) throws Exception {
    Reply reply = send("POST", "/v1/clients", null,
        mapper.writeValueAsString(Map.of("name", name)));
    assertEquals(201, reply.status());
    return new Account(reply.body().path("client_id").asText(),
        reply.body().path("api_key").asText());
  }

  private JsonNode createPlan(final Account client) throws Exception {
    Reply reply = send(
        "POST", client.path("/mealplan"), client.key(), WEEK_PLAN);
    assertEquals(201, reply.status());
    return reply.body();
  }

  private String findRecipe(final Account client) throws Exception {
    Reply reply = send("POST", client.path("/recipes"), client.key(),
        "{\"meal_type\":\"lunch\"}");
    assertEquals(200, reply.status());
    return reply.body().path("recipe_id").asText();
  }

  private JsonNode stored(final String file) throws IOException {
    return mapper.readTree(Files.readString(directory.resolve(file)));
  }

  private Reply send(final String method, final String path,
      final String key, final String json) throws Exception {
    HttpRequest.Builder request = HttpRequest
        .newBuilder(URI.create("http://localhost:" + port + path))
        .method(method, json == null
            ? HttpRequest.BodyPublishers.noBody()
            : HttpRequest.BodyPublishers.ofString(json))
        .header("Content-Type", "application/json");
    if (key != null) {
      request.header("X-API-Key", key);
    }
    HttpResponse<String> response = http.send(
        request.build(), HttpResponse.BodyHandlers.ofString());
    return new Reply(response.statusCode(), mapper.readTree(response.body()));
  }
}
