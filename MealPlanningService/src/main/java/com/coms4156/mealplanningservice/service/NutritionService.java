package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.IngredientNutrient;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Estimates the nutrition of one serving of a catalog recipe.
 *
 * <p>The catalog lists ingredient names without amounts, so each ingredient
 * contributes a standard portion. Its values come from the saved USDA
 * FoodData Central table (data/ingredient_nutrients.json, built by
 * scripts/build_ingredient_nutrients.py). An ingredient missing from the
 * table is looked up once through the UsdaClient; if that finds nothing,
 * the ingredient adds nothing.
 */
@Service
public class NutritionService {

  /** Classpath location of the saved USDA table. */
  static final String TABLE_RESOURCE = "/data/ingredient_nutrients.json";

  /** Saved USDA values, by lowercase ingredient name. */
  private final Map<String, IngredientNutrient> table;

  /** Looks up ingredients that are missing from the table. */
  private final UsdaClient usdaClient;

  /** Results of API lookups, so each missing name is looked up once. */
  private final Map<String, Optional<IngredientNutrient>> lookups =
      new ConcurrentHashMap<>();

  /**
   * Constructs the service with the saved USDA table.
   *
   * @param usdaClient looks up ingredients missing from the table
   */
  @Autowired
  public NutritionService(final UsdaClient usdaClient) {
    this(SavedTable.VALUES, usdaClient);
  }

  /**
   * Returns a service that uses only the saved USDA table, without API
   * lookups.
   *
   * @return the service
   */
  public static NutritionService withSavedTableOnly() {
    return new NutritionService(SavedTable.VALUES,
        ingredient -> Optional.empty());
  }

  /**
   * Constructs the service with the given table.
   *
   * @param table      USDA values by lowercase ingredient name
   * @param usdaClient looks up ingredients missing from the table
   */
  public NutritionService(final Map<String, IngredientNutrient> table,
      final UsdaClient usdaClient) {
    this.table = Map.copyOf(table);
    this.usdaClient = usdaClient;
  }

  /**
   * Estimates the nutrition of one serving of a recipe.
   *
   * @param recipe the catalog recipe
   * @return the estimated kcal, protein, fat and carbohydrate, rounded
   */
  public Nutrients nutritionFor(final CatalogRecipe recipe) {
    Nutrients total = Nutrients.ZERO;
    for (String ingredient : recipe.ingredientList()) {
      Optional<IngredientNutrient> values = valuesFor(ingredient);
      if (values.isPresent()) {
        total = total.plus(values.get().perPortion());
      }
    }
    return total.rounded();
  }

  /**
   * Finds the values for one ingredient, in the table or through the API.
   *
   * @param ingredient the ingredient name
   * @return the values, or empty if the ingredient is unknown
   */
  private Optional<IngredientNutrient> valuesFor(final String ingredient) {
    String key = ingredient.trim().toLowerCase(Locale.ROOT);
    IngredientNutrient saved = table.get(key);
    if (saved != null) {
      return Optional.of(saved);
    }
    return lookups.computeIfAbsent(key, usdaClient::lookup);
  }

  /**
   * Reads the saved USDA table from the classpath.
   *
   * @return USDA values by lowercase ingredient name
   */
  static Map<String, IngredientNutrient> loadTable() {
    try (InputStream in =
        NutritionService.class.getResourceAsStream(TABLE_RESOURCE)) {
      if (in == null) {
        throw new IllegalStateException(TABLE_RESOURCE + " is missing");
      }
      ObjectMapper mapper = new ObjectMapper();
      JsonNode ingredients = mapper.readTree(in).path("ingredients");
      return mapper.convertValue(ingredients,
          new TypeReference<Map<String, IngredientNutrient>>() { });
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Holds the saved USDA table, read once on first use. */
  private static final class SavedTable {

    /** USDA values by lowercase ingredient name. */
    private static final Map<String, IngredientNutrient> VALUES =
        Map.copyOf(loadTable());

    /** Private constructor to prevent instantiation. */
    private SavedTable() {
    }
  }
}
