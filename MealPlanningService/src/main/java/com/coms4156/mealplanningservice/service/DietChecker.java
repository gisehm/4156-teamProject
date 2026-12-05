package com.coms4156.mealplanningservice.service;

import com.coms4156.mealplanningservice.model.CatalogRecipe;
import com.coms4156.mealplanningservice.model.Nutrients;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Checks catalog recipes against our own diet definitions.
 *
 * vegetarian: no meat, fish or shellfish, and not labelled non-vegetarian.
 * vegan: vegetarian, and also no dairy, eggs or honey.
 *
 * With a recipe's estimated nutrition (see NutritionService):
 * low_fat is at most 30% of energy from fat, high_protein at least 25% from
 * protein, and low_carb at most 25% from carbohydrate.
 *
 * Without nutrition: high_protein uses the dataset's "high protein" label,
 * and low_fat and low_carb are not enforced.
 */
public final class DietChecker {

  /** The diet tags that clients may request. */
  private static final Set<String> SUPPORTED_DIETS = Set.of(
      "vegetarian", "vegan", "high_protein", "low_fat", "low_carb");

  /** Largest share of energy from fat for a low_fat recipe. */
  private static final double MAX_FAT_SHARE = 0.30;

  /** Smallest share of energy from protein for a high_protein recipe. */
  private static final double MIN_PROTEIN_SHARE = 0.25;

  /** Largest share of energy from carbohydrate for a low_carb recipe. */
  private static final double MAX_CARBS_SHARE = 0.25;

  /** Matches meat ingredients as whole words. */
  private static final Pattern MEAT = AllergenChecker.wholeWordPattern(
      List.of("chicken", "mutton", "lamb", "beef", "pork", "bacon", "ham",
          "meat", "keema", "kheema", "turkey", "duck", "goat", "sausage",
          "sausages", "salami", "pepperoni"));

  /** Matches honey as a whole word. */
  private static final Pattern HONEY =
      AllergenChecker.wholeWordPattern(List.of("honey"));

  /** Private constructor to prevent instantiation. */
  private DietChecker() {
  }

  /**
   * Returns the diet tags that clients may request.
   *
   * @return the supported diet tags
   */
  public static Set<String> supportedDiets() {
    return SUPPORTED_DIETS;
  }

  /**
   * Checks that the recipe satisfies every given diet.
   *
   * @param recipe the catalog recipe
   * @param diets  supported diet tags
   * @return true if the recipe satisfies all of the diets
   * @throws IllegalArgumentException if a diet tag is not supported
   */
  public static boolean satisfiesAll(
      final CatalogRecipe recipe, final List<String> diets) {
    return diets.stream().allMatch(diet -> satisfies(recipe, diet));
  }

  /**
   * Checks that the recipe satisfies one diet.
   *
   * @param recipe the catalog recipe
   * @param diet   a supported diet tag
   * @return true if the recipe satisfies the diet
   * @throws IllegalArgumentException if the diet tag is not supported
   */
  public static boolean satisfies(
      final CatalogRecipe recipe, final String diet) {
    List<String> ingredients = recipe.ingredientList();
    switch (diet) {
      case "vegetarian":
        return isVegetarian(recipe, ingredients);
      case "vegan":
        return isVegetarian(recipe, ingredients)
            && !AllergenChecker.containsAllergen(ingredients, "dairy")
            && !AllergenChecker.containsAllergen(ingredients, "eggs")
            && ingredients.stream()
                .noneMatch(item -> HONEY.matcher(item).find());
      case "high_protein":
        return label(recipe).contains("high protein");
      case "low_fat":
      case "low_carb":
        return true;
      default:
        throw new IllegalArgumentException("unsupported diet: " + diet);
    }
  }

  /**
   * Checks that the recipe satisfies every given diet, using its estimated
   * nutrition for low_fat, high_protein and low_carb.
   *
   * @param recipe    the catalog recipe
   * @param nutrients the recipe's estimated nutrition
   * @param diets     supported diet tags
   * @return true if the recipe satisfies all of the diets
   * @throws IllegalArgumentException if a diet tag is not supported
   */
  public static boolean satisfiesAll(final CatalogRecipe recipe,
      final Nutrients nutrients, final List<String> diets) {
    return diets.stream()
        .allMatch(diet -> satisfies(recipe, nutrients, diet));
  }

  /**
   * Checks that the recipe satisfies one diet, using its estimated
   * nutrition for the nutrient-based diets:
   * low_fat is at most 30% of energy from fat, high_protein at least 25%
   * from protein, and low_carb at most 25% from carbohydrate.
   *
   * @param recipe    the catalog recipe
   * @param nutrients the recipe's estimated nutrition
   * @param diet      a supported diet tag
   * @return true if the recipe satisfies the diet
   * @throws IllegalArgumentException if the diet tag is not supported
   */
  public static boolean satisfies(final CatalogRecipe recipe,
      final Nutrients nutrients, final String diet) {
    switch (diet) {
      case "high_protein":
        return nutrients.proteinEnergyShare() >= MIN_PROTEIN_SHARE;
      case "low_fat":
        return nutrients.kcal().signum() > 0
            && nutrients.fatEnergyShare() <= MAX_FAT_SHARE;
      case "low_carb":
        return nutrients.kcal().signum() > 0
            && nutrients.carbsEnergyShare() <= MAX_CARBS_SHARE;
      default:
        return satisfies(recipe, diet);
    }
  }

  /**
   * Checks that the recipe has no meat, fish or shellfish.
   *
   * @param recipe      the catalog recipe
   * @param ingredients the recipe's ingredient names
   * @return true if the recipe is vegetarian
   */
  private static boolean isVegetarian(
      final CatalogRecipe recipe, final List<String> ingredients) {
    // "non veg" covers the dataset's misspelled "Non Vegeterian" label too.
    return !label(recipe).contains("non veg")
        && ingredients.stream()
            .noneMatch(item -> MEAT.matcher(item).find())
        && !AllergenChecker.containsAllergen(ingredients, "fish")
        && !AllergenChecker.containsAllergen(ingredients, "shellfish");
  }

  /**
   * Returns the recipe's diet label in lowercase.
   *
   * @param recipe the catalog recipe
   * @return the lowercase diet label, or an empty string if there is none
   */
  private static String label(final CatalogRecipe recipe) {
    String diet = recipe.getDiet();
    return diet == null ? "" : diet.toLowerCase(Locale.ROOT);
  }
}
