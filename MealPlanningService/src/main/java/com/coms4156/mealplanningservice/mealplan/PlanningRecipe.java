package com.coms4156.mealplanningservice.mealplan;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.Nutrients;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.List;

/**
 * The information the scheduler needs about an already eligible recipe.
 *
 * The source ID must remain the same when a catalog recipe is saved in a
 * client's library. It is not the ID of that client-specific copy. The caller
 * supplies per-serving calories and performs client ownership, diet, allergen,
 * and preparation-time filtering before scheduling.
 *
 * @param sourceRecipeId   stable identity of the underlying recipe
 * @param mealType         the recipe's meal slot
 * @param calories         computed calories per serving, without rounding by
 *                         this
 *                         scheduler
 * @param totalTimeMinutes total preparation and cooking time in minutes
 * @param name             the recipe name, or null if unknown
 * @param url              the URL of the original recipe, or null if unknown
 * @param ingredients      the ingredient names, or null if unknown
 * @param nutrients        estimated nutrition of one serving, or null if
 *                         unknown
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record PlanningRecipe(
    String sourceRecipeId, MealType mealType, BigDecimal calories,
    int totalTimeMinutes, String name, String url, List<String> ingredients,
    Nutrients nutrients) {

  /**
   * Validates the values required to compare and schedule a recipe.
   *
   * @throws IllegalArgumentException if an identity or meal type is missing, or
   *                                  a number is invalid
   */
  public PlanningRecipe {
    if (sourceRecipeId == null || sourceRecipeId.isBlank()) {
      throw new IllegalArgumentException("A source recipe ID is required.");
    }
    if (mealType == null) {
      throw new IllegalArgumentException("A meal type is required.");
    }
    if (calories == null || calories.signum() < 0) {
      throw new IllegalArgumentException(
          "Recipe calories must be non-negative.");
    }
    if (totalTimeMinutes < 0) {
      throw new IllegalArgumentException(
          "Recipe preparation time must be non-negative.");
    }
    if (ingredients != null) {
      ingredients = List.copyOf(ingredients);
    }
  }

  /**
   * Constructs a recipe with only the values the scheduler needs and no
   * recipe details.
   *
   * @param sourceRecipeId   stable identity of the underlying recipe
   * @param mealType         the recipe's meal slot
   * @param calories         computed calories per serving
   * @param totalTimeMinutes total preparation and cooking time in minutes
   */
  public PlanningRecipe(
      final String sourceRecipeId, final MealType mealType,
      final BigDecimal calories, final int totalTimeMinutes) {
    this(sourceRecipeId, mealType, calories, totalTimeMinutes,
        null, null, null, null);
  }

  /**
   * Builds a planned recipe with the details of a catalog recipe, using its
   * estimated calories.
   *
   * @param recipe    the catalog recipe
   * @param mealType  the meal slot the recipe fills
   * @param nutrients the recipe's estimated nutrition of one serving
   * @return the planned recipe
   */
  public static PlanningRecipe fromCatalog(
      final CatalogRecipe recipe, final MealType mealType,
      final Nutrients nutrients) {
    return new PlanningRecipe(recipe.getId(), mealType, nutrients.kcal(),
        recipe.getTotalTimeMins(), recipe.getName(), recipe.getUrl(),
        recipe.ingredientList(), nutrients);
  }
}
