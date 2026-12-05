package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.model.IngredientNutrient;
import java.util.Optional;

/**
 * Looks up an ingredient's nutrition in USDA FoodData Central.
 *
 * <p>NutritionService uses it only for ingredients that are missing from the
 * saved USDA table, so the service does not depend on the API being up.
 */
public interface UsdaClient {

  /**
   * Finds the nutrition of an ingredient.
   *
   * @param ingredientName the ingredient name, as written in a recipe
   * @return the ingredient's values and portion, or empty if the API is not
   *         configured, is unreachable or has no match
   */
  Optional<IngredientNutrient> lookup(String ingredientName);
}
