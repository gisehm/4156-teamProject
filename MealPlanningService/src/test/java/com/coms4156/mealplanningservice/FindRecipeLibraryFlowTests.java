package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Runs the find-then-save recipe flow over real HTTP against the real
 * catalog and file storage: POST /recipes skips recipes the client has
 * already saved with POST /recipes/{recipe_id}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("local")
class FindRecipeLibraryFlowTests {

  /** Directory that the running service uses for storage. */
  @TempDir
  private static Path directory;

  /** Port of the server that requests are sent to. */
  @Value("${local.server.port}")
  private int port;

  /** Sends real HTTP requests. */
  private final HttpClient http = HttpClient.newHttpClient();

  /** Parses responses and stored files. */
  private final ObjectMapper mapper = new ObjectMapper();

  /**
   * A response from the service.
   *
   * @param status the HTTP status code
   * @param body   the parsed JSON body
   */
  private record Reply(int status, JsonNode body) { }

  /**
   * Points the service at a temporary directory with the real catalog and
   * empty client, plan and library files.
   *
   * @param registry the property registry
   * @throws IOException if the files cannot be written
   */
  @DynamicPropertySource
  static void useTemporaryStorage(final DynamicPropertyRegistry registry)
      throws IOException {
    for (String file : new String[] {
        "clients.json", "mealplans.json", "libraries.json"}) {
      Files.writeString(directory.resolve(file), "[]");
    }
    try (InputStream catalog = FindRecipeLibraryFlowTests.class
        .getResourceAsStream("/data/food_recipes.json")) {
      Files.copy(catalog, directory.resolve("food_recipes.json"),
          StandardCopyOption.REPLACE_EXISTING);
    }
    registry.add("storage.local-directory", directory::toString);
  }

  @Test
  void savedRecipesAreSkippedOnTheNextSearch() throws Exception {
    JsonNode client = send("POST", "/v1/clients", null,
        "{\"name\":\"Library Flow\"}").body();
    String id = client.path("client_id").asText();
    String key = client.path("api_key").asText();
    String recipes = "/v1/clients/" + id + "/recipes";
    String search = "{\"meal_type\":\"breakfast\",\"max_prep_time_mins\":10,"
        + "\"diet_type\":[\"vegan\"]}";

    Reply first = send("POST", recipes, key, search);
    assertEquals(200, first.status());
    String firstId = first.body().path("recipe_id").asText();
    assertEquals(first, send("POST", recipes, key, search),
        "searching alone saves nothing, so the result repeats");

    assertEquals(200,
        send("POST", recipes + "/" + firstId, key, null).status());
    Reply second = send("POST", recipes, key, search);
    assertEquals(200, second.status());
    String secondId = second.body().path("recipe_id").asText();
    assertNotEquals(firstId, secondId);

    JsonNode library = null;
    for (JsonNode entry : stored("libraries.json")) {
      if (id.equals(entry.path("clientId").asText())) {
        library = entry;
      }
    }
    assertNotNull(library, "the client's library should be stored");
    assertEquals(1, library.path("catalogIds").size());
    assertEquals(firstId, library.path("catalogIds").get(0).asText());
  }

  @Test
  void returns404WhenEveryMatchIsAlreadySaved() throws Exception {
    JsonNode client = send("POST", "/v1/clients", null,
        "{\"name\":\"Saves Everything\"}").body();
    String key = client.path("api_key").asText();
    String recipes = "/v1/clients/" + client.path("client_id").asText()
        + "/recipes";
    // The catalog has exactly three breakfasts that take 5 minutes or less.
    String search = "{\"meal_type\":\"breakfast\",\"max_prep_time_mins\":5}";

    int saved = 0;
    Reply reply = send("POST", recipes, key, search);
    while (reply.status() == 200 && saved < 50) {
      String recipeId = reply.body().path("recipe_id").asText();
      assertEquals(200,
          send("POST", recipes + "/" + recipeId, key, null).status());
      saved++;
      reply = send("POST", recipes, key, search);
    }

    assertEquals(3, saved);
    assertEquals(404, reply.status());
    assertEquals("no recipe matches the constraints",
        reply.body().path("error").asText());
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
    HttpResponse<String> response =
        http.send(request.build(), HttpResponse.BodyHandlers.ofString());
    JsonNode body = response.body().isBlank()
        ? null : mapper.readTree(response.body());
    return new Reply(response.statusCode(), body);
  }
}
