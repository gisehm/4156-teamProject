package com.coms4156.mealplanningservice;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.coms4156.mealplanningservice.model.IngredientNutrient;
import com.coms4156.mealplanningservice.service.FoodDataCentralClient;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Tests for FoodDataCentralClient against a local HTTP server that plays
 * the USDA FoodData Central search API.
 */
class FoodDataCentralClientTests {

  /** A search response with one food and all four nutrients. */
  private static final String ONE_FOOD = "{\"foods\":[{\"fdcId\":170567,"
      + "\"description\":\"Paneer\",\"foodNutrients\":["
      + "{\"nutrientNumber\":\"208\",\"value\":321},"
      + "{\"nutrientNumber\":\"203\",\"value\":21.4},"
      + "{\"nutrientNumber\":\"204\",\"value\":25},"
      + "{\"nutrientNumber\":\"205\",\"value\":3.6},"
      + "{\"nutrientNumber\":\"606\",\"value\":15.8},"
      + "{\"nutrientNumber\":\"269\",\"value\":2.1},"
      + "{\"nutrientNumber\":\"291\",\"value\":0},"
      + "{\"nutrientNumber\":\"307\",\"value\":18}]}]}";

  /** Local server standing in for the USDA API. */
  private HttpServer server;

  /** Status code the server answers with. */
  private int status;

  /** Body the server answers with. */
  private String body;

  /** Query strings the server received. */
  private final List<String> queries = new ArrayList<>();

  @BeforeEach
  void startServer() throws IOException {
    server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext("/fdc/v1/foods/search", exchange -> {
      queries.add(exchange.getRequestURI().getRawQuery());
      byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(status, bytes.length);
      try (OutputStream out = exchange.getResponseBody()) {
        out.write(bytes);
      }
    });
    server.start();
    status = 200;
    body = ONE_FOOD;
  }

  @AfterEach
  void stopServer() {
    server.stop(0);
  }

  private FoodDataCentralClient client(final String apiKey) {
    return new FoodDataCentralClient("http://127.0.0.1:"
        + server.getAddress().getPort() + "/fdc/v1", apiKey);
  }

  @Test
  void lookupReadsTheFirstFoodWithTheDefaultPortion() {
    IngredientNutrient result =
        client("test-key").lookup("paneer cubes").orElseThrow();

    assertEquals(170567L, result.fdcId());
    assertEquals(BigDecimal.TEN, result.portionG());
    assertEquals(new BigDecimal("321"), result.kcal());
    assertEquals(new BigDecimal("21.4"), result.proteinG());
    assertEquals(new BigDecimal("25"), result.fatG());
    assertEquals(new BigDecimal("3.6"), result.carbsG());
    assertEquals(new BigDecimal("15.8"), result.saturatedFatG());
    assertEquals(new BigDecimal("2.1"), result.sugarsG());
    assertEquals(new BigDecimal("0"), result.fiberG());
    assertEquals(new BigDecimal("18"), result.sodiumMg());
  }

  @Test
  void lookupSendsTheQueryKeyAndDataType() {
    client("test-key").lookup("paneer cubes");

    String query = queries.get(0);
    assertTrue(query.contains("query=paneer+cubes"), query);
    assertTrue(query.contains("api_key=test-key"), query);
    assertTrue(query.contains("dataType=SR%20Legacy"), query);
  }

  @Test
  void missingNutrientsDefaultToZero() {
    body = "{\"foods\":[{\"fdcId\":1,\"foodNutrients\":["
        + "{\"nutrientNumber\":\"208\",\"value\":50},"
        + "{\"nutrientNumber\":\"203\",\"value\":null}]}]}";

    IngredientNutrient result = client("test-key").lookup("x").orElseThrow();

    assertEquals(new BigDecimal("50"), result.kcal());
    assertEquals(BigDecimal.ZERO, result.proteinG());
    assertEquals(BigDecimal.ZERO, result.fatG());
    assertEquals(BigDecimal.ZERO, result.carbsG());
    assertEquals(BigDecimal.ZERO, result.saturatedFatG());
    assertEquals(BigDecimal.ZERO, result.sugarsG());
    assertEquals(BigDecimal.ZERO, result.fiberG());
    assertEquals(BigDecimal.ZERO, result.sodiumMg());
  }

  @Test
  void lookupWithoutApiKeyMakesNoCall() {
    assertEquals(Optional.empty(), client("").lookup("paneer"));
    assertEquals(Optional.empty(), client(null).lookup("paneer"));
    assertTrue(queries.isEmpty());
  }

  @Test
  void lookupOfBlankNameMakesNoCall() {
    assertEquals(Optional.empty(), client("test-key").lookup(" "));
    assertEquals(Optional.empty(), client("test-key").lookup(null));
    assertTrue(queries.isEmpty());
  }

  @Test
  void lookupFindsNothingWhenNoFoodMatches() {
    body = "{\"foods\":[]}";
    assertEquals(Optional.empty(), client("test-key").lookup("xyz"));

    body = "{\"totalHits\":0}";
    assertEquals(Optional.empty(), client("test-key").lookup("xyz"));
  }

  @Test
  void lookupFindsNothingWhenFoodHasNoEnergy() {
    body = "{\"foods\":[{\"fdcId\":1,\"foodNutrients\":["
        + "{\"nutrientNumber\":\"203\",\"value\":5}]}]}";

    assertEquals(Optional.empty(), client("test-key").lookup("x"));
  }

  @Test
  void lookupFindsNothingOnHttpError() {
    status = 403;
    body = "{\"error\":\"bad key\"}";

    assertEquals(Optional.empty(), client("bad-key").lookup("paneer"));
  }

  @Test
  void lookupFindsNothingOnInvalidJson() {
    body = "not json";

    assertEquals(Optional.empty(), client("test-key").lookup("paneer"));
  }

  @Test
  void lookupFindsNothingWhenServerIsUnreachable() {
    String url = "http://127.0.0.1:" + server.getAddress().getPort()
        + "/fdc/v1";
    server.stop(0);

    assertEquals(Optional.empty(),
        new FoodDataCentralClient(url, "test-key").lookup("paneer"));
  }
}
