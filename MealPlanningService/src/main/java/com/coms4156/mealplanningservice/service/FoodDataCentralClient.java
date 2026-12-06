package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.model.IngredientNutrient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * UsdaClient that calls the USDA FoodData Central search API.
 *
 * <p>It searches the SR Legacy foods and uses the first match. Without an API
 * key (property usda.api-key, or the USDA_API_KEY environment variable) it
 * makes no calls and finds nothing.
 */
@Component
public final class FoodDataCentralClient implements UsdaClient {

  /** Grams assumed per serving for an ingredient found through the API. */
  static final BigDecimal DEFAULT_PORTION_G = BigDecimal.TEN;

  /** USDA nutrient number for energy in kilocalories. */
  private static final String ENERGY = "208";

  /** USDA nutrient number for protein. */
  private static final String PROTEIN = "203";

  /** USDA nutrient number for total fat. */
  private static final String FAT = "204";

  /** USDA nutrient number for carbohydrate. */
  private static final String CARBS = "205";

  /** USDA nutrient number for saturated fat. */
  private static final String SATURATED_FAT = "606";

  /** USDA nutrient number for total sugars. */
  private static final String SUGARS = "269";

  /** USDA nutrient number for dietary fiber. */
  private static final String FIBER = "291";

  /** USDA nutrient number for sodium, in milligrams. */
  private static final String SODIUM = "307";

  /** Logger for failed lookups. */
  private static final Logger LOG =
      LoggerFactory.getLogger(FoodDataCentralClient.class);

  /** Parses API responses. */
  private final ObjectMapper objectMapper = new ObjectMapper();

  /** Sends the API requests. */
  private final HttpClient httpClient;

  /** The API base URL, without a trailing slash. */
  private final String baseUrl;

  /** The API key, or blank to disable the client. */
  private final String apiKey;

  /**
   * Constructs the client.
   *
   * @param baseUrl the API base URL
   * @param apiKey  the API key, or blank to make no calls
   */
  public FoodDataCentralClient(
      @Value("${usda.base-url:https://api.nal.usda.gov/fdc/v1}")
      final String baseUrl,
      @Value("${usda.api-key:${USDA_API_KEY:}}") final String apiKey) {
    this.httpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(5))
        .build();
    this.baseUrl = baseUrl;
    this.apiKey = apiKey;
  }

  @Override
  public Optional<IngredientNutrient> lookup(final String ingredientName) {
    if (apiKey == null || apiKey.isBlank()
        || ingredientName == null || ingredientName.isBlank()) {
      return Optional.empty();
    }
    String url = baseUrl + "/foods/search?dataType=SR%20Legacy&pageSize=1"
        + "&query=" + encode(ingredientName) + "&api_key=" + encode(apiKey);
    HttpRequest request = HttpRequest.newBuilder(URI.create(url))
        .timeout(Duration.ofSeconds(10))
        .GET()
        .build();
    try {
      HttpResponse<String> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        if (LOG.isWarnEnabled()) {
          LOG.warn("USDA lookup for '{}' returned HTTP {}", ingredientName,
              response.statusCode());
        }
        return Optional.empty();
      }
      return parseSearchResponse(response.body());
    } catch (IOException e) {
      if (LOG.isWarnEnabled()) {
        LOG.warn("USDA lookup for '{}' failed: {}", ingredientName,
            e.getMessage());
      }
      return Optional.empty();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return Optional.empty();
    }
  }

  /**
   * Reads the first food of a FoodData Central search response.
   *
   * @param body the JSON response body
   * @return the food's values with the default portion, or empty if the
   *         response has no food with an energy value
   * @throws IOException if the body is not valid JSON
   */
  Optional<IngredientNutrient> parseSearchResponse(final String body)
      throws IOException {
    JsonNode foods = objectMapper.readTree(body).path("foods");
    if (!foods.isArray() || foods.isEmpty()) {
      return Optional.empty();
    }
    JsonNode food = foods.get(0);
    Map<String, BigDecimal> values = new HashMap<>();
    for (JsonNode nutrient : food.path("foodNutrients")) {
      String number = nutrient.path("nutrientNumber").asText();
      if (nutrient.hasNonNull("value")) {
        values.put(number, nutrient.get("value").decimalValue());
      }
    }
    if (!values.containsKey(ENERGY)) {
      return Optional.empty();
    }
    return Optional.of(new IngredientNutrient(
        food.path("fdcId").asLong(),
        DEFAULT_PORTION_G,
        values.get(ENERGY),
        values.get(PROTEIN),
        values.get(FAT),
        values.get(CARBS),
        values.get(SATURATED_FAT),
        values.get(SUGARS),
        values.get(FIBER),
        values.get(SODIUM)));
  }

  /**
   * URL-encodes a query parameter value.
   *
   * @param value the value
   * @return the encoded value
   */
  private static String encode(final String value) {
    return URLEncoder.encode(value, StandardCharsets.UTF_8);
  }
}
